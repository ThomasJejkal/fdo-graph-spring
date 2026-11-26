package edu.kit.datamanager.fdograph.core.model;

import java.util.List;
import java.util.Map;

/**
 * The enrichment results to add to the nodes of the graph.
 *
 * @param infoTypes The props of each info type.
 * @param values    The props of each value. Besides the values of attributes and mapping authors, this holds the
 *                  values they link to, directly or indirectly, as these only exist through the links.
 * @param links     For each value that was enriched, the links it declares, which may be none. A value that is
 *                  listed with no links has lost all links it had before, which the graph writer takes into account.
 */
public record Enrichment(Map<String, Props> infoTypes, Map<String, Props> values, Map<String, List<Link>> links) {

    /** An enrichment without any links between values. */
    public Enrichment(Map<String, Props> infoTypes, Map<String, Props> values) {
        this(infoTypes, values, Map.of());
    }

    /**Get the infotype of the provided term or EMPTY as default.
     *
     * @param term The term to get the infotype for.
     *
     * @return The term or EMPTY
     */
    public Props infoType(String term) {
        return infoTypes.getOrDefault(term, Props.EMPTY);
    }

    /**Get the value of the provided term or EMPTY as default.
     *
     * @param term The term to get the value for.
     *
     * @return The term or EMPTY
     */
    public Props value(String term) {
        return values.getOrDefault(term, Props.EMPTY);
    }

    /**Get the links of the provided value or an empty list as default.
     *
     * @param term The value to get the links for.
     *
     * @return The links declared by the value.
     */
    public List<Link> links(String term) {
        return links.getOrDefault(term, List.of());
    }
}
