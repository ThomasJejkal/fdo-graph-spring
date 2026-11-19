package edu.kit.datamanager.fdograph.ingest.store;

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
 * What the stores hold on the inputs: a store is a SQLite file, and a fetch handed in by the
 * caller. Served off disk, fetching only what is missing, on virtual threads of which at most
 * {@code threads} are at work at once.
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
     * in a cache. Afterward, cached terms are not fetched again but obtained from the cache.*/
    public Map<String, Object> gather(
            String name, Collection<String> terms, Function<String, ?> fetch, int threads) {
        var wanted = new LinkedHashSet<>(terms);
        try (var store = new JsonStore(properties.storesDir().resolve(name + ".sqlite"))) {
            //obtain list of missing terms
            var cached = store.load(wanted);
            var missing = new ArrayList<>(wanted);
            missing.removeAll(cached.keySet());
            //All loaded? If not, gather missing terms.
            if (!missing.isEmpty()) {
                log.info("Fetching {} missing of {} in {}", missing.size(), wanted.size(), name);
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