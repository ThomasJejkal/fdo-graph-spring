package edu.kit.datamanager.fdograph.core.model;

import java.util.Map;

/** A single enrichment result provided by an enricher implementation to add to a particular node. */
public record Enrichment(Map<String, Props> infoTypes, Map<String, Props> values) {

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
}
