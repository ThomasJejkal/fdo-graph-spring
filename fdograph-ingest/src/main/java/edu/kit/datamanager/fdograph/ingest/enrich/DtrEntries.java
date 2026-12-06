package edu.kit.datamanager.fdograph.ingest.enrich;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Names and descriptions of the data types and profiles that appear as values, e.g. the profile an FDO
 * conforms to. They are PIDs of entries in a Data Type Registry, which the handle resolves to a JSON
 * definition; of that only the top-level {@code name} and {@code description} are taken.
 */
@Component
public class DtrEntries implements ValueEnricher {

    /** A DTR PID, such as {@code 21.T11148/20dab4d8e6f07348d173}: a handle prefix and 20 hex digits. */
    private static final Pattern DTR_PID = Pattern.compile("^\\d+\\.T\\d+/[0-9a-f]{20}$", Pattern.CASE_INSENSITIVE);

    private static final int BAD_REQUEST = 400;
    private static final int NOT_FOUND = 404;
    private static final String RESOLVER = "https://hdl.handle.net/";

    private final HttpFetcher http;
    private final String resolver;

    @Autowired
    public DtrEntries(HttpFetcher http) {
        this(http, RESOLVER);
    }

    public DtrEntries(HttpFetcher http, String resolver) {
        this.http = http;
        this.resolver = resolver;
    }

    @Override
    public int threads() {
        return 2;
    }

    /** Entries of the registry are edited by their owners, in bursts while a profile is built. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(7);
    }

    @Override
    public boolean matches(String term) {
        return term != null && DTR_PID.matcher(term).matches();
    }

    /** An entry is cached with just what is used, as the definitions can be big. */
    @Override
    public Map<String, Object> fetch(String term) {
        var response = http.get(resolver + term + "?locatt=view:json", Map.of("Accept", "application/json"));
        if (response.status() == BAD_REQUEST || response.status() == NOT_FOUND) { // an unregistered PID
            return Map.of();
        }
        if (response.isError()) {
            throw new HttpFetcher.HttpFetchException(resolver + term, response);
        }
        // a PID that is no DTR entry may resolve to anything, e.g. a landing page
        String body = response.body();
        if (body == null || !body.stripLeading().startsWith("{")) {
            return Map.of();
        }
        var definition = http.parseObject(body);
        var entry = new LinkedHashMap<String, Object>();
        for (String key : List.of("name", "description")) {
            if (definition.get(key) instanceof String text && !text.isBlank()) {
                entry.put(key, text);
            }
        }
        return entry;
    }

    @Override
    public Props enrich(String term, Map<String, Object> entry) {
        if (entry == null) {
            return Props.EMPTY;
        }
        return Props.of((String) entry.get("name"), List.of(), (String) entry.get("description"));
    }
}
