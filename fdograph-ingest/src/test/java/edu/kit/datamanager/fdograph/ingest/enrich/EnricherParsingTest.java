package edu.kit.datamanager.fdograph.ingest.enrich;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Props;
import org.junit.jupiter.api.Test;

class EnricherParsingTest {

    private final Orcids orcids = new Orcids(null);
    private final OBOOntologyTerms terms = new OBOOntologyTerms(null);
    private final Ror ror = new Ror(null);



     private static Map<String, Object> orcid(Map<String, Object> name, Map<String, Object> biography, Map<String, Object>... employments) {
        var summaries = java.util.Arrays.stream(employments)
                .map(employment -> (Object) Map.of("employment-summary", employment)).toList();
        var details = new java.util.HashMap<String, Object>();
        details.put("name", name);
        details.put("biography", biography);
        return Map.of("personal-details", details,
                "employments", Map.of("affiliation-group", List.of(Map.of("summaries", summaries))));
    }

    private static Map<String, Object> employment(String organization, Object endDate) {
        var employment = new java.util.HashMap<String, Object>();
        employment.put("organization", Map.of("name", organization));
        employment.put("end-date", endDate);
        return employment;
    }

    private static Map<String, Object> biography() {
        var biography = new java.util.HashMap<String, Object>();
        biography.put("content", "My biography stands here.");
        return biography;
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

        assertThat(orcids.enrich("x", orcid(name, Map.<String, Object>of())).name()).isEqualTo("J. Heck");
        name.put("credit-name", null);
        assertThat(orcids.enrich("x", orcid(name, Map.<String, Object>of())).name()).isEqualTo("Joshua Heck");
    }

    @Test
    @SuppressWarnings("unchecked")
    void anOrcidIsDescribedByItsCurrentEmploymentsWithoutDuplicates() {
        var name = Map.<String, Object>of("given-names", field("A"), "family-name", field("B"));
        var props = orcids.enrich("x", orcid(name, biography(),
                employment("KIT", null),
                employment("KIT", null),
                employment("Old", Map.of("year", "2020")),
                employment("RWTH", null)));

        assertThat(props.description()).isEqualTo("My biography stands here.");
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

    private static Map<String, Object> employmentAt(String organization, Object endDate, String source, String id) {
        var employment = employment(organization, endDate);
        employment.put("organization", Map.of("name", organization,
                "disambiguated-organization", Map.of(
                        "disambiguated-organization-identifier", id, "disambiguation-source", source)));
        return employment;
    }

    @Test
    @SuppressWarnings("unchecked")
    void anOrcidLinksTheRorOrganizationsOfItsCurrentEmploymentsOnly() {
        var name = Map.<String, Object>of("given-names", field("A"), "family-name", field("B"));
        var entry = orcid(name,
                employmentAt("KIT", null, "ROR", "https://ror.org/04t3en479"),
                employmentAt("KIT again", null, "ROR", "https://ror.org/04t3en479"),
                employmentAt("RWTH", null, "ROR", "https://ror.org/04xfq0f34"),
                employmentAt("Old", Map.of("year", "2020"), "ROR", "https://ror.org/032e6b942"),
                employmentAt("Aachen", null, "GRID", "grid.1957.a"),
                employmentAt("Karlsruhe", null, "RINGGOLD", "150232"),
                employment("Unidentified", null));

        assertThat(orcids.references("x", entry)).containsExactly(
                new Link(Orcids.AFFILIATED_WITH, "https://ror.org/04t3en479"),
                new Link(Orcids.AFFILIATED_WITH, "https://ror.org/04xfq0f34"));
    }

    @Test
    void anOrcidWithoutEmploymentsOrAnUnresolvedRecordLinksNothing() {
        assertThat(orcids.references("x", Map.of())).isEmpty();
        assertThat(orcids.references("x", orcid(Map.of(), Map.of()))).isEmpty();
    }

    @Test
    void aRorIdIsNamedByItsDisplayNameAndHasTheOtherNamesAsAlternatives() {
        var entry = Map.<String, Object>of("names", List.of(
                Map.of("value", "AWI", "types", List.of("acronym")),
                Map.of("value", "Alfred-Wegener-Institut", "types", List.of("ror_display", "label")),
                Map.of("value", "Alfred Wegener Institute", "types", List.of("alias"))));

        var props = ror.enrich("x", entry);

        assertThat(props.name()).isEqualTo("Alfred-Wegener-Institut");
        assertThat(props.altNames()).containsExactly("AWI", "Alfred Wegener Institute");
        assertThat(ror.enrich("x", Map.of())).isEqualTo(Props.EMPTY);
    }

    @Test
    void aRorIdLinksItsParentsOnly() {
        var entry = Map.<String, Object>of("relationships", List.of(
                Map.of("type", "child", "id", "https://ror.org/00tea5y39"),
                Map.of("type", "related", "id", "https://ror.org/000p86k36"),
                Map.of("type", "parent", "id", "https://ror.org/0281dp749"),
                Map.of("type", "parent", "id", "https://ror.org/0281dp749")));

        assertThat(ror.references("x", entry)).containsExactly(new Link(Ror.HAS_PARENT, "https://ror.org/0281dp749"));
        assertThat(ror.references("x", Map.of())).isEmpty();
    }

    @Test
    void aRorEnricherClaimsTheValuesUnderItsNamespace() {
        assertThat(ror.matches("https://ror.org/04xfq0f34")).isTrue();
        assertThat(ror.matches("https://example.org/04xfq0f34")).isFalse();
        assertThat(ror.prefix()).isEqualTo("ror");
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