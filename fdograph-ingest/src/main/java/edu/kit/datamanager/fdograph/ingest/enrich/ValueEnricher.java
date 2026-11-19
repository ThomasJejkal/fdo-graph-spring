package edu.kit.datamanager.fdograph.ingest.enrich;

import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Props;

/**
 * Enriches the {@code :Value} nodes. A plugin decides on the value alone: {@link #matches} says
 * which values are its, {@link #fetch} gets one from its API, {@link #enrich} turns what came
 * back into node props. Implement it as a {@code @Component} and the pipeline picks it up.
 */
public interface ValueEnricher {

    /** Names the store of fetched entries, and the fixture file in tests. */
    default String name() {
        return getClass().getSimpleName();
    }

    default int threads() {
        return 4;
    }

    /**
     * The prefix of the namespace the values live in, where they live in one: a plugin declaring
     * it claims every value under it, and the RDF export binds the prefix to it.
     */
    default String prefix() {
        return "";
    }

    default String namespace() {
        return "";
    }

    default boolean matches(String value) {
        return !namespace().isEmpty() && value.startsWith(namespace());
    }

    Map<String, Object> fetch(String term);

    Props enrich(String value, Map<String, Object> entry);
}