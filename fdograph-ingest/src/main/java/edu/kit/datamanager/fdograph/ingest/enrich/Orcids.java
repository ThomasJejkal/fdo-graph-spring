package edu.kit.datamanager.fdograph.ingest.enrich;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.stereotype.Component;

/** Names and current employers of ORCID iDs, from the public ORCID API. */
@Component
public class Orcids implements ValueEnricher {

    private static final int CONFLICT = 409;

    private final HttpFetcher http;

    public Orcids(HttpFetcher http) {
        this.http = http;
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
        var organizations = new LinkedHashSet<String>();
        var employments = (Map<String, Object>) entry.get("employments");
        for (Object group : (List<Object>) employments.get("affiliation-group")) {
            for (Object summary : (List<Object>) ((Map<String, Object>) group).get("summaries")) {
                var employment = (Map<String, Object>) ((Map<String, Object>) summary).get("employment-summary");
                if (employment.get("end-date") == null) { // current employments only
                    organizations.add((String) ((Map<String, Object>) employment.get("organization")).get("name"));
                }
            }
            // department-name left out: topical words like "Organic Chemistry" spam search
        }
        // return ORCiD props
        return Props.of(fullName, List.of(), String.join("\n", organizations));
    }

    @SuppressWarnings("unchecked")
    private static String fieldValue(Object field) {
        return field == null ? null : (String) ((Map<String, Object>) field).get("value");
    }
}