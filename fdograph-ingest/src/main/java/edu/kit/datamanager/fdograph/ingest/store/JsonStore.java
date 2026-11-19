package edu.kit.datamanager.fdograph.ingest.store;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A SQLite file with one {@code (term, json)} table: what was fetched, so a rerun fetches only
 * what is missing. The values are JSON text, so the cache can be inspected with any SQLite tool.
 */
public final class JsonStore implements AutoCloseable {

    private final Connection connection;

    public JsonStore(Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS store (term TEXT PRIMARY KEY, json TEXT NOT NULL)");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot open store " + file, e);
        }
    }

    /** The JSON of the terms the store holds; the others are left out. */
    public synchronized Map<String, String> load(Collection<String> terms) {
        var wanted = Set.copyOf(terms);
        var found = new HashMap<String, String>();
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT term, json FROM store")) {
            // one scan, keeping only what was asked for: per-key lookups are far slower
            while (rows.next()) {
                if (wanted.contains(rows.getString(1))) {
                    found.put(rows.getString(1), rows.getString(2));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return found;
    }

    public synchronized void put(String term, String json) {
        try (var statement = connection.prepareStatement("INSERT OR REPLACE INTO store (term, json) VALUES (?, ?)")) {
            statement.setString(1, term);
            statement.setString(2, json);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}