package edu.kit.datamanager.fdograph.ingest.pipeline;

import static edu.kit.datamanager.fdograph.testing.Fixtures.CONTACT;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_TERM;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.enrich.ValueEnricher;
import edu.kit.datamanager.fdograph.testing.Fixtures;
import org.junit.jupiter.api.Test;

class EnrichingTest {

    private final Stores stores = Fixtures.stores();

    @Test
    void propsLeaveBlanksOut() {
        // the name is no alternative of itself; blanks and duplicates go, empty fields too
        var props = Props.of("A licence", Arrays.asList("MIT", "A licence", null, "MIT"), "");

        assertThat(props.name()).isEqualTo("A licence");
        assertThat(props.altNames()).containsExactly("MIT");
        assertThat(props.toMap()).containsOnlyKeys("name", "alt_names");
    }

    @Test
    void enrichersAreDiscoveredByName() {
        assertThat(Fixtures.enrichers()).extracting(ValueEnricher::name).containsExactly("OntologyTerms", "Orcids");
    }

    @Test
    void enrichesAnInfoTypeFromItsRegistryEntry() {
        var props = Enriching.enrichInfoType(CONTACT, stores);

        assertThat(props.name()).isEqualTo("contact");
        assertThat(props.description()).startsWith("A web-resolvable pointer");
    }

    @Test
    void anUnregisteredInfoTypeIsNamedAfterThePartOfItsHandle() {
        var empty = new Stores(stores.records(), java.util.Map.of("0.SIMPLE/SOFTWARE_LOCATION", java.util.Map.of()), stores.values());

        var props = Enriching.enrichInfoType("0.SIMPLE/SOFTWARE_LOCATION", empty);

        assertThat(props.name()).isEqualTo("SOFTWARE_LOCATION");
        assertThat(props.altNames()).containsExactly("SOFTWARE LOCATION");
        assertThat(props.description()).isNull();
    }

    @Test
    void splitsCamelCase() {
        assertThat(Enriching.splitCamelCase("dateCreatedRfc3339")).isEqualTo("date Created Rfc 3339");
        assertThat(Enriching.splitCamelCase("licenseURL")).isEqualTo("license URL");
        assertThat(Enriching.splitCamelCase("MIMEType")).isEqualTo("MIME Type");
        assertThat(Enriching.splitCamelCase("Chemical Formula")).isEqualTo("Chemical Formula");
    }

    @Test
    void nonAsciiLettersSplitWordsAsInThePythonProject() {
        // the letter ranges are ASCII-only in both, so the output stays the same as the Python one
        assertThat(Enriching.splitCamelCase("größeAngabe")).isEqualTo("gr e Angabe");
    }

    @Test
    void enrichesByTheEnricherThatGatheredTheValue() {
        var orcid = Enriching.enrichValue(ORCID, stores);
        assertThat(orcid.name()).isEqualTo("Joshua Heck");
        assertThat(orcid.description()).isEqualTo("RWTH Aachen University");

        var term = Enriching.enrichValue(NMR_TERM, stores);
        assertThat(term.name()).isEqualTo("13C nuclear magnetic resonance spectroscopy");
        assertThat(term.altNames()).contains("13C NMR");
        assertThat(term.altNames().subList(0, 2)).containsExactly("13C NMR spectroscopy", "13C NMR");
    }

    @Test
    void leavesUnclaimedValuesBare() {
        // a literal is the graph writer's business, so enrichment alone leaves these bare
        assertThat(Enriching.enrichValue("Dataset", stores)).isEqualTo(Props.EMPTY);
        assertThat(Enriching.enrichValue("nobody claims this", stores)).isEqualTo(Props.EMPTY);
    }

    @Test
    void enrichesEveryTermOfTheFdosOnce() {
        var enrichment = Enriching.enrichFdos(List.copyOf(stores.records().keySet()), stores);

        assertThat(enrichment.infoTypes()).hasSize(16);
        assertThat(enrichment.values()).hasSize(45 + 2 - 2);
    }

    @Test
    void enrichesMappingEndsAndAuthors() {
        var mappings = Fixtures.mappings();

        var enrichment = Enriching.enrichMappings(mappings, stores);

        // the handle ends are info types, the curie ends are predicates and carry no name
        assertThat(enrichment.infoTypes()).hasSize(6).allSatisfy((term, props) -> assertThat(props.name()).isNotNull());
        assertThat(enrichment.value("https://orcid.org/0000-0002-2818-5890").name()).isEqualTo("Said Fathalla");
    }
}