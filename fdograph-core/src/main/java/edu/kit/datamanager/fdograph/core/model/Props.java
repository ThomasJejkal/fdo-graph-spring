package edu.kit.datamanager.fdograph.core.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A term's node props, after schema.org's name, alternateName and description. Blank fields are
 * left out when written to the graph.
 */
public record Props(String name, List<String> altNames, String description) {

    public static final Props EMPTY = new Props(null, List.of(), null);

    public Props {
        altNames = altNames == null ? List.of() : List.copyOf(altNames);
    }

    /**
     * What an enricher contributes to one node, blank fields left out.
     *
     * <p>Alternative names drop blanks, duplicates and the name itself, keeping their order.
     */
    public static Props of(String name, Iterable<String> altNames, String description) {
        var alt = new LinkedHashSet<String>();
        if (altNames != null) {
            for (String candidate : altNames) {
                if (candidate != null && !candidate.isEmpty() && !Objects.equals(candidate, name)) {
                    alt.add(candidate);
                }
            }
        }
        return new Props(blankToNull(name), new ArrayList<>(alt), blankToNull(description));
    }

    public static Props ofName(String name) {
        return of(name, List.of(), null);
    }

    public static Props ofDescription(String description) {
        return of(null, List.of(), description);
    }

    private static String blankToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    public boolean isEmpty() {
        return name == null && altNames.isEmpty() && description == null;
    }

    /** The map the Cypher passes {@code SET node += props} with: only the fields that are set. */
    public Map<String, Object> toMap() {
        var map = new LinkedHashMap<String, Object>();
        if (name != null) {
            map.put("name", name);
        }
        if (!altNames.isEmpty()) {
            map.put("alt_names", altNames);
        }
        if (description != null) {
            map.put("description", description);
        }
        return map;
    }
}
