package edu.kit.datamanager.fdograph.core.query;

import java.util.HashMap;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.FdoGraphProperties;
import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import org.springframework.stereotype.Component;

/**
 * How much each info type is used. Counting means walking over every attribute of every FDO, so the numbers are
 * kept for {@link FdoGraphProperties#statisticsTtl()} and shared by everything that lists info types.
 */
@Component
class TypeUsage {

    /**
     * @param fdos number of FDOs with an attribute of the type
     * @param values number of different values the type takes
     */
    record Usage(long fdos, long values) {
        static final Usage NONE = new Usage(0, 0);
    }

    private final Cached<Map<String, Usage>> usage;

    TypeUsage(Neo4jGraph graph, FdoGraphProperties properties) {
        this.usage = new Cached<>(properties.statisticsTtl(), () -> count(graph));
    }

    /** The usage by info type PID; types no attribute has are not in it. */
    Map<String, Usage> all() {
        return usage.get();
    }

    Usage of(String pid) {
        return all().getOrDefault(pid, Usage.NONE);
    }

    private static Map<String, Usage> count(Neo4jGraph graph) {
        // an attribute is one combination of type and value, so the attributes of a type are its different values
        var values = new HashMap<String, Long>();
        for (var row : graph.query("""
                MATCH (type:InfoType) <-[:HAS_TYPE]- (attr:Attribute)
                RETURN type.pid AS pid, count(attr) AS n
                """)) {
            values.put((String) row.get("pid"), ((Number) row.get("n")).longValue());
        }
        var result = new HashMap<String, Usage>();
        for (var row : graph.query("""
                MATCH (type:InfoType) <-[:HAS_TYPE]- (:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                RETURN type.pid AS pid, count(DISTINCT fdo) AS n
                """)) {
            String pid = (String) row.get("pid");
            result.put(pid, new Usage(((Number) row.get("n")).longValue(), values.getOrDefault(pid, 0L)));
        }
        // a type no FDO carries, but an attribute still has
        values.forEach((pid, n) -> result.putIfAbsent(pid, new Usage(0, n)));
        return Map.copyOf(result);
    }
}
