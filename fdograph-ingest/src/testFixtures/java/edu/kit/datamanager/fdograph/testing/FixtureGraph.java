package edu.kit.datamanager.fdograph.testing;

import java.util.List;

import edu.kit.datamanager.fdograph.core.graph.GraphSchema;
import edu.kit.datamanager.fdograph.core.graph.GraphWriter;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.ingest.pipeline.Enriching;
import edu.kit.datamanager.fdograph.ingest.pipeline.Stores;

/**
 * The fixture corpus, written to Neo4j once with the same passes the ingest uses. One graph for
 * the whole run: every test touching it only reads.
 */
public class FixtureGraph {

    private final Stores stores = Fixtures.stores();
    private final List<String> fdoPids = List.copyOf(stores.records().keySet());
    private final List<Mapping> mappings = Fixtures.mappings();

    public FixtureGraph(GraphSchema schema, GraphWriter writer) {
        schema.createIndices();
        var enrichment = Enriching.enrichFdos(fdoPids, stores);
        writer.ingestFdos(fdoPids, stores.records(), enrichment);
        writer.writeMappings(mappings, Enriching.enrichMappings(mappings, stores));
        schema.awaitIndexes();
    }

    public Stores stores() {
        return stores;
    }

    public List<String> fdoPids() {
        return fdoPids;
    }

    public List<Mapping> mappings() {
        return mappings;
    }
}