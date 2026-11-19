package edu.kit.datamanager.fdograph.core.model;

/** A single, parsed sssom row containing a predicate between two compact URIs (curies) and some provenance information.
 */
public record Mapping(
        Curie subject,
        String predicate,
        Curie object,
        String mappingJustification,
        String author,
        String mappingDate) {
}
