package edu.kit.datamanager.fdograph.ingest.store;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Function;

import edu.kit.datamanager.fdograph.ingest.IngestProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Generic Gatherer taking care of gathering information and decide, whether to take them from a cache, i.e., a
 * JSON store, or fetch them. The Gatherer is the same implementation for all supported kinds of information, i.e.,
 * InfoTypes, OntologyTerms, ORCiDs, and PID Records. Different stores and fetch mechanisms are addressed by an
 * individual Gatherer name, which is defined by the class using the Gatherer implementation.
 */
@Component
public class Gatherer {

    private static final Logger log = LoggerFactory.getLogger(Gatherer.class);

    private final IngestProperties properties;
    private final JsonMapper json;

    public Gatherer(IngestProperties properties, JsonMapper json) {
        this.properties = properties;
        this.json = json;
    }

    /** Gather external information for the provided list of terms, i.e., specific unique identifiers/URLs, using
     * the provided fetch function running the provided number of parallel threads. Once gathered, a term is stored
     * in a cache. Afterward, cached terms are not fetched again but obtained from the cache, until they are
     * older than the TTL.
     *
     * @param name    Names the store the entries are cached in.
     * @param terms   The terms to gather.
     * @param fetch   Fetches one term.
     * @param threads The number of terms fetched in parallel.
     * @param ttl     How long a cached entry is used; the default of {@link JsonStore#DEFAULT_TTL} if it is
     *                missing or not positive.
     *
     * @return The entry of each term, cached or fetched.
     */
    public Map<String, Object> gather(
            String name, Collection<String> terms, Function<String, ?> fetch, int threads, Duration ttl) {
        var wanted = new LinkedHashSet<>(terms);
        //open the JSON store
        try (var store = new JsonStore(properties.storesDir().resolve(name + ".sqlite"), ttl)) {
            //try to load all terms from the cache
            var cached = store.load(wanted);
            var missing = new ArrayList<>(wanted);
            //remove successfully loaded terms from missing list
            missing.removeAll(cached.keySet());
            //Something missing? If yes, gather missing terms.
            if (!missing.isEmpty()) {
                log.info("Fetching {} missing or expired of {} in {} (TTL {})", missing.size(), wanted.size(), name,
                        JsonStore.lifetime(ttl));
                fetchMissing(store, missing, fetch, threads);
                //reload cached values with newly gathered terms
                cached = store.load(wanted);
            }
            //build response map with all terms, cached and newly fetched
            var entries = new LinkedHashMap<String, Object>();
            for (String term : wanted) {
                entries.put(term, json.readValue(cached.get(term), Object.class));
            }
            return entries;
        }
    }

    /**Fetch missing terms in a multithreaded way and write results directly to the cache.
     *
     * @param store The JSON store where to write fetch results.
     * @param missing The list of missing elements.
     * @param fetch The fetch function to read a single element.
     * @param threads The max. number of parallel threads used.
     */
    private void fetchMissing(JsonStore store, Collection<String> missing, Function<String, ?> fetch, int threads) {
        var limit = new Semaphore(threads);
        var done = new java.util.concurrent.atomic.AtomicInteger();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (String term : missing) {
                futures.add(executor.submit(() -> {
                    limit.acquire();
                    try {
                        store.put(term, json.writeValueAsString(fetch.apply(term)));
                        int count = done.incrementAndGet();
                        if (count % 500 == 0) {
                            log.info("Fetched {} of {}", count, missing.size());
                        }
                    } finally {
                        limit.release();
                    }
                    return null;
                }));
            }
            for (var future : futures) {
                future.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while fetching", e);
        } catch (ExecutionException e) {
            // what is fetched so far stays in the store, so a rerun resumes from there
            throw new IllegalStateException("Fetching failed: " + e.getCause().getMessage(), e.getCause());
        }
    }
}