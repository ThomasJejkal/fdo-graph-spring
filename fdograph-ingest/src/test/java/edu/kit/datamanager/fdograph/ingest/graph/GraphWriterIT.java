package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.CONTACT;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NAME;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_TERM;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.testing.FixtureGraph;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Neo4jTest
class GraphWriterIT {

    private static final String DATE_CREATED = "21.T11148/29f92bd203dd3eaa5a1f";
    private static final String DATE_CREATED_RFC = "21.T11148/aafd5fb4c7222e2d950a";
    private static final String SCHEMA_DATE_CREATED = "schema:dateCreated";
    private static final String DATE_MODIFIED = "21.T11148/397d831aa3a9d18eb52c";
    private static final String SCHEMA_DATE_MODIFIED = "schema:dateModified";
    private static final String WAS_GENERATED_BY = "21.T11148/c085f1292d7d4a338d96";
    private static final String PROVO_WAS_GENERATED_BY = "provo:wasGeneratedBy";
    private static final String HAS_METADATA = "21.T11148/d0773859091aeb451528";
    private static final String HDO_HAS_METADATA = "hdo:HDO_00006069";
    private static final String SCHEMA_CONTACT_POINTS = "schema:contactPoints";

    @Autowired
    Neo4jGraph graph;

    @Autowired
    FixtureGraph fixture;

    private long count(String cypher) {
        return (Long) graph.query(cypher).getFirst().values().iterator().next();
    }

    private Map<String, Object> props(String term) {
        // info types are identified by pid, values by raw_value
        var rows = graph.query("""
                MATCH (n:Value|InfoType)
                WHERE n.raw_value = $term OR n.pid = $term
                RETURN properties(n) AS n
                """, Map.of("term", term));
        assertThat(rows).as("node for " + term).hasSize(1);
        @SuppressWarnings("unchecked")
        var props = (Map<String, Object>) rows.getFirst().get("n");
        return props;
    }

    @Test
    void graphCounts() {
        assertThat(count("MATCH (fdo:FDO) RETURN count(fdo)")).isEqualTo(fixture.fdoPids().size()).isEqualTo(3);
        // the mappings bring in 3 info types of their own, and the 5 predicates are info types
        assertThat(count("MATCH (t:InfoType) RETURN count(t)")).isEqualTo(16 + 3 + 5);
        // the 2 authors are values, and so is every FDO -- 1 of the 3 already counts among the
        // 45, being the hasMetadata of another
        assertThat(count("MATCH (v:Value) RETURN count(v)")).isEqualTo(45 + 2 + 2);
        assertThat(count("MATCH (a:Attribute) RETURN count(a)")).isEqualTo(45);
        // the 6 mappings have 5 distinct non-handle objects, schema:dateCreated is mapped twice
        assertThat(count("MATCH (p:Property) RETURN count(p)")).isEqualTo(5);
    }

    @Test
    void nodeProps() {
        var infoType = props(CONTACT);
        assertThat(infoType.get("name")).isEqualTo("contact");
        assertThat((String) infoType.get("description")).startsWith("A web-resolvable pointer");

        var orcid = props(ORCID);
        assertThat(orcid.get("name")).isEqualTo("Joshua Heck");
        assertThat(orcid.get("description")).isEqualTo("RWTH Aachen University");

        var term = props(NMR_TERM);
        assertThat(term.get("name")).isEqualTo("13C nuclear magnetic resonance spectroscopy");
        @SuppressWarnings("unchecked")
        var altNames = (List<String>) term.get("alt_names");
        assertThat(altNames.subList(0, 2)).containsExactly("13C NMR spectroscopy", "13C NMR");
    }

    @Test
    void literalValuesOfNameAndResourceTypeInfoTypesNameThemselves() {
        assertThat(props("Dataset")).containsEntry("name", "Dataset");
    }

    @Test
    void predicateCurieExpansion() {
        var rows = graph.query("""
                MATCH (predicate:Property { pid: $pid })
                RETURN predicate.prefix AS prefix, predicate.namespace AS namespace
                """, Map.of("pid", PROVO_WAS_GENERATED_BY));

        assertThat(rows).containsExactly(Map.of("prefix", "provo", "namespace", "http://www.w3.org/ns/prov#"));
    }

    @Test
    void subsumesEdges() {
        Set<List<String>> subsumes = new HashSet<>();
        graph.query("MATCH (broader) -[:SUBSUMES]-> (narrower) RETURN broader.pid AS b, narrower.pid AS n")
                .forEach(row -> subsumes.add(List.of((String) row.get("b"), (String) row.get("n"))));

        assertThat(subsumes).containsExactlyInAnyOrder(
                // exactMatch subsumes both ways
                List.of(DATE_CREATED, SCHEMA_DATE_CREATED),
                List.of(SCHEMA_DATE_CREATED, DATE_CREATED),
                List.of(DATE_CREATED_RFC, SCHEMA_DATE_CREATED),
                List.of(SCHEMA_DATE_CREATED, DATE_CREATED_RFC),
                // narrowMatch: the object is the narrower one
                List.of(DATE_MODIFIED, SCHEMA_DATE_MODIFIED),
                // broadMatch: the object is the broader one
                List.of(PROVO_WAS_GENERATED_BY, WAS_GENERATED_BY),
                List.of(HAS_METADATA, HDO_HAS_METADATA),
                List.of(HDO_HAS_METADATA, HAS_METADATA),
                List.of(CONTACT, SCHEMA_CONTACT_POINTS),
                List.of(SCHEMA_CONTACT_POINTS, CONTACT),
                // transitive: both dates meet in schema:dateCreated
                List.of(DATE_CREATED, DATE_CREATED_RFC),
                List.of(DATE_CREATED_RFC, DATE_CREATED));
    }

    @Test
    void updatedFdoLosesStaleAttributesOnly() {
        var writer = new edu.kit.datamanager.fdograph.core.graph.GraphWriter(graph);
        var enrichment = new edu.kit.datamanager.fdograph.core.model.Enrichment(Map.of(), Map.of());
        var pid = "test/updated-fdo";
        var kept = new edu.kit.datamanager.fdograph.core.model.Attr(NAME, "kept value");
        var stale = new edu.kit.datamanager.fdograph.core.model.Attr(CONTACT, "stale value");
        // shared with the fixture FDOs, so it must survive as long as they use it
        var shared = fixture.stores().records().get(fixture.fdoPids().getFirst()).getFirst();
        var nodesBefore = count("MATCH (n) RETURN count(n)");
        var infoTypesBefore = count("MATCH (t:InfoType) RETURN count(t)");

        try {
            writer.ingestFdos(List.of(pid), Map.of(pid, List.of(kept, stale, shared)), enrichment);
            assertThat(count("MATCH (:Value { raw_value: 'test/updated-fdo' }) -[:HAS_ATTR]-> (a) RETURN count(a)"))
                    .isEqualTo(3);

            writer.ingestFdos(List.of(pid), Map.of(pid, List.of(kept)), enrichment);

            assertThat(count("MATCH (:Value { raw_value: 'test/updated-fdo' }) -[:HAS_ATTR]-> (a) RETURN count(a)"))
                    .isEqualTo(1);
            assertThat(count("MATCH (a:Attribute { hash: '" + kept.hash() + "' }) RETURN count(a)")).isEqualTo(1);
            assertThat(count("MATCH (a:Attribute { hash: '" + stale.hash() + "' }) RETURN count(a)")).isZero();
            assertThat(count("MATCH (v:Value { raw_value: 'stale value' }) RETURN count(v)")).isZero();
            // used by another FDO
            assertThat(count("MATCH (a:Attribute { hash: '" + shared.hash() + "' }) RETURN count(a)")).isEqualTo(1);
            // info types are never removed
            assertThat(count("MATCH (t:InfoType) RETURN count(t)")).isEqualTo(infoTypesBefore);
        } finally {
            writer.ingestFdos(List.of(pid), Map.of(pid, List.of()), enrichment);
            graph.write("MATCH (fdo:Value { raw_value: 'test/updated-fdo' }) DETACH DELETE fdo");
            graph.write("MATCH (a:Attribute { hash: $hash }) WHERE NOT EXISTS { () -[:HAS_ATTR]-> (a) } DETACH DELETE a",
                    Map.of("hash", kept.hash()));
            graph.write("MATCH (v:Value { raw_value: 'kept value' }) WHERE NOT EXISTS { (v) --() } DELETE v");
        }
        assertThat(count("MATCH (n) RETURN count(n)")).isEqualTo(nodesBefore);
    }

    @Test
    void writingAgainChangesNothing() {
        var before = count("MATCH (n) RETURN count(n)");
        var edges = count("MATCH ()-[r]->() RETURN count(r)");

        var writer = new edu.kit.datamanager.fdograph.core.graph.GraphWriter(graph);
        var enrichment = edu.kit.datamanager.fdograph.ingest.pipeline.Enriching
                .enrichFdos(fixture.fdoPids(), fixture.stores());
        writer.ingestFdos(fixture.fdoPids(), fixture.stores().records(), enrichment);
        writer.writeMappings(fixture.mappings(),
                edu.kit.datamanager.fdograph.ingest.pipeline.Enriching.enrichMappings(fixture.mappings(), fixture.stores()));

        assertThat(count("MATCH (n) RETURN count(n)")).isEqualTo(before);
        assertThat(count("MATCH ()-[r]->() RETURN count(r)")).isEqualTo(edges);
    }
}