package edu.kit.datamanager.fdograph.core.query;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Results.Count;
import edu.kit.datamanager.fdograph.core.model.Results.FdoAttribute;
import edu.kit.datamanager.fdograph.core.model.Results.FdoSummary;
import edu.kit.datamanager.fdograph.core.model.Results.FdoValue;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import org.springframework.stereotype.Service;

/** Looks at FDOs as a whole: all their attributes at once, and the FDOs an info type is used by. */
@Service
public class FdoService {

    /** The names of info types that tell what an FDO is called, the first one found wins. */
    private static final List<String> TITLE_SUFFIXES = List.of("name", "title", "label");

    /** Referrers are counted up to this many, as it is only of interest if there are any, and roughly how many. */
    static final long REFERRER_CAP = 100;

    private final Neo4jGraph graph;

    public FdoService(Neo4jGraph graph) {
        this.graph = graph;
    }

    /**
     * The FDOs with all their attributes. The order of the given PIDs is kept; PIDs the graph does not know are left
     * out, and so are repeated ones.
     *
     * @param pids The PIDs of the FDOs.
     *
     * @return One summary per known FDO.
     */
    public List<FdoSummary> summaries(List<String> pids) {
        var distinct = List.copyOf(new java.util.LinkedHashSet<>(pids));
        var rows = graph.query("""
                UNWIND $pids AS pid
                MATCH (fdo:Value:FDO { raw_value: pid })
                OPTIONAL MATCH (fdo) -[:HAS_ATTR]-> (attr:Attribute) -[:HAS_TYPE]-> (type:InfoType),
                               (attr) -[:HAS_VALUE]-> (value:Value)
                RETURN pid, type.pid AS info_type, type.name AS info_type_name,
                       value.raw_value AS value, value.name AS value_name, value:FDO AS fdo
                ORDER BY pid, info_type, value
                """, Map.of("pids", distinct));
        var attributes = new LinkedHashMap<String, List<FdoAttribute>>();
        for (var row : rows) {
            var list = attributes.computeIfAbsent((String) row.get("pid"), pid -> new ArrayList<>());
            if (row.get("info_type") != null) {
                list.add(new FdoAttribute((String) row.get("info_type"), (String) row.get("info_type_name"),
                        (String) row.get("value"), (String) row.get("value_name"), (Boolean) row.get("fdo")));
            }
        }
        var referrers = referrers(distinct);
        return distinct.stream().filter(attributes::containsKey)
                .map(pid -> new FdoSummary(pid, title(pid, attributes.get(pid)), attributes.get(pid),
                        referrers.getOrDefault(pid, 0L)))
                .toList();
    }

    /** The number of FDOs pointing at each of the FDOs, up to {@link #REFERRER_CAP}. */
    private Map<String, Long> referrers(List<String> pids) {
        var counts = new java.util.HashMap<String, Long>();
        for (var row : graph.query("""
                UNWIND $pids AS pid
                MATCH (fdo:Value:FDO { raw_value: pid })
                CALL (fdo) {
                    MATCH (fdo) <-[:HAS_VALUE]- (:Attribute) <-[:HAS_ATTR]- (referrer:FDO)
                    WITH DISTINCT referrer
                    LIMIT $cap
                    RETURN count(referrer) AS n
                }
                RETURN pid, n
                """, Map.of("pids", pids, "cap", REFERRER_CAP))) {
            counts.put((String) row.get("pid"), ((Number) row.get("n")).longValue());
        }
        return counts;
    }

    /** The first name-like attribute's value, else the PID. */
    static String title(String pid, List<FdoAttribute> attributes) {
        for (String suffix : TITLE_SUFFIXES) {
            for (FdoAttribute attribute : attributes) {
                String type = attribute.infoTypeName() == null ? "" : attribute.infoTypeName().toLowerCase(Locale.ROOT);
                if (type.endsWith(suffix) && attribute.value() != null && !attribute.fdo()) {
                    return attribute.valueName() != null ? attribute.valueName() : attribute.value();
                }
            }
        }
        return pid;
    }

    /**
     * The FDOs that have an attribute of an info type, with its value. An FDO with several such attributes is listed
     * once per attribute. As in a filter, the types the given one subsumes count as well, and the row tells which one
     * it is.
     *
     * @param infoType The PID of the info type.
     * @param text Only values containing this in value or name, ignoring case; null for all.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return The requested page, with the number of rows over all pages.
     */
    public Page<FdoValue> byInfoType(String infoType, String text, long skip, long limit) {
        var parameters = new java.util.HashMap<String, Object>();
        parameters.put("pid", infoType);
        parameters.put("text", text == null || text.isBlank() ? null : text.strip());
        parameters.put("skip", skip);
        parameters.put("limit", limit);
        String match = """
                MATCH (:InfoType { pid: $pid }) -[:SUBSUMES*0..1]-> (type:InfoType) <-[:HAS_TYPE]- (attr:Attribute)
                      -[:HAS_VALUE]-> (value:Value)
                WHERE $text IS NULL
                   OR toLower(value.raw_value) CONTAINS toLower($text)
                   OR toLower(coalesce(value.name, '')) CONTAINS toLower($text)
                MATCH (attr) <-[:HAS_ATTR]- (fdo:FDO)
                """;
        var rows = graph.query(match + """
                RETURN fdo.pid AS pid, type.pid AS info_type, value.raw_value AS value, value.name AS name
                ORDER BY pid, info_type, value
                SKIP $skip
                LIMIT $limit
                """, parameters);
        parameters.put("cap", FilterService.COUNT_CAP + 1);
        long n = ((Number) graph.query(match + """
                WITH fdo, type, value
                LIMIT $cap
                RETURN count(*) AS n
                """, parameters).getFirst().get("n")).longValue();
        var count = n > FilterService.COUNT_CAP ? new Count(FilterService.COUNT_CAP, false) : new Count(n, true);
        return Page.of(count, rows.stream().map(row -> new FdoValue(
                (String) row.get("pid"), (String) row.get("info_type"), (String) row.get("value"),
                (String) row.get("name"))).toList());
    }
}
