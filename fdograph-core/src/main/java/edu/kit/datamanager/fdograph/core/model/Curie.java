package edu.kit.datamanager.fdograph.core.model;

import java.util.Locale;
import java.util.Map;

/**
 * A compact IRI split into its lowercased prefix, its local name, and the prefix namespace, e.g., a compact iri like
 * hdl: https://hdl.handle.net/ in the SSSOM header is separated into prefix (hdl) and namespace
 * (https://hdl.handle.net/).
 */
public record Curie(String curie, String prefix, String name, String namespace) {

    /**
     * Splits on the first colon and looks the prefix up in the curie map of the mapping set.
     */
    public static Curie parse(String curie, Map<String, String> prefixMap) {
        int colon = curie.indexOf(':');
        if (colon < 0) {
            throw new IllegalArgumentException("Not a curie: " + curie);
        }
        String prefix = curie.substring(0, colon).toLowerCase(Locale.ROOT);
        String namespace = prefixMap.get(prefix);
        if (namespace == null) {
            throw new IllegalArgumentException("Prefix '%s' of %s is not in the curie map".formatted(prefix, curie));
        }
        return new Curie(curie, prefix, curie.substring(colon + 1), namespace);
    }

    public boolean isHandle() {
        return "hdl".equals(prefix);
    }
}
