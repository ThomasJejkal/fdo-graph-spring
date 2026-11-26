package edu.kit.datamanager.fdograph.ingest;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Where the ingest finds its inputs, under {@code fdograph.ingest.*}.
 *
 * @param dataDir      holds {@code fdo_pids/} and {@code mappings/}; defaults to the Python project's
 *                     {@code data/} next to this one
 * @param storesDir    where fetched responses are cached, one SQLite file per store; defaults to
 *                     {@code stores-java} in the data directory, as the Python caches are pickled
 * @param maxLinkDepth how many links are followed from the values of the FDOs and mappings, e.g., ORCiD to
 *                     organization to parent organization is 2; 0 turns link following off; defaults to 3
 */
@ConfigurationProperties("fdograph.ingest")
public record IngestProperties(
        @DefaultValue("./data") Path dataDir,
        Path storesDir,
        @DefaultValue("3") int maxLinkDepth) {

    public IngestProperties {
        if (storesDir == null) {
            storesDir = dataDir.resolve("stores-java");
        }
        maxLinkDepth = Math.max(0, maxLinkDepth);
    }

    public Path fdoPidsDir() {
        return dataDir.resolve("fdo_pids");
    }

    public Path mappingsDir() {
        return dataDir.resolve("mappings");
    }
}
