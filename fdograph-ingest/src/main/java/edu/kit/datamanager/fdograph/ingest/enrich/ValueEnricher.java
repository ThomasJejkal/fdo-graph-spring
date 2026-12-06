package edu.kit.datamanager.fdograph.ingest.enrich;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.store.JsonStore;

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
     * How long a fetched entry is used before it is fetched again, by how often the source changes what it tells
     * about a value. An entry lives in the enricher's store from when it was fetched, and the TTL is applied
     * when the store is read, so changing it here affects the entries already stored.
     *
     * @return A positive duration; the default is 24 hours, which is also what a missing or non-positive one means.
     */
    default Duration ttl() {
        return JsonStore.DEFAULT_TTL;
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

    /**Check if the provided term can be handled by this enricher. By default, this is dome based on the namespace
     * returned via {@link #namespace()}.
     *
     * @param term The term to be handled by this enricher, e.g., a URL or another unique identifier.
     *
     * @return TRUE if the term can be handled, FALSE otherwise.
     */
    default boolean matches(String term) {
        return !namespace().isEmpty() && term.startsWith(namespace());
    }

    /**Fetch the term, e.g., a URL or some other unique identifier, assigned to the particular enricher using the
     * enricher-specific implementation, e.g., an API call. The result is returned as a map containing certain keys
     * and values, depending on the enricher implementation.
     *
     * @param term The term to fetch, e.g., a URL or another unique identifier.
     *
     * @return All relevant information obtained via fetch.
     */
    Map<String, Object> fetch(String term);

    /**Obtain enrichment information for the provided term as Props objects. As information source, the map obtained
     * via {@link #matches(String)} is provided, whereof this method will extract all information to fill Props.
     *
     * @param term The term that was fetched before, e.g., a URL or another unique identifier.
     * @param entry The map fetched before.
     *
     * @return A Props object containing properties attached to the enriched node.
     */
    Props enrich(String term, Map<String, Object> entry);

    /**Declare the values the fetched entry points at, e.g., the organization a person is affiliated with. The pipeline
     * gathers and enriches each target by whichever enricher claims it, and the graph gets a relationship between
     * the two {@code :Value} nodes. Targets nobody claims are ignored. Like {@link #enrich}, this works on the
     * entry only and must not access the network.
     *
     * @param term The term that was fetched before, e.g., a URL or another unique identifier.
     * @param entry The map fetched before, which may be empty if the term could not be resolved.
     *
     * @return The links to other values, none by default.
     */
    default List<Link> references(String term, Map<String, Object> entry) {
        return List.of();
    }
}