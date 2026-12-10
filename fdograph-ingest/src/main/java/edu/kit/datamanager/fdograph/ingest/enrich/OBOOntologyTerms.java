package edu.kit.datamanager.fdograph.ingest.enrich;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.stereotype.Component;

/** Labels, synonyms and definitions of ontology terms, resolved through the EBI OLS4. */
@Component
public class OBOOntologyTerms implements ValueEnricher {

    /**
     * Ontology-term IRIs that OLS can resolve. Only OBO purls appear in the data today; add
     * hosts (identifiers.org, purl.org, ...) here as new ones show up.
     */
    private static final List<String> IRI_HOSTS = List.of("http://purl.obolibrary.org", "https://purl.obolibrary.org");

    private final HttpFetcher http;

    public OBOOntologyTerms(HttpFetcher http) {
        this.http = http;
    }

    /** OBO ontologies are released about monthly, and a term''s label or definition seldom changes. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(30);
    }

    @Override
    public boolean matches(String value) {
        return IRI_HOSTS.stream().anyMatch(value::startsWith);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> fetch(String term) {
        // The IRI is only an identifier (an OBO purl redirects to the whole ontology file), so
        // resolve the term via OLS4 by IRI. OLS indexes many ontologies and returns the term from
        // every one that imports it; keep the defining one.
        String query = "iri=" + URLEncoder.encode(term, StandardCharsets.UTF_8);
        var body = http.getJson("https://www.ebi.ac.uk/ols4/api/terms?" + query, Map.of());
        var embedded = body.get("_embedded") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.<String, Object>of();
        var terms = embedded.get("terms") instanceof List<?> l ? (List<Map<String, Object>>) l : List.<Map<String, Object>>of();
        if (terms.isEmpty()) {
            return Map.of();
        }
        var chosen = terms.stream()
                .filter(t -> Boolean.TRUE.equals(t.get("is_defining_ontology")))
                .findFirst()
                .orElse(terms.getFirst());
        var entry = new HashMap<>(chosen);
        entry.remove("_links"); // drop HATEOAS navigation; keep everything else
        return entry;
    }

    @Override
    public Props enrich(String value, Map<String, Object> entry) {
        var synonyms = asStrings(entry.get("synonyms"));
        String description = String.join("\n", asStrings(entry.get("description")));
        return Props.of((String) entry.get("label"), synonyms, description);
    }

    /** A JSON field that is sometimes a scalar, sometimes a list, sometimes absent. */
    static List<String> asStrings(Object field) {
        var strings = new ArrayList<String>();
        if (field instanceof List<?> list) {
            list.forEach(item -> strings.add(String.valueOf(item)));
        } else if (field != null) {
            strings.add(String.valueOf(field));
        }
        return strings;
    }
}