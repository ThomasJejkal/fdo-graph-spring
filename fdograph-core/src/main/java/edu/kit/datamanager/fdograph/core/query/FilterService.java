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
     * @param skip The start index.
     * @param limit The max number of results.
     *
     * @return A list of FDOs.
     */
    public List<String> allFdos(long skip, long limit) {
        return collectResults(graph.query("""
                MATCH (fdo:FDO)
                
                RETURN fdo.pid AS pid
                SKIP $skip
                LIMIT $limit
                """, Map.of("limit", limit, "skip", skip)));
    }

    /** Filter FDOs by the provided list of filters and return a max. of limit results. Filters are provided as list. Each Filter may contain
     *  an info_type, i.e., the type to match, which is optional, and a value to match, which is mandatory. An object is returned if it
     *  satisfies all provided filters. If no info_type is provided, all attributes are checked for having the provided value. Matching the
     *  values is done case-insensitive and using CONTAINS, such that also partly matching values will succeed.
     *
     * @param filters A list of filters.
     * @param skip The start index.
     * @param limit The max. number of returned pids.
     *
     * @return A list of FDO PIDs matching all filters.
     */
    public List<String> filterFdos(List<Filter> filters, long skip, long limit) {
        if (filters.isEmpty()) {
            return allFdos(skip, limit);
        }
        var parameters = new ArrayList<Map<String, Object>>();
        for (Filter filter : filters) {
            var entry = new java.util.HashMap<String, Object>();
            entry.put("info_type", filter.infoType());
            entry.put("values", filter.values());
            parameters.add(entry);
        }
        //@TODO Check performance with more nodes when using CONTAINS
        return collectResults(graph.query("""
                UNWIND $filters AS filter
                            // Gather all attributes satisfying a particular filter
                            CALL (filter) {
                                UNWIND filter.values AS value_term
                                MATCH (value:Value)<-[:HAS_VALUE]-(attr:Attribute)-[:HAS_TYPE]->(type)
                                WHERE toLower(value.raw_value) CONTAINS toLower(value_term)
                
                                // Support specific InfoTypes and wildcard InfoTypes
                                MATCH (type)<-[:SUBSUMES*0..1]-(:InfoType {
                                    pid: coalesce(filter.info_type, type.pid)
                                })
                
                                // Deduplicate attributes before calculating breadth
                                WITH collect(DISTINCT attr) AS attrs
                
                                // Calculate breadth based on distinct attributes
                                CALL (attrs) {
                                    UNWIND attrs AS a
                                    RETURN sum(count {
                                        (a)<-[:HAS_ATTR]-()
                                    }) AS breadth
                                }
                
                                RETURN attrs, breadth
                            }
                
                            // Process the most selective filter first
                            ORDER BY breadth
                
                            WITH collect(attrs) AS by_breadth
                
                            // Generate candidates from the narrowest filter
                            UNWIND by_breadth[0] AS seed
                
                            MATCH (seed)<-[:HAS_ATTR]-(candidate:FDO)
                
                            // Check that every remaining filter matches the candidate
                            WHERE all(attr_options IN by_breadth[1..]
                                WHERE any(attr IN attr_options
                                    WHERE (candidate)-[:HAS_ATTR]->(attr)
                                )
                            )
                
                            // Return distinct FDO identifiers
                            RETURN DISTINCT candidate.pid AS pid
                            SKIP $skip
                            LIMIT $limit
                """, Map.of("filters", parameters, "limit", limit, "skip", skip)));
    }

    /**
     * Check explicitly, which FDOs are having an attribute of type infoType with the provided value.
     *
     * @param infoType The attribute type or empty for wildcard check.
     * @param value The value the attribute of type infoType must have for the FDO to match.
     * @param skip The start index.
     * @param limit The max. number of returned pids.
     *
     * @return A list of FDO PIDs.
     */
    public List<String> backlinks(String infoType, String value, long skip, long limit) {
        return filterFdos(List.of(new Filter(infoType, List.of(value))), skip, limit);
    }

    /**
     * Collect results in a list.
     *
     * @param rows Result rows, only containing a pid column.
     *
     * @return The list of PIDs extracted from the rows.
     */
    private static List<String> collectResults(List<Map<String, Object>> rows) {
        return rows.stream().map(row -> (String) row.get("pid")).toList();
    }
}
