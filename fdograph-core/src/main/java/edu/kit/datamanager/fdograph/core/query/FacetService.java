package edu.kit.datamanager.fdograph.core.query;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.Facet;
import edu.kit.datamanager.fdograph.core.model.Results.FacetValue;
import edu.kit.datamanager.fdograph.core.model.Results.Facets;
import org.springframework.stereotype.Service;

/**
 * The values the FDOs of a result have, to narrow it down by. Counting the values of a result of any size would
 * take as long as reading all of it, so the counts are made of the first {@link #SAMPLE} FDOs, and only for info
 * types that take few different values, as a list of thousands of values is no help in narrowing down.
 */
@Service
public class FacetService {

    /** The number of FDOs of a result the values are counted for. */
    public static final int SAMPLE = 1_000;

    /** Info types with more different values than this are not offered. */
    public static final long MAX_DISTINCT_VALUES = 50;

    /** The number of values listed per info type. */
    public static final int VALUES_PER_FACET = 8;

    private final Neo4jGraph graph;
    private final FilterService filters;
    private final TypeUsage usage;

    public FacetService(Neo4jGraph graph, FilterService filters, TypeUsage usage) {
        this.graph = graph;
        this.filters = filters;
        this.usage = usage;
    }

    /**
     * @param text A Lucene query, or null for the FDOs of the filters alone.
     * @param conditions The filters of the result.
     *
     * @return The facets, those of the most FDOs first.
     */
    public Facets facets(String text, List<Filter> conditions) {
        var pids = text != null
                ? filters.searchFdos(text, conditions, 0, SAMPLE + 1L)
                : filters.filterFdos(conditions, 0, SAMPLE + 1L);
        boolean complete = pids.size() <= SAMPLE;
        var sample = complete ? pids : pids.subList(0, SAMPLE);
        var types = usage.all().entrySet().stream()
                .filter(entry -> entry.getValue().values() <= MAX_DISTINCT_VALUES)
                .map(Map.Entry::getKey).toList();
        if (sample.isEmpty() || types.isEmpty()) {
            return new Facets(sample.size(), complete, List.of());
        }
        var rows = graph.query("""
                UNWIND $pids AS pid
                MATCH (fdo:Value:FDO { raw_value: pid }) -[:HAS_ATTR]-> (attr:Attribute) -[:HAS_TYPE]-> (type:InfoType)
                WHERE type.pid IN $types
                MATCH (attr) -[:HAS_VALUE]-> (value:Value)
                WHERE NOT value:FDO
                RETURN type.pid AS info_type, type.name AS info_type_name, value.raw_value AS value,
                       value.name AS name, count(DISTINCT fdo) AS n
                """, Map.of("pids", sample, "types", types));
        return new Facets(sample.size(), complete, build(rows, sample.size()));
    }

    /** Groups the rows by info type, and leaves out types that do not tell the FDOs apart. */
    static List<Facet> build(List<Map<String, Object>> rows, long sample) {
        var byType = new HashMap<String, List<Map<String, Object>>>();
        for (var row : rows) {
            byType.computeIfAbsent((String) row.get("info_type"), pid -> new ArrayList<>()).add(row);
        }
        var result = new ArrayList<Facet>();
        for (var entry : byType.entrySet()) {
            var values = entry.getValue().stream()
                    .map(row -> new FacetValue((String) row.get("value"), (String) row.get("name"),
                            ((Number) row.get("n")).longValue()))
                    .sorted(Comparator.comparingLong(FacetValue::count).reversed().thenComparing(FacetValue::value))
                    .toList();
            // one value that all FDOs of the sample have cannot narrow anything down
            if (values.size() == 1 && values.getFirst().count() >= sample) {
                continue;
            }
            // the sum counts an FDO once per value, so it is exact only if each FDO has one value of the type
            long withType = Math.min(sample, values.stream().mapToLong(FacetValue::count).sum());
            var first = entry.getValue().getFirst();
            result.add(new Facet(entry.getKey(), (String) first.get("info_type_name"), withType,
                    Math.max(0, values.size() - VALUES_PER_FACET),
                    values.subList(0, Math.min(values.size(), VALUES_PER_FACET))));
        }
        result.sort(Comparator.comparingLong(Facet::fdoCount).reversed().thenComparing(Facet::infoType));
        return result;
    }
}
