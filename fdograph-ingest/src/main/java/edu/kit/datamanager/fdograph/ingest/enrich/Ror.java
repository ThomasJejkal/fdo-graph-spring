package edu.kit.datamanager.fdograph.ingest.enrich;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Names and parent organizations of ROR IDs, from the ROR API. An organization is linked to its parents only,
 * not to its children or related organizations: that keeps the graph free of inverse duplicates, and the
 * recursion from fanning out into every institute of a large university.
 */
@Component
public class Ror implements ValueEnricher {

    public static final String NAMESPACE = "https://ror.org/";

    /** The relationship type between an organization and its parent organizations. */
    public static final String HAS_PARENT = "HAS_PARENT";

    private static final int NOT_FOUND = 404;
    private static final String ROR_DISPLAY = "ror_display";

    private static final String API = "https://api.ror.org/v2/organizations/";

    private final HttpFetcher http;
    private final String api;

    @Autowired
    public Ror(HttpFetcher http) {
        this(http, API);
    }

    public Ror(HttpFetcher http, String api) {
        this.http = http;
        this.api = api;
    }

    /** ROR publishes a new data release every few weeks, and most organizations stay as they are. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(30);
    }

    @Override
    public String prefix() {
        return "ror";
    }

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    /** The API is rate limited, so go easy on it. */
    @Override
    public int threads() {
        return 2;
    }

    @Override
    public Map<String, Object> fetch(String term) {
        String rorId = term.substring(NAMESPACE.length()).replaceAll("^/+|/+$", "");
        try {
            return http.getJson(api + rorId, Map.of("Accept", "application/json"));
        } catch (HttpFetcher.HttpFetchException e) {
            if (e.status() == NOT_FOUND) { // an ID that does not exist (anymore)
                return Map.of();
            }
            throw e;
        }
    }

    /** The display name is the name, all other names (labels, aliases, acronyms) are alternatives. */
    @Override
    @SuppressWarnings("unchecked")
    public Props enrich(String value, Map<String, Object> entry) {
        if (entry == null || !(entry.get("names") instanceof List<?> names)) {
            return Props.EMPTY;
        }
        String name = null;
        var altNames = new LinkedHashSet<String>();
        for (Object item : names) {
            var rorName = (Map<String, Object>) item;
            var nameValue = (String) rorName.get("value");
            if (name == null && ((List<Object>) rorName.get("types")).contains(ROR_DISPLAY)) {
                name = nameValue;
            } else {
                altNames.add(nameValue);
            }
        }
        return Props.of(name, altNames, null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Link> references(String term, Map<String, Object> entry) {
        if (entry == null || !(entry.get("relationships") instanceof List<?> relationships)) {
            return List.of();
        }
        var links = new LinkedHashSet<Link>();
        for (Object item : relationships) {
            var relationship = (Map<String, Object>) item;
            if ("parent".equals(relationship.get("type"))) {
                links.add(new Link(HAS_PARENT, (String) relationship.get("id")));
            }
        }
        return List.copyOf(links);
    }
}
