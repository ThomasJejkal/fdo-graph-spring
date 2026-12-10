package edu.kit.datamanager.fdograph.ingest.enrich;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * English labels and definitions of the concepts of the UNESCO Thesaurus, such as
 * {@code http://vocabularies.unesco.org/thesaurus/concept1557}, from the Skosmos REST API of
 * vocabularies.unesco.org. The API only knows the concept URIs with {@code http}, so a value with {@code https}
 * is asked for as {@code http}.
 */
@Component
public class UnescoThesaurus implements ValueEnricher {

    private static final Pattern CONCEPT_URI = Pattern.compile(
            "^https?://vocabularies\\.unesco\\.org/thesaurus/[A-Za-z0-9._-]+/?$");

    private static final String LANGUAGE = "en";
    private static final int NOT_FOUND = 404;
    private static final String API = "https://vocabularies.unesco.org/rest/v1/unesco/data";

    private final HttpFetcher http;
    private final String api;

    @Autowired
    public UnescoThesaurus(HttpFetcher http) {
        this(http, API);
    }

    public UnescoThesaurus(HttpFetcher http, String api) {
        this.http = http;
        this.api = api;
    }

    @Override
    public int threads() {
        return 2;
    }

    /** The thesaurus is revised a few times a year at most. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(90);
    }

    @Override
    public boolean matches(String term) {
        return term != null && CONCEPT_URI.matcher(term).matches();
    }

    /**
     * The API answers with the concept and every concept it is related to, narrower or broader than; of that
     * only the concept's own English {@code prefLabel}, {@code altLabel}s and {@code scopeNote} are kept.
     */
    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> fetch(String term) {
        String uri = "http://" + term.substring(term.indexOf("://") + 3).replaceAll("/+$", "");
        Map<String, Object> body;
        try {
            body = http.getJson(api + "?format=application/json&uri=" + URLEncoder.encode(uri, StandardCharsets.UTF_8),
                    Map.of("Accept", "application/json"));
        } catch (HttpFetcher.HttpFetchException e) {
            if (e.status() == NOT_FOUND) { // a concept that does not exist (anymore)
                return Map.of();
            }
            throw e;
        }
        if (!(body.get("graph") instanceof List<?> graph)) {
            return Map.of();
        }
        for (Object item : graph) {
            if (item instanceof Map<?, ?> node && uri.equals(node.get("uri"))) {
                var concept = (Map<String, Object>) node;
                var entry = new LinkedHashMap<String, Object>();
                entry.put("prefLabel", english(concept.get("prefLabel")).stream().findFirst().orElse(null));
                entry.put("altLabels", english(concept.get("altLabel")));
                entry.put("scopeNote", english(concept.get("skos:scopeNote")).stream().findFirst().orElse(null));
                return entry;
            }
        }
        return Map.of();
    }

    /** The label is the name, its synonyms the alternative names, the scope note the definition. */
    @Override
    public Props enrich(String term, Map<String, Object> entry) {
        if (entry == null) {
            return Props.EMPTY;
        }
        return Props.of((String) entry.get("prefLabel"), OBOOntologyTerms.asStrings(entry.get("altLabels")),
                (String) entry.get("scopeNote"));
    }

    /** The English values of a language-tagged field, which is one object, or a list of them, or absent. */
    private static List<String> english(Object field) {
        var texts = new ArrayList<String>();
        var items = field instanceof List<?> list ? list : field == null ? List.of() : List.of(field);
        for (Object item : items) {
            if (item instanceof Map<?, ?> tagged && LANGUAGE.equals(tagged.get("lang"))
                    && tagged.get("value") instanceof String text) {
                texts.add(text);
            }
        }
        return texts;
    }
}
