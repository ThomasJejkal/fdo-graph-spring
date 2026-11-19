package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.ELEMENTAL_ANALYSIS;
import static edu.kit.datamanager.fdograph.testing.Fixtures.INDENO_THIOPHENE;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_SPECTROSCOPY;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Results.Triple;
import edu.kit.datamanager.fdograph.core.rdf.RdfService;
import edu.kit.datamanager.fdograph.testing.FixtureGraph;
import org.apache.jena.rdf.model.ModelFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Neo4jTest
class RdfServiceIT {

    private static final String HDL = "https://hdl.handle.net/";

    // hasMetadata of the elemental analysis points at the NMR spectroscopy FDO, which we ingest --
    // so it is the same node and resolves to a link. The one the NMR spectroscopy points at is not
    // in the fixture, so it stays the literal PID.
    private static final String UNINGESTED = "21.T11981/caffbdd9-bbc9-4654-aae3-f852e6398a9e";
    private static final String HAS_METADATA = "hdo:HDO_00006069";

    private static final String CONTACT_2 = "https://orcid.org/0000-0002-4354-4353";
    private static final String CONTACT_3 = "https://orcid.org/0000-0002-9647-8839";
    private static final String CONTACT_4 = "https://orcid.org/0000-0003-2017-4414";
    private static final String CONTACT_5 = "https://orcid.org/0000-0003-4485-8159";

    @Autowired
    RdfService rdf;

    @Autowired
    FixtureGraph fixture;

    @Test
    void exportTriples() {
        // contact, dateCreatedRfc3339 and hasMetadata are the only mapped info types the FDOs
        // carry, and only schema:dateCreated subsumes the date -- schema:dateModified is narrower
        assertThat(rdf.exportTriples(fixture.fdoPids())).containsExactlyInAnyOrder(
                new Triple(HDL + ELEMENTAL_ANALYSIS, HAS_METADATA, HDL + NMR_SPECTROSCOPY),
                new Triple(HDL + ELEMENTAL_ANALYSIS, "schema:contactPoints", ORCID),
                new Triple(HDL + ELEMENTAL_ANALYSIS, "schema:contactPoints", CONTACT_2),
                new Triple(HDL + ELEMENTAL_ANALYSIS, "schema:contactPoints", CONTACT_3),
                new Triple(HDL + ELEMENTAL_ANALYSIS, "schema:dateCreated", "2023-09-18T00:00:00"),
                new Triple(HDL + INDENO_THIOPHENE, "schema:contactPoints", CONTACT_4),
                new Triple(HDL + INDENO_THIOPHENE, "schema:contactPoints", CONTACT_5),
                new Triple(HDL + INDENO_THIOPHENE, "schema:dateCreated", "2024-12-03T00:00:00"),
                new Triple(HDL + NMR_SPECTROSCOPY, HAS_METADATA, UNINGESTED),
                new Triple(HDL + NMR_SPECTROSCOPY, "schema:dateCreated", "2015-05-11T00:00:00"));
    }

    @Test
    void exportTriplesOfOneFdo() {
        assertThat(rdf.exportTriples(List.of(NMR_SPECTROSCOPY))).containsExactlyInAnyOrder(
                new Triple(HDL + NMR_SPECTROSCOPY, HAS_METADATA, UNINGESTED),
                new Triple(HDL + NMR_SPECTROSCOPY, "schema:dateCreated", "2015-05-11T00:00:00"));
    }

    @Test
    void exportModel() {
        var model = rdf.exportModel(fixture.fdoPids());

        var expected = ModelFactory.createDefaultModel();
        expected.read(new StringReader("""
                @prefix hdo: <https://purls.helmholtz-metadaten.de/hob/> .
                @prefix orcid: <https://orcid.org/> .
                @prefix schema: <https://schema.org/> .
                <%1$s%2$s> hdo:HDO_00006069 <%1$s%3$s> ;
                    schema:contactPoints orcid:0000-0001-8895-1289,
                        orcid:0000-0002-4354-4353,
                        orcid:0000-0002-9647-8839 ;
                    schema:dateCreated "2023-09-18T00:00:00" .
                <%1$s%4$s> schema:contactPoints orcid:0000-0003-2017-4414,
                        orcid:0000-0003-4485-8159 ;
                    schema:dateCreated "2024-12-03T00:00:00" .
                <%1$s%3$s> hdo:HDO_00006069 "%5$s" ;
                    schema:dateCreated "2015-05-11T00:00:00" .
                """.formatted(HDL, ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY, INDENO_THIOPHENE, UNINGESTED)), null, "TURTLE");

        assertThat(model.isIsomorphicWith(expected)).isTrue();
        // provo is bound in the graph but nothing uses it, so it is dropped
        assertThat(model.getNsPrefixMap()).containsOnlyKeys("hdo", "orcid", "schema");
    }
}