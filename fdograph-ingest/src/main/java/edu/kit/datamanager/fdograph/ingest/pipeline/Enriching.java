package edu.kit.datamanager.fdograph.ingest.pipeline;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Enrichment;
import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.core.model.Props;

/** Collection all enrichment information for each node, i.e., FDO and Mapping.
 * As a result, Enrichment information for types and values are returned for being written to the graph. */
public final class Enriching {

    /** A capitalized or lowercase word, an acronym, or a number. */
    private static final Pattern WORD =
            Pattern.compile("[A-Z]?[a-z]+|[A-Z]+(?![a-z])|\\d+", Pattern.UNICODE_CHARACTER_CLASS);

    private Enriching() {
    }

    /** The fulltext analyzer keeps camelCase as one token, so the words are indexed separately. */
    public static String splitCamelCase(String name) {
        var words = new ArrayList<String>();
        var matcher = WORD.matcher(name);
        while (matcher.find()) {
            words.add(matcher.group());
        }
        return String.join(" ", words);
    }

    /**Create a Props node for the provided type. It will use the cached information from stores to obtain name
     * and description and set it as altNames and description to the Props. If the cache does not contain the type,
     * the suffix of the type pid/url is used. If the name is in camelcase, it will be split in multiple words to
     * improve findability.
     *
     * @param infoType The type, i.e., PID or URL.
     * @param stores The cached information for all types.
     *
     * @return The Props for the graph node.
     */
    public static Props enrichInfoType(String infoType, Stores stores) {
        //check for cached value
        var entry = stores.infoTypes().get(infoType);
        boolean registered = entry != null && !entry.isEmpty();

        //use either name attribute if cached or last path segment if not cached
        String name = registered
                ? text(entry.get("name"))
                : infoType.substring(infoType.lastIndexOf('/') + 1);

        //split name to resolve potential camel case
        String splitName = name == null || name.isEmpty() ? null : splitCamelCase(name);
        //return props with name, splits as altNames, and optional description
        return Props.of(name, java.util.Collections.singletonList(splitName),
                registered ? text(entry.get("description")) : null);
    }

    /**
     *  Enrich the provided value if enrichment information is in the provided cache. If not, an empty node is
     *  returned.
     *
     * @param value The value to add enrichment information for.
     * @param stores The cached information for all values.
     *
     * @return The Props for the graph node or EMPTY if nothing was cached.
     */
    public static Props enrichValue(String value, Stores stores) {
        //check for cached value
        var stored = stores.values().get(value);
        if (stored == null) {
            return Props.EMPTY;
        }
        //use enricher
        return stored.enricher().enrich(value, stored.entry());
    }

    /**Enrich all FDOs contained in fdoPids. Use already cached information from stores. Enrichment will be done for
     * both, info types and values, and then returned as Enrichment result.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param stores The cached information holding all PID records.
     *
     * @return The Enrichment result for types and values.
     */
    public static Enrichment enrichFdos(List<String> fdoPids, Stores stores) {
        var infoTypes = new LinkedHashMap<String, Props>();
        var values = new LinkedHashMap<String, Props>();
        for (String pid : fdoPids) {
            for (Attr attr : stores.records().get(pid)) {
                //perform the enrichment for the attribute's info type and value
                infoTypes.computeIfAbsent(attr.infoType(), type -> enrichInfoType(type, stores));
                values.computeIfAbsent(attr.value(), value -> enrichValue(value, stores));
            }
        }
        var links = followLinks(values, stores);
        return new Enrichment(infoTypes, values, links);
    }

    /**
     * Follow the links the enrichers declare for the provided values, and for the values these link to, and so on.
     * The props of every value found this way are added to values, as they only exist through the links. A link is
     * only taken if its target was gathered, i.e., claimed by an enricher and within the depth limit of the gathering,
     * so the walk ends with what was gathered. Values already visited are not visited again, which makes
     * circular links harmless.
     *
     * @param values The enriched values to start from, which is extended by the values linked to.
     * @param stores The cached information for all values.
     *
     * @return The links of each gathered value that was reached, which are none for most.
     */
    private static Map<String, List<Link>> followLinks(Map<String, Props> values, Stores stores) {
        var links = new LinkedHashMap<String, List<Link>>();
        var visited = new HashSet<>(values.keySet());
        var queue = new ArrayDeque<>(values.keySet());
        while (!queue.isEmpty()) {
            String value = queue.poll();
            var stored = stores.values().get(value);
            if (stored == null) {
                continue;
            }
            var gathered = stored.enricher().references(value, stored.entry()).stream()
                    .filter(link -> stores.values().containsKey(link.target()))
                    .toList();
            links.put(value, gathered);
            for (Link link : gathered) {
                values.computeIfAbsent(link.target(), target -> enrichValue(target, stores));
                if (visited.add(link.target())) {
                    queue.add(link.target());
                }
            }
        }
        return links;
    }

    /** Perform enrichment for the provided SSSOM mappings. Use cached information from stores. The enrichment will
     * apply type enrichment for the mapping IRI and will apply value enrichment for the mapping author, which should
     * be an ORCiD. The result is returned as Enrichment result.
     *
     * @param mappings The list of read mappings.
     * @param stores The cache containing all mapping information.
     *
     * @return The Enrichment result for type (mapping IRI) and value (mapping author)
     */
    public static Enrichment enrichMappings(List<Mapping> mappings, Stores stores) {
        var infoTypes = new LinkedHashMap<String, Props>();
        var values = new LinkedHashMap<String, Props>();
        for (Mapping mapping : mappings) {
            for (var curie : List.of(mapping.subject(), mapping.object())) {
                if (curie.isHandle()) {
                    infoTypes.computeIfAbsent(curie.name(), type -> enrichInfoType(type, stores));
                }
            }
            values.computeIfAbsent(mapping.author(), author -> enrichValue(author, stores));
        }
        var links = followLinks(values, stores);
        return new Enrichment(infoTypes, values, links);
    }

    /**
     * Helper to transform object to string.
     *
     * @param field The field as object.
     *
     * @return The stringification of field.
     */
    private static String text(Object field) {
        return field == null ? null : String.valueOf(field);
    }
}