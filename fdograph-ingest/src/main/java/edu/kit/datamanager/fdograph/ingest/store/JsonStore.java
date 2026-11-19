package edu.kit.datamanager.fdograph.ingest.store;

import edu.kit.datamanager.fdograph.ingest.pipeline.IngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    private static final Logger log = LoggerFactory.getLogger(JsonStore.class);

    private final Connection connection;
    private final int ttl;

    /***
     * Create a new JSON store with a default ttl of 24 hours stored at the provided path.
     *
     * @param file File path of the JSON store.
     */
    public JsonStore(Path file) {
        this(file, 24);
    }

    /***
     * Create a new JSON store with a provided ttl stored at the provided path.
     *
     * @param file File path of the JSON store.
     * @param ttlHours The time to live for each cache entry in hours (1 &lt;= ttlHours &lt;= 720)
     */
    public JsonStore(Path file, int ttlHours ) {
        ttl = Math.min(Math.max(1,ttlHours), 720);
        log.info("Creating new JSON store at {} with TTL of {} hours.", file, ttlHours);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS store (" +
                        "term TEXT PRIMARY KEY, " +
                        "json TEXT NOT NULL, " +
                        "created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP\n)");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot open store " + file, e);
        }
    }

    /**
     * The JSON of the terms the store holds; the others are left out. Loading from cache also
     */
    public synchronized Map<String, String> load(Collection<String> terms) {
        var wanted = Set.copyOf(terms);
        var found = new HashMap<String, String>();

        try (var statement = connection.prepareStatement("""
        SELECT term, json
        FROM store
        WHERE created_at >= datetime('now', ?)
        """)) {
            statement.setString(1, "-" + ttl + " hours");

            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    String term = rows.getString(1);

                    if (wanted.contains(term)) {
                        found.put(term, rows.getString(2));
                    }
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
            // TODO add ttl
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