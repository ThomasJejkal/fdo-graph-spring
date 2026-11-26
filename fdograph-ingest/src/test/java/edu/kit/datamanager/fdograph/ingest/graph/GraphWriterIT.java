package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.AWI;
import static edu.kit.datamanager.fdograph.testing.Fixtures.AWI_AUTHOR;
import static edu.kit.datamanager.fdograph.testing.Fixtures.CONTACT;
import static edu.kit.datamanager.fdograph.testing.Fixtures.HELMHOLTZ;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NAME;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_TERM;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID_AT_RWTH;
import static edu.kit.datamanager.fdograph.testing.Fixtures.RWTH;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import edu.kit.datamanager.fdograph.core.graph.GraphWriter;
import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Enrichment;
import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Props;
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
        // 45, being the hasMetadata of another. The 3 organizations (RWTH, AWI and its parent, the
        // Helmholtz Association) are values only through the links of the ORCiDs
        assertThat(count("MATCH (v:Value) RETURN count(v)")).isEqualTo(45 + 2 + 2 + 3);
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

    private Enrichment withLinks(Map<String, List<Link>> links, String... named) {
        var values = new java.util.LinkedHashMap<String, Props>();
        for (String term : named) {
            values.put(term, Props.ofName("name of " + term));
        }
        return new Enrichment(Map.of(), values, links);
    }

    /** Removes everything the tests wrote: their values, and the attributes no FDO has anymore. */
    private void cleanUp() {
        graph.write("MATCH (v:Value) WHERE v.raw_value STARTS WITH 'test:' OR v.raw_value STARTS WITH 'test/' DETACH DELETE v");
        graph.write("MATCH (a:Attribute) WHERE NOT EXISTS { () -[:HAS_ATTR]-> (a) } DETACH DELETE a");
    }

    private boolean exists(String rawValue) {
        return count("MATCH (v:Value { raw_value: '" + rawValue + "' }) RETURN count(v)") == 1;
    }

    private boolean linked(String source, String relation, String target) {
        return count("MATCH (:Value { raw_value: '" + source + "' }) -[r:" + relation + "]-> (:Value { raw_value: '"
                + target + "' }) RETURN count(r)") == 1;
    }

    @Test
    void theLinksOfTheFixtureAreInTheGraphWithTheirProps() {
        // an ORCiD is only affiliated with an organization it names by ROR ID, here RWTH and AWI
        assertThat(linked(ORCID_AT_RWTH, "AFFILIATED_WITH", RWTH)).isTrue();
        assertThat(linked(AWI_AUTHOR, "AFFILIATED_WITH", AWI)).isTrue();
        // the organization has a parent, which no attribute and no author knows
        assertThat(linked(AWI, "HAS_PARENT", HELMHOLTZ)).isTrue();
        assertThat(count("MATCH (:Value) -[r:AFFILIATED_WITH|HAS_PARENT]-> (:Value) RETURN count(r)")).isEqualTo(4);

        assertThat(props(RWTH)).containsEntry("name", "RWTH Aachen University");
        assertThat(props(HELMHOLTZ)).containsEntry("name", "Helmholtz Association of German Research Centres");
        // linked values are plain values, so they are found by the same indices as all others
        assertThat(count("MATCH (v:Value { raw_value: '" + AWI + "' }) WHERE NOT v:FDO RETURN count(v)")).isEqualTo(1);
    }

    @Test
    void anOrcidAtAnOrganizationKnownByGridOnlyHasNoLink() {
        assertThat(count("MATCH (:Value { raw_value: '" + ORCID + "' }) -[r]-> (:Value) RETURN count(r)")).isZero();
    }

    @Test
    void droppedLinksAreRemovedWithTheValuesNobodyUsesAnymore() {
        var writer = new GraphWriter(graph);
        var nodesBefore = count("MATCH (n) RETURN count(n)");
        var edgesBefore = count("MATCH ()-[r]->() RETURN count(r)");
        graph.write("MERGE (p:Value:FDO { raw_value: 'test:person' })");
        try {
            writer.writeValueLinks(withLinks(Map.of(
                    "test:person", List.of(new Link("AFFILIATED_WITH", "test:org-1"), new Link("AFFILIATED_WITH", RWTH)),
                    "test:org-1", List.of(new Link("HAS_PARENT", "test:parent-1"))),
                    // RWTH is deliberately without props here: it is a fixture node, which no props must overwrite
                    "test:org-1", "test:parent-1"));
            assertThat(linked("test:person", "AFFILIATED_WITH", "test:org-1")).isTrue();
            assertThat(linked("test:org-1", "HAS_PARENT", "test:parent-1")).isTrue();
            assertThat(props("test:parent-1")).containsEntry("name", "name of test:parent-1");

            // the person moved to another organization, and left RWTH, which others are still affiliated with
            writer.writeValueLinks(withLinks(Map.of(
                    "test:person", List.of(new Link("AFFILIATED_WITH", "test:org-2")),
                    "test:org-2", List.of()),
                    "test:org-2"));

            assertThat(linked("test:person", "AFFILIATED_WITH", "test:org-2")).isTrue();
            assertThat(exists("test:org-1")).isFalse();
            assertThat(exists("test:parent-1")).isFalse();
            assertThat(linked("test:person", "AFFILIATED_WITH", RWTH)).isFalse();
            assertThat(exists(RWTH)).isTrue();
            assertThat(linked(ORCID_AT_RWTH, "AFFILIATED_WITH", RWTH)).isTrue();
            assertThat(props(RWTH)).containsEntry("name", "RWTH Aachen University");
        } finally {
            cleanUp();
        }
        assertThat(count("MATCH (n) RETURN count(n)")).isEqualTo(nodesBefore);
        assertThat(count("MATCH ()-[r]->() RETURN count(r)")).isEqualTo(edgesBefore);
    }

    @Test
    void aSourceNotNamedInTheEnrichmentKeepsItsLinks() {
        var writer = new GraphWriter(graph);
        graph.write("MERGE (p:Value:FDO { raw_value: 'test:person' })");
        try {
            writer.writeValueLinks(withLinks(
                    Map.of("test:person", List.of(new Link("AFFILIATED_WITH", "test:org"))), "test:org"));

            writer.writeValueLinks(withLinks(Map.of("test:other", List.of())));

            assertThat(linked("test:person", "AFFILIATED_WITH", "test:org")).isTrue();
        } finally {
            cleanUp();
        }
    }

    @Test
    void aCircleOfLinkedValuesIsWrittenOnceAndRemovedAsAWhole() {
        var writer = new GraphWriter(graph);
        var nodesBefore = count("MATCH (n) RETURN count(n)");
        graph.write("MERGE (p:Value:FDO { raw_value: 'test:person' })");
        var circle = withLinks(Map.of(
                "test:person", List.of(new Link("AFFILIATED_WITH", "test:a")),
                "test:a", List.of(new Link("HAS_PARENT", "test:b"), new Link("HAS_PARENT", "test:a")),
                "test:b", List.of(new Link("HAS_PARENT", "test:a"))),
                "test:a", "test:b");
        try {
            writer.writeValueLinks(circle);
            var edges = count("MATCH ()-[r]->() RETURN count(r)");
            writer.writeValueLinks(circle);

            assertThat(count("MATCH ()-[r]->() RETURN count(r)")).isEqualTo(edges);
            assertThat(linked("test:a", "HAS_PARENT", "test:b")).isTrue();
            assertThat(linked("test:b", "HAS_PARENT", "test:a")).isTrue();
            assertThat(linked("test:a", "HAS_PARENT", "test:a")).isTrue();

            // as long as the person reaches the circle, none of it goes
            writer.writeValueLinks(withLinks(Map.of("test:b", List.of())));
            assertThat(exists("test:a")).isTrue();
            assertThat(exists("test:b")).isTrue();

            // once it does not, the values keep each other alive no longer
            writer.writeValueLinks(withLinks(Map.of("test:person", List.of())));
            assertThat(exists("test:a")).isFalse();
            assertThat(exists("test:b")).isFalse();
            assertThat(exists("test:person")).isTrue();
        } finally {
            cleanUp();
        }
        assertThat(count("MATCH (n) RETURN count(n)")).isEqualTo(nodesBefore);
    }

    @Test
    void aValueThatIsStillAnAttributeValueKeepsItsLinkedValues() {
        var writer = new GraphWriter(graph);
        var nodesBefore = count("MATCH (n) RETURN count(n)");
        var pid = "test/linked-fdo";
        var kept = new Attr(NAME, "test:kept");
        var orcid = new Attr(CONTACT, "test:orcid");
        var links = Map.of("test:orcid", List.of(new Link("AFFILIATED_WITH", "test:org")),
                "test:org", List.<Link>of());
        var enrichment = withLinks(links, "test:orcid", "test:org");
        try {
            writer.ingestFdos(List.of(pid), Map.of(pid, List.of(kept, orcid)), enrichment);
            assertThat(linked("test:orcid", "AFFILIATED_WITH", "test:org")).isTrue();
            assertThat(props("test:org")).containsEntry("name", "name of test:org");

            // an FDO of its own uses the ORCiD, too, but not the organization directly
            var other = "test/other-fdo";
            writer.ingestFdos(List.of(other), Map.of(other, List.of(orcid)), enrichment);

            // the first FDO drops the ORCiD, which the other still has
            writer.ingestFdos(List.of(pid), Map.of(pid, List.of(kept)), new Enrichment(Map.of(), Map.of()));
            assertThat(exists("test:orcid")).isTrue();
            assertThat(exists("test:org")).isTrue();

            // now nobody has it, so the organization only the ORCiD pointed at goes with it
            writer.ingestFdos(List.of(other), Map.of(other, List.of()), new Enrichment(Map.of(), Map.of()));
            assertThat(exists("test:orcid")).isFalse();
            assertThat(exists("test:org")).isFalse();
            assertThat(exists("test:kept")).isTrue();
        } finally {
            cleanUp();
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