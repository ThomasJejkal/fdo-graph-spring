package edu.kit.datamanager.fdograph.core.query;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Filter;
import org.springframework.stereotype.Service;

@Service
public class FilterService {

    private final Neo4jGraph graph;

    public FilterService(Neo4jGraph graph) {
        this.graph = graph;
    }

    /** Get all FDOs only restricted by the limit (max returned number of FDOs).
     *
     * @param limit The limit.
     *
     * @return A list of FDOs.
     */
    public List<String> allFdos(long limit) {
        return terms(graph.query("""
                MATCH (fdo:FDO)
                RETURN fdo.term AS term
                  LIMIT $limit
                """, Map.of("limit", limit)));
    }

    /** FDOs satisfying every filter; no filters at all means every FDO. */
    public List<String> filterFdos(List<Filter> filters, long limit) {
        if (filters.isEmpty()) {
            return allFdos(limit);
        }
        var parameters = new ArrayList<Map<String, Object>>();
        for (Filter filter : filters) {
            var entry = new java.util.HashMap<String, Object>();
            entry.put("info_type", filter.infoType());
            entry.put("values", filter.values());
            parameters.add(entry);
        }
        return terms(graph.query("""
                UNWIND $filters AS filter
                // gather all attributes that would satisfy a particular filter
                CALL (filter) {
                    UNWIND filter.values AS value_term
                    MATCH (:Value { term: value_term }) <-[:VALUE]- (attr:Attribute) -[:TYPE]-> (type)
                    // fallback to type.term for wildcard info type for trivial match
                    MATCH (type) <-[:SUBSUMES*0..1]-
                          (:InfoType { term: coalesce(filter.info_type, type.term) })
                    // breadth = how many FDOs the filter would bring in
                    RETURN collect(DISTINCT attr) AS attrs,
                           sum(count { (attr) <-[:HAS_ATTR]- () }) AS breadth
                }
                ORDER BY breadth
                WITH collect(attrs) AS by_breadth
                // generate candidate from narrowest filter
                UNWIND by_breadth[0] AS seed
                MATCH (seed) <-[:HAS_ATTR]- (candidate:FDO)
                // check candidates against remaining filters
                WHERE all(attr_options IN by_breadth[1..]
                    WHERE any(attr IN attr_options
                        WHERE (candidate) -[:HAS_ATTR]-> (attr)
                    )
                )
                RETURN DISTINCT candidate.term AS term
                LIMIT $limit
                """, Map.of("filters", parameters, "limit", limit)));
    }

    /** The FDOs pointing at a term; meant for FDO terms but usable more generically. */
    public List<String> backlinks(String term, String infoType, long limit) {
        return filterFdos(List.of(new Filter(infoType, List.of(term))), limit);
    }

    private static List<String> terms(List<Map<String, Object>> rows) {
        return rows.stream().map(row -> (String) row.get("term")).toList();
    }
}
