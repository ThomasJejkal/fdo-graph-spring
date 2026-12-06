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
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A SQLite file with one {@code (term, json, created_at)} table: what was fetched, so a rerun fetches only
 * what is missing or has expired. The values are JSON text, so the cache can be inspected with any SQLite tool.
 *
 * <p>How long an entry is good for is decided when it is read, not when it is written, so the lifetime of the
 * entries already stored changes with the TTL the caller passes.
 */
public final class JsonStore implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(JsonStore.class);

    /** The lifetime of an entry if the caller does not say. */
    public static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private final Connection connection;
    private final long ttlSeconds;

    /**
     * Opens the store at the path, with {@link #DEFAULT_TTL}.
     *
     * @param file File path of the JSON store.
     */
    public JsonStore(Path file) {
        this(file, DEFAULT_TTL);
    }

    /**
     * Opens the store at the path.
     *
     * @param file File path of the JSON store.
     * @param ttl  How long an entry is used after it was fetched, as of whole seconds; missing, zero or negative
     *             falls back to {@link #DEFAULT_TTL}.
     */
    public JsonStore(Path file, Duration ttl) {
        this.ttlSeconds = lifetime(ttl).toSeconds();
        log.debug("Opening JSON store at {} with a TTL of {}", file, lifetime(ttl));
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

    /** The TTL to use for a requested one: that one if it is a positive time, else the default. */
    public static Duration lifetime(Duration requested) {
        return requested == null || requested.isZero() || requested.isNegative()
                || requested.toSeconds() < 1 ? DEFAULT_TTL : requested;
    }

    /**
     * The JSON of the terms the store holds and that are not older than the TTL; the others are left out.
     */
    public synchronized Map<String, String> load(Collection<String> terms) {
        var wanted = Set.copyOf(terms);
        var found = new HashMap<String, String>();

        try (var statement = connection.prepareStatement("""
        SELECT term, json
        FROM store
        WHERE created_at >= datetime('now', ?)
        """)) {
            statement.setString(1, "-" + ttlSeconds + " seconds");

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
        try (var statement = connection.prepareStatement("INSERT OR REPLACE INTO store (term, json, created_at) VALUES (?, ?, CURRENT_TIMESTAMP)")) {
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