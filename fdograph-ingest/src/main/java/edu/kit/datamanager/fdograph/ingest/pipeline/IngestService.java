package edu.kit.datamanager.fdograph.ingest.pipeline;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import edu.kit.datamanager.fdograph.core.graph.GraphSchema;
import edu.kit.datamanager.fdograph.core.graph.GraphWriter;
import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.ingest.IngestProperties;
import edu.kit.datamanager.fdograph.ingest.enrich.ValueEnricher;
import edu.kit.datamanager.fdograph.ingest.http.HandleApi;
import edu.kit.datamanager.fdograph.ingest.pipeline.Stores.ValueEntry;
import edu.kit.datamanager.fdograph.ingest.sssom.SssomReader;
import edu.kit.datamanager.fdograph.ingest.store.Gatherer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The four steps: read the inputs, gather what the stores hold on them, enrich, write. What is gathered stays in the
 * stores for the TTL of its source, and a rerun fetches only what is missing or expired.
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    static final String RECORDS = "Records";
    static final String INFO_TYPES = "InfoTypes";
    /** The handle API takes the parallelism. */
    static final int RECORD_THREADS = 100;
    /** The records are the data itself and what a rerun is for, so they are as fresh as the default. */
    static final Duration RECORDS_TTL = Duration.ofHours(24);
    /** A registered info type is edited now and then by its owners, rarely though. */
    static final Duration INFO_TYPES_TTL = Duration.ofDays(7);

    public static final Set<String> TARGETS = Set.of("clear", "fdos", "mappings");
    public static final List<String> DEFAULT_TARGETS = List.of("fdos", "mappings");

    private final IngestProperties properties;
    private final Gatherer gatherer;
    private final HandleApi handleApi;
    private final List<ValueEnricher> enrichers;
    private final GraphSchema schema;
    private final GraphWriter writer;

    public IngestService(
            IngestProperties properties,
            Gatherer gatherer,
            HandleApi handleApi,
            List<ValueEnricher> enrichers,
            GraphSchema schema,
            GraphWriter writer) {
        this.properties = properties;
        this.gatherer = gatherer;
        this.handleApi = handleApi;
        // kept sorted: the first enricher to match a value is the one that gets it
        this.enrichers = enrichers.stream().sorted(Comparator.comparing(ValueEnricher::name)).toList();
        this.schema = schema;
        this.writer = writer;
    }

    /**
     * Entry point for ingest process. It will clear the database (optional), create indices, and ingest FDOs and/or
     * mappings. Finally, the method will wait for all changes to be applied such that the graph is ready for queries
     * afterward.
     *
     * @param targets The list of target action, i.e., CL switches of operations to be performed.
     * @param scale The scaling factor for corpus upscaling (testing only, default: 1)
     */
    public void run(List<String> targets, int scale) {
        //clear entire database (only supported for desktop or enterprise version)
        if (targets.contains("clear")) {
            schema.clearDatabase();
        }

        //prepare constraints and fulltext indices before starting
        schema.createIndices();
        //check for fdos CL switch
        if (targets.contains("fdos")) {
            var scaled = prepareFdos(scale);
            writer.ingestFdos(scaled.pids(), scaled.records(), scaled.enrichment());
        }
        //check for mappings CL switch
        if (targets.contains("mappings")) {
            var scaled = prepareMappings(scale);
            writer.writeMappings(scaled.mappings(), scaled.enrichment());
        }
        //wait for operations to be finished
        schema.awaitIndexes();
    }

    //FDO PREPARATION

    /**
     * Perform the entire preparation workflow for FDOs, i.e., reading PIDs, PID records, and enrichment.
     *
     * @param scale The scaling factor for upscaling the FDO corpus (testing only, default: 1)
     *
     * @return The read FDOs.
     */
    private Scaler.ScaledFdos prepareFdos(int scale) {
        var pids = readFdoPids();
        var gathered = gatherFdoData(pids);
        var stores = new Stores(canonicalLinks(pids, gathered.records()), gathered.infoTypes(), gathered.values());
        log.info("Read {} FDOs", pids.size());
        return Scaler.scaleFdos(pids, stores.records(), Enriching.enrichFdos(pids, stores), scale);
    }

    /**
     * Handles are case-insensitive, so a record may point at {@code 21.T1/abc} while the PID list names the FDO
     * {@code 21.T1/ABC}. The graph tells values apart by their exact text, so such a link would end at a second node
     * that is no FDO. Values that equal the PID of an FDO but for the case are therefore replaced by the PID as listed.
     * A value that is a listed PID as it is stays, and of two listed PIDs differing only in case the first one wins.
     *
     * @param pids    The listed FDO PIDs.
     * @param records The records by PID.
     *
     * @return The records, with the links to FDOs spelled as the PID list does.
     */
    static Map<String, List<Attr>> canonicalLinks(List<String> pids, Map<String, List<Attr>> records) {
        var listed = new LinkedHashSet<>(pids);
        var byCase = new LinkedHashMap<String, String>();
        for (String pid : pids) {
            byCase.putIfAbsent(pid.toUpperCase(java.util.Locale.ROOT), pid);
        }
        int changed = 0;
        var result = new LinkedHashMap<String, List<Attr>>();
        for (var entry : records.entrySet()) {
            var attrs = new ArrayList<Attr>();
            for (Attr attr : entry.getValue()) {
                var canonical = listed.contains(attr.value()) ? null : byCase.get(attr.value().toUpperCase(java.util.Locale.ROOT));
                if (canonical == null) {
                    attrs.add(attr);
                } else {
                    attrs.add(new Attr(attr.infoType(), canonical));
                    changed++;
                }
            }
            result.put(entry.getKey(), attrs);
        }
        if (changed > 0) {
            log.info("Spelled {} links to FDOs as the PID list does", changed);
        }
        return result;
    }

    /**
     * Read all FDO pids from all files in the pid folder. The function expects files with one pid per line.
     *
     * @return A list of PIDs as string.
     */
    private List<String> readFdoPids() {
        var pids = new LinkedHashSet<String>();
        Path dir = properties.fdoPidsDir();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(path -> path.toFile().isFile()).sorted().toList()) {
                Files.readAllLines(file).stream().map(String::strip).filter(line -> !line.isEmpty()).forEach(pids::add);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read FDO PIDs in " + dir, e);
        }
        return new ArrayList<>(pids);
    }

    /**
     * Gather phase for FDOs, i.e., use the gatherer resolve the provided PIDs and obtain the PID record. If the
     * record was already fetched, it is loaded from cache. Finally, records, types, and values are returned
     * separately in a Stores object for later reuse.
     *
     * @param fdoPids The list of PIDs read from file.
     *
     * @return The Stores object holding records, types, and values.
     */
    private Stores gatherFdoData(List<String> fdoPids) {
        //obtain map with pid and list of type-value-pairs as 2-element lists
        Map<String, Object> raw = gatherer.gather(RECORDS, fdoPids,
                pid -> handleApi.fetchRecord(pid).stream().map(a -> List.of(a.infoType(), a.value())).toList(),
                RECORD_THREADS, RECORDS_TTL);
        var records = new LinkedHashMap<String, List<Attr>>();
        var types = new LinkedHashSet<String>();
        var values = new LinkedHashSet<String>();
        //process raw results
        raw.forEach((pid, pairs) -> {
            //transform to Attr list
            var attrs = new ArrayList<Attr>();
            for (Object pair : (List<?>) pairs) {
                var cells = (List<?>) pair;
                var type = (String) cells.get(0);
                var value = (String) cells.get(1);
                types.add(type);
                values.add(value);
                attrs.add(new Attr(type, value));
            }
            //Store Attr list as record
            records.put(pid, attrs);
        });
        //return cached records, types, and values. Before, enrich types and values.
        return new Stores(records, gatherInfoTypes(types), gatherValues(values));
    }

    /**
     * Read all types provided as list of PIDs as strings.
     *
     * @param types The list of type pids.
     *
     * @return A map of type pids as keys and the type definition as value.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> gatherInfoTypes(Set<String> types) {
        var entries = new LinkedHashMap<String, Map<String, Object>>();
        gatherer.gather(INFO_TYPES, types, handleApi::fetchInfoType, 4, INFO_TYPES_TTL)
                .forEach((term, entry) -> entries.put(term, (Map<String, Object>) entry));
        return entries;
    }

    /** Gather the information for values after raw gathering. The function walks though all enrichers, let them check
     * to which values they are applicable and call them for these values. The result is written in a map where the
     * hash is the initial value and the value a ValueEntry holding the enricher and the enriched entry map.
     *
     * <p>The enrichers may declare links to further values, e.g., an ORCiD to the ROR ID of its organization. These
     * are gathered in the next round, again by the enricher claiming them, and so on, for at most
     * {@link IngestProperties#maxLinkDepth()} rounds after the first. Each value is gathered once, so links that
     * lead back to a value already seen end the chain there.
     *
     * @param values A set of values to enrich.
     *
     * @return The enrichment result as map.
     */
    Map<String, ValueEntry> gatherValues(Set<String> values) {
        var gathered = new LinkedHashMap<String, ValueEntry>();
        //everything that was a candidate in any round, whether an enricher claimed it or not
        var seen = new LinkedHashSet<>(values);
        Set<String> round = seen;
        for (int depth = 0; !round.isEmpty(); depth++) {
            var found = gatherRound(round, gathered);
            var next = new LinkedHashSet<String>();
            found.forEach((value, entry) -> {
                for (Link link : entry.enricher().references(value, entry.entry())) {
                    if (seen.add(link.target())) {
                        next.add(link.target());
                    }
                }
            });
            if (depth == properties.maxLinkDepth()) {
                if (!next.isEmpty()) {
                    log.info("Link depth limit of {} reached, not following {} further values",
                            properties.maxLinkDepth(), next.size());
                }
                break;
            }
            round = next;
        }
        return gathered;
    }

    /**
     * One round of gathering: let each enricher claim and gather the values that no enricher has gathered yet.
     *
     * @param values   The values of this round.
     * @param gathered All values gathered so far, to which this round's results are added.
     *
     * @return The entries gathered in this round.
     */
    @SuppressWarnings("unchecked")
    private Map<String, ValueEntry> gatherRound(Set<String> values, Map<String, ValueEntry> gathered) {
        var found = new LinkedHashMap<String, ValueEntry>();
        for (ValueEnricher enricher : enrichers) {
            //Walk though all values and check if a) the value was not handled yet (not in gathered) and b) that the
            //current enricher supports the value (match namespace, i.e., starts with URL prefix)
            var claimed = values.stream()
                    .filter(value -> !gathered.containsKey(value) && enricher.matches(value))
                    .toList();
            if (claimed.isEmpty()) {
                continue;
            }
            //Gather all values claimed by the current enricher and store the result, together with the information
            //which enricher claimed, to the store. Later on, the same enricher will be used to apply the enrichment
            //using the fetched information.
            gatherer.gather(enricher.name(), claimed, enricher::fetch, enricher.threads(), enricher.ttl())
                    .forEach((value, entry) -> {
                        var valueEntry = new ValueEntry(enricher, (Map<String, Object>) entry);
                        gathered.put(value, valueEntry);
                        found.put(value, valueEntry);
                    });
        }
        return found;
    }


    //MAPPING PREPARATION

    /**
     * Prepare SSSOM mappings for being written to the graph. The function reads all mappings from file(s), obtains
     * involved subjects and objects as well as the mapping authors and scales the mapping optionally.
     *
     * @param scale The scaling factor.
     *
     * @return The scaled mappings.
     */
    public Scaler.ScaledMappings prepareMappings(int scale) {
        var mappings = readMappings();
        var stores = gatherMappingData(mappings);
        log.info("Read {} mappings", mappings.size());
        return Scaler.scaleMappings(mappings, Enriching.enrichMappings(mappings, stores), scale);
    }

    /**
     *  Read all SSSOM mappings from the mapping folder. It will look for .tsv files and read them using the
     *  SssomReader implementation.
     *
     * @return A list of found mappings.
     */
    private List<Mapping> readMappings() {
        return SssomReader.readDirectory(properties.mappingsDir());
    }

    /**
     * Obtain mapping types, i.e., subjects and objects, as well as mapping authors.
     *
     * @param mappings The list of read mappings.
     *
     * @return A Stores object holding types and authors.
     */
    private Stores gatherMappingData(List<Mapping> mappings) {
        var types = new LinkedHashSet<String>();
        var authors = new LinkedHashSet<String>();
        for (Mapping mapping : mappings) {
            for (var curie : List.of(mapping.subject(), mapping.object())) {
                if (curie.isHandle()) {
                    types.add(curie.name());
                }
            }
            authors.add(mapping.author());
        }
        // a mapping has no records of its own; its authors are the values to enrich
        return new Stores(Map.of(), gatherInfoTypes(types), gatherValues(authors));
    }

}