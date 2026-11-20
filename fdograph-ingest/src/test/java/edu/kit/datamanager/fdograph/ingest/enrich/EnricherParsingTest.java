package edu.kit.datamanager.fdograph.ingest.enrich;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Props;
import org.junit.jupiter.api.Test;

class EnricherParsingTest {

    private final Orcids orcids = new Orcids(null);
    private final OntologyTerms terms = new OntologyTerms(null);

    private static Map<String, Object> orcid(Map<String, Object> name, Map<String, Object>... employments) {
        var summaries = java.util.Arrays.stream(employments)
                .map(employment -> (Object) Map.of("employment-summary", employment)).toList();
        var details = new java.util.HashMap<String, Object>();
        details.put("name", name);
        return Map.of("personal-details", details,
                "employments", Map.of("affiliation-group", List.of(Map.of("summaries", summaries))));
    }

    private static Map<String, Object> employment(String organization, Object endDate) {
        var employment = new java.util.HashMap<String, Object>();
        employment.put("organization", Map.of("name", organization));
        employment.put("end-date", endDate);
        return employment;
    }

    private static Map<String, Object> field(String value) {
        return Map.of("value", value);
    }

    @Test
    @SuppressWarnings("unchecked")
    void anOrcidIsNamedByItsCreditNameIfThereIsOne() {
        var name = new java.util.HashMap<String, Object>();
        name.put("credit-name", field("J. Heck"));
        name.put("given-names", field("Joshua"));
        name.put("family-name", field("Heck"));

        assertThat(orcids.enrich("x", orcid(name)).name()).isEqualTo("J. Heck");
        name.put("credit-name", null);
        assertThat(orcids.enrich("x", orcid(name)).name()).isEqualTo("Joshua Heck");
    }

    @Test
    @SuppressWarnings("unchecked")
    void anOrcidIsDescribedByItsCurrentEmploymentsWithoutDuplicates() {
        var name = Map.<String, Object>of("given-names", field("A"), "family-name", field("B"));

        var props = orcids.enrich("x", orcid(name,
                employment("KIT", null), employment("KIT", null), employment("Old", Map.of("year", "2020")),
                employment("RWTH", null)));

        assertThat(props.description()).isEqualTo("KIT\nRWTH");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPrivateNameAndADeactivatedRecordLeaveNothing() {
        var privateName = new java.util.HashMap<String, Object>();
        var details = new java.util.HashMap<String, Object>();
        details.put("name", null);
        var entry = Map.<String, Object>of("personal-details", details,
                "employments", Map.of("affiliation-group", List.of()));
        //personal details provided, but private ... expect private value
        assertThat(orcids.enrich("x", entry).name()).isEqualTo("private");
        //no personal details at all, expect null
        assertThat(orcids.enrich("x", Map.of()).name()).isEqualTo(null);

    }

    @Test
    void anOrcidClaimsTheValuesUnderItsNamespace() {
        assertThat(orcids.matches("https://orcid.org/0000-0001-8895-1289")).isTrue();
        assertThat(orcids.matches("https://example.org/0000-0001-8895-1289")).isFalse();
        assertThat(orcids.prefix()).isEqualTo("orcid");
    }

    @Test
    void anOntologyTermClaimsOboPurlsOnly() {
        assertThat(terms.matches("http://purl.obolibrary.org/obo/CHMO_0000595")).isTrue();
        assertThat(terms.matches("https://purl.obolibrary.org/obo/CHMO_0000595")).isTrue();
        assertThat(terms.matches("http://example.org/CHMO_0000595")).isFalse();
    }

    @Test
    void anOntologyTermTakesLabelSynonymsAndDescriptionWhateverTheirShape() {
        var props = terms.enrich("x", Map.of(
                "label", "elemental analysis",
                "synonyms", List.of("CHN analysis", "elemental analysis", "CHN analysis"),
                "description", List.of("one", "two")));
        assertThat(props.name()).isEqualTo("elemental analysis");
        assertThat(props.altNames()).containsExactly("CHN analysis");
        assertThat(props.description()).isEqualTo("one\ntwo");

        var scalar = terms.enrich("x", Map.of("label", "l", "synonyms", "only", "description", "d"));
        assertThat(scalar.altNames()).containsExactly("only");
        assertThat(scalar.description()).isEqualTo("d");

        assertThat(terms.enrich("x", Map.of("label", "l"))).isEqualTo(Props.ofName("l"));
    }
}