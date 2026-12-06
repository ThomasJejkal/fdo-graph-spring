package edu.kit.datamanager.fdograph.ingest.enrich;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.stereotype.Component;

/** Names and current employers of ORCID iDs, from the public ORCID API. Employers with a ROR ID are linked. */
@Component
public class Orcids implements ValueEnricher {

    /** The relationship type between an ORCiD and the organizations of its current employments. */
    public static final String AFFILIATED_WITH = "AFFILIATED_WITH";

    private static final int CONFLICT = 409;

    private final HttpFetcher http;

    public Orcids(HttpFetcher http) {
        this.http = http;
    }

    /** Names rarely change, employments now and then; the record is edited by the person themselves. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(14);
    }

    @Override
    public String prefix() {
        return "orcid";
    }

    @Override
    public String namespace() {
        return "https://orcid.org/";
    }

    @Override
    public Map<String, Object> fetch(String term) {
        // the two sections needed, the full record is ~70x larger due to works
        // values can carry queries like ?lang=en
        String path = URI.create(term).getPath();
        String orcidId = path.replaceAll("^/+|/+$", "");
        String api = "https://pub.orcid.org/v3.0/" + orcidId;
        var headers = Map.of("Accept", "application/json");
        try {
            return Map.of(
                    "personal-details", http.getJson(api + "/personal-details", headers),
                    "employments", http.getJson(api + "/employments", headers));
        } catch (HttpFetcher.HttpFetchException e) {
            if (e.status() == CONFLICT) { // a deactivated record
                return Map.of();
            }
            throw e;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public Props enrich(String value, Map<String, Object> entry) {
        if (entry == null || entry.isEmpty()) {
            return Props.EMPTY;
        }
        var details = (Map<String, Object>) entry.get("personal-details");
        // the name is null when it is private
        var name = details.get("name") instanceof Map<?, ?> n ? (Map<String, Object>) n : Map.<String, Object>of();
        var givenFamily = new ArrayList<String>();
        for (String field : List.of("given-names", "family-name")) {
            String part = fieldValue(name.get(field));
            if (part != null && !part.isEmpty()) {
                givenFamily.add(part);
            }
        }
        String creditName = fieldValue(name.get("credit-name"));
        String fullName = creditName != null && !creditName.isEmpty() ? creditName : String.join(" ", givenFamily);
        //if profile is private and no credit provided, use 'private' as fullname
        fullName = fullName.isEmpty() ? "private" : fullName;

        //try to obtain the description from the biography
        var biography = details.get("biography") instanceof Map<?, ?> n ? (Map<String, Object>) n : Map.<String, Object>of();
        String description = fieldValue(biography, "content");

        // return ORCiD props
        return Props.of(fullName, List.of(), description);
    }

    /**
     * The organizations the person is affiliated with via ROR, i.e., the ones of the current employments that are
     * identified by a ROR ID. Organizations identified otherwise (GRID, Ringgold, ...) are not resolved.
     */
    @Override
    @SuppressWarnings("unchecked")
    public List<Link> references(String term, Map<String, Object> entry) {
        var links = new LinkedHashSet<Link>();
        for (var organization : currentOrganizations(entry)) {
            if (!(organization.get("disambiguated-organization") instanceof Map<?, ?> disambiguated)) {
                continue;
            }
            var identifier = ((Map<String, Object>) disambiguated).get("disambiguated-organization-identifier");
            var source = ((Map<String, Object>) disambiguated).get("disambiguation-source");
            if ("ROR".equals(source) && identifier instanceof String id && id.startsWith(Ror.NAMESPACE)) {
                links.add(new Link(AFFILIATED_WITH, id));
            }
        }
        return List.copyOf(links);
    }

    /** The organization of each current employment, i.e., one without end date, with duplicates. */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> currentOrganizations(Map<String, Object> entry) {
        var organizations = new ArrayList<Map<String, Object>>();
        if (entry == null || !(entry.get("employments") instanceof Map<?, ?> employments)) {
            return organizations;
        }
        for (Object group : (List<Object>) employments.get("affiliation-group")) {
            for (Object summary : (List<Object>) ((Map<String, Object>) group).get("summaries")) {
                var employment = (Map<String, Object>) ((Map<String, Object>) summary).get("employment-summary");
                if (employment.get("end-date") == null) { // current employments only
                    organizations.add((Map<String, Object>) employment.get("organization"));
                }
            }
        }
        return organizations;
    }

    @SuppressWarnings("unchecked")
    private static String fieldValue(Object field, String key) {
        return field == null ? null : (String) ((Map<String, Object>) field).get(key);
    }
    private static String fieldValue(Object field) {
        return fieldValue(field, "value");
    }
}