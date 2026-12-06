package edu.kit.datamanager.fdograph.ingest.pipeline;

import static edu.kit.datamanager.fdograph.testing.Fixtures.AWI;
import static edu.kit.datamanager.fdograph.testing.Fixtures.AWI_AUTHOR;
import static edu.kit.datamanager.fdograph.testing.Fixtures.CONTACT;
import static edu.kit.datamanager.fdograph.testing.Fixtures.HELMHOLTZ;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_TERM;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID_AT_RWTH;
import static edu.kit.datamanager.fdograph.testing.Fixtures.RWTH;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Link;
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
        assertThat(Fixtures.enrichers()).extracting(ValueEnricher::name).containsExactly("Compounds", "DtrEntries", "Licenses", "OntologyTerms", "Orcids", "Ror",
                "UnescoThesaurus");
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
        //description is no longer used for affiliation
        //assertThat(orcid.description()).isEqualTo("RWTH Aachen University");

        var term = Enriching.enrichValue(NMR_TERM, stores);
        assertThat(term.name()).isEqualTo("13C nuclear magnetic resonance spectroscopy");
        assertThat(term.altNames()).contains("13C NMR");
        assertThat(term.altNames().subList(0, 2)).containsExactly("13C NMR spectroscopy", "13C NMR");
    }

    @Test
    void enrichesLicensesAndRegistryEntries() {
        var license = Enriching.enrichValue("https://spdx.org/licenses/CC-BY-SA-4.0.json", stores);
        assertThat(license.name()).isEqualTo("Creative Commons Attribution Share Alike 4.0 International");
        assertThat(license.altNames()).containsExactly("CC-BY-SA-4.0", "CC BY-SA 4.0");

        var topic = Enriching.enrichValue("http://vocabularies.unesco.org/thesaurus/concept1557", stores);
        assertThat(topic.name()).isEqualTo("Remote sensing");
        assertThat(topic.altNames()).containsExactly("Telemetry", "Sensors");
        assertThat(topic.description()).startsWith("An advanced system of information gathering");

        var profile = Enriching.enrichValue("21.T11148/b9b76f887845e32d29f7", stores);
        assertThat(profile.name()).isEqualTo("HelmholtzKIP");
        assertThat(profile.description()).startsWith("Draft Kernel Information Profile");

        var compound = Enriching.enrichValue("{\"21.T11969/6c4d3deac9a49b65886a\": 232.4, \"21.T11969/f9cb9b53273ce0da7739\": \"https://pubchem.ncbi.nlm.nih.gov/compound/1108\"}", stores);
        assertThat(compound.name()).isEqualTo("Sterone-ring (232.4 g/mol)");
        assertThat(compound.description()).endsWith("(PubChem: https://pubchem.ncbi.nlm.nih.gov/compound/1108)");
    }

    @Test
    void everyEnricherSaysHowLongItsEntriesLive() {
        var ttls = new java.util.HashMap<String, java.time.Duration>();
        for (var enricher : Fixtures.enrichers()) {
            ttls.put(enricher.name(), enricher.ttl());
        }

        assertThat(ttls.values()).allSatisfy(ttl -> assertThat(ttl).isPositive());
        assertThat(ttls).containsEntry("DtrEntries", java.time.Duration.ofDays(7))
                .containsEntry("Orcids", java.time.Duration.ofDays(14))
                .containsEntry("Ror", java.time.Duration.ofDays(30))
                .containsEntry("UnescoThesaurus", java.time.Duration.ofDays(90));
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
        // plus RWTH, which two of the ORCiDs link to
        assertThat(enrichment.values()).hasSize(45 + 2 - 2 + 1);
    }

    @Test
    void followsLinksToTheirTargetsAndEnrichesThose() {
        var enrichment = Enriching.enrichFdos(List.copyOf(stores.records().keySet()), stores);

        assertThat(enrichment.links(ORCID_AT_RWTH)).containsExactly(new Link("AFFILIATED_WITH", RWTH));
        // the ORCiD of a record that names the organization by GRID only has no link
        assertThat(enrichment.links(ORCID)).isEmpty();
        assertThat(enrichment.value(RWTH).name()).isEqualTo("RWTH Aachen University");
        assertThat(enrichment.value(RWTH).altNames()).contains("RWTH", "RWTH Aachen");
        // RWTH has no parent in ROR, but it was gathered, so it is listed with no links
        assertThat(enrichment.links(RWTH)).isEmpty();
        assertThat(enrichment.links()).containsKeys(ORCID_AT_RWTH, RWTH);
    }

    @Test
    void followsLinksFromMappingAuthorsAcrossSeveralLevels() {
        var enrichment = Enriching.enrichMappings(Fixtures.mappings(), stores);

        // the author is affiliated with AWI, which is part of the Helmholtz Association
        assertThat(enrichment.links(AWI_AUTHOR)).containsExactly(new Link("AFFILIATED_WITH", AWI));
        assertThat(enrichment.links(AWI)).containsExactly(new Link("HAS_PARENT", HELMHOLTZ));
        assertThat(enrichment.value(HELMHOLTZ).name()).isEqualTo("Helmholtz Association of German Research Centres");
        assertThat(enrichment.links(HELMHOLTZ)).isEmpty();
    }

    @Test
    void ignoresLinksToValuesThatWereNotGathered() {
        var orcid = stores.values().get(ORCID_AT_RWTH);
        var withoutRor = new Stores(stores.records(), stores.infoTypes(), stores.values().entrySet().stream()
                .filter(entry -> !entry.getKey().startsWith("https://ror.org/"))
                .collect(java.util.stream.Collectors.toMap(
                        java.util.Map.Entry::getKey, java.util.Map.Entry::getValue)));

        var enrichment = Enriching.enrichFdos(List.copyOf(stores.records().keySet()), withoutRor);

        assertThat(orcid.enricher().references(ORCID_AT_RWTH, orcid.entry())).isNotEmpty();
        assertThat(enrichment.links(ORCID_AT_RWTH)).isEmpty();
        assertThat(enrichment.values()).doesNotContainKey(RWTH);
    }

    @Test
    void circularLinksEndTheWalk() {
        var circular = new ValueEnricher() {
            @Override
            public boolean matches(String term) {
                return term.startsWith("loop:");
            }

            @Override
            public java.util.Map<String, Object> fetch(String term) {
                return java.util.Map.of();
            }

            @Override
            public Props enrich(String term, java.util.Map<String, Object> entry) {
                return Props.ofName(term);
            }

            @Override
            public List<Link> references(String term, java.util.Map<String, Object> entry) {
                // a -> b -> c -> a, and a links to itself
                return switch (term) {
                    case "loop:a" -> List.of(new Link("NEXT", "loop:b"), new Link("NEXT", "loop:a"));
                    case "loop:b" -> List.of(new Link("NEXT", "loop:c"));
                    default -> List.of(new Link("NEXT", "loop:a"));
                };
            }
        };
        var values = new java.util.LinkedHashMap<String, Stores.ValueEntry>();
        for (String term : List.of("loop:a", "loop:b", "loop:c")) {
            values.put(term, new Stores.ValueEntry(circular, java.util.Map.of()));
        }
        var attr = new Attr("t/type", "loop:a");
        var circularStores = new Stores(java.util.Map.of("fdo", List.of(attr)), java.util.Map.of(), values);

        var enrichment = Enriching.enrichFdos(List.of("fdo"), circularStores);

        assertThat(enrichment.values()).containsOnlyKeys("loop:a", "loop:b", "loop:c");
        assertThat(enrichment.links("loop:a")).containsExactly(new Link("NEXT", "loop:b"), new Link("NEXT", "loop:a"));
        assertThat(enrichment.links("loop:c")).containsExactly(new Link("NEXT", "loop:a"));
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