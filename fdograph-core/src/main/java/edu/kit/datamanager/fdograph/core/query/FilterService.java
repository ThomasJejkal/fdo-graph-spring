package edu.kit.datamanager.fdograph.core.query;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.Count;
import org.springframework.stereotype.Service;

@Service
public class FilterService {

    /** Counting stops here, as counting the FDOs of a filter takes as long as listing all of them. */
    public static final long COUNT_CAP = 100_000;

    /**
     * Finds the FDOs satisfying all filters that have values, ending in the column {@code candidate}. A filter holds
     * for an FDO if one of the filter's values is the value of an attribute of the FDO, under the filter's info type
     * or one it subsumes.
     */
    private static final String MATCH_VALUED_FILTERS = """
            UNWIND $filters AS filter
                        // Gather all attributes satisfying a particular filter
                        CALL (filter) {
                            // The values the filter asks for, exact ones straight from the index, the others by search
                            CALL (filter) {
                                UNWIND (CASE WHEN filter.exact THEN filter.values ELSE [] END) AS value_term
                                MATCH (value:Value { raw_value: value_term })
                                RETURN value
                                UNION
                                UNWIND (CASE WHEN filter.exact THEN [] ELSE filter.values END) AS value_term
                                MATCH (value:Value)
                                WHERE toLower(value.raw_value) CONTAINS toLower(value_term)
                                RETURN value
                            }
                            MATCH (value)<-[:HAS_VALUE]-(attr:Attribute)-[:HAS_TYPE]->(type)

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
                        WITH attrs, breadth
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
            """;

    /** A query over filters, ending in a WHERE clause that more conditions can be appended to with AND. */
    private record Match(String cypher, Map<String, Object> parameters) {

        Match with(String name, Object value) {
            var all = new java.util.HashMap<>(parameters);
            all.put(name, value);
            return new Match(cypher, all);
        }
    }

    /**
     * The query for FDOs satisfying all filters, which must not be empty. Filters with values go through the
     * values, which is how the database finds the FDOs of a value fast. A filter with an info type only has no value
     * to start from, as it holds for every attribute of the type, which can be most of the graph. It is checked
     * on each FDO found instead, or, if there is nothing else, is where the search starts.
     */
    private static Match match(List<Filter> filters) {
        var valued = filters.stream().filter(filter -> !filter.typeOnly()).toList();
        var types = filters.stream().filter(Filter::typeOnly).map(Filter::infoType).distinct().toList();
        var parameters = new java.util.HashMap<String, Object>();
        var cypher = new StringBuilder();
        int checked = 0;
        if (valued.isEmpty()) {
            cypher.append("""
                    MATCH (:InfoType { pid: $type0 }) -[:SUBSUMES*0..1]-> (:InfoType)
                          <-[:HAS_TYPE]- (:Attribute) <-[:HAS_ATTR]- (candidate:FDO)
                    WHERE true
                    """);
            checked = 1;
        } else {
            cypher.append(MATCH_VALUED_FILTERS);
            parameters.put("filters", parameters(valued));
        }
        for (int i = 0; i < types.size(); i++) {
            parameters.put("type" + i, types.get(i));
            if (i >= checked) {
                cypher.append("""
                        AND EXISTS {
                            (candidate) -[:HAS_ATTR]-> (:Attribute) -[:HAS_TYPE]-> (:InfoType)
                                <-[:SUBSUMES*0..1]- (:InfoType { pid: $type%d })
                        }
                        """.formatted(i));
            }
        }
        return new Match(cypher.toString(), parameters);
    }

    /** A fulltext search is looked at up to this many FDOs, the best match first. */
    public static final long SEARCH_CAP = 10_000;

    private final Neo4jGraph graph;
    private final SearchService search;

    public FilterService(Neo4jGraph graph, SearchService search) {
        this.graph = graph;
        this.search = search;
    }

    /** The FDOs of a fulltext search that satisfy the filters, and whether the search stopped at its cap. */
    private record Ranked(List<String> pids, boolean capped) {
    }

    private Ranked ranked(String text, List<Filter> filters) {
        var hits = search.rankedFdoPids(text, SEARCH_CAP);
        boolean capped = hits.size() >= SEARCH_CAP;
        if (filters.isEmpty() || hits.isEmpty()) {
            return new Ranked(hits, capped);
        }
        var match = match(filters).with("within", hits);
        var satisfying = new java.util.HashSet<>(collectResults(graph.query(match.cypher() + """
                AND candidate.pid IN $within
                RETURN DISTINCT candidate.pid AS pid
                """, match.parameters())));
        return new Ranked(hits.stream().filter(satisfying::contains).toList(), capped);
    }

    /**
     * Fulltext search for FDOs, optionally narrowed down by filters. The fulltext index is asked first, as it is
     * what knows names and descriptions; the filters are then checked for the FDOs it found.
     *
     * @param text A Lucene query.
     * @param filters Filters all of which must hold, may be empty.
     * @param skip The start index.
     * @param limit The max. number of returned pids.
     *
     * @return A list of FDO PIDs, the best match first.
     */
    public List<String> searchFdos(String text, List<Filter> filters, long skip, long limit) {
        var pids = ranked(text, filters).pids();
        int from = (int) Math.min(skip, pids.size());
        int to = (int) Math.min(skip + limit, pids.size());
        return pids.subList(from, to);
    }

    /**
     * The number of FDOs {@link #searchFdos} would return over all pages.
     *
     * @return The number, which is exact unless the search reached {@link #SEARCH_CAP}.
     */
    public Count countSearch(String text, List<Filter> filters) {
        var found = ranked(text, filters);
        return new Count(found.pids().size(), !found.capped());
    }

    /** Get all FDOs only restricted by the limit (max returned number of FDOs).
     *
     * @param skip The start index.
     * @param limit The max number of results.
     *
     * @return A list of FDOs, ordered by PID such that paging is stable.
     */
    public List<String> allFdos(long skip, long limit) {
        return collectResults(graph.query("""
                MATCH (fdo:FDO)
                RETURN fdo.pid AS pid
                ORDER BY pid
                SKIP $skip
                LIMIT $limit
                """, Map.of("limit", limit, "skip", skip)));
    }

    /** Filter FDOs by the provided list of filters and return a max. of limit results. Filters are provided as list. Each Filter may contain
     *  an info_type, i.e., the type to match, which is optional, and a value to match, which is mandatory. An object is returned if it
     *  satisfies all provided filters. If no info_type is provided, all attributes are checked for having the provided value. Matching the
     *  values is done case-insensitive and using CONTAINS, such that also partly matching values will succeed, unless the
     *  filter asks for an exact match. A filter with an info type and no values holds for the FDOs having any attribute of
     *  that type.
     *
     * @param filters A list of filters.
     * @param skip The start index.
     * @param limit The max. number of returned pids.
     *
     * @return A list of FDO PIDs matching all filters, ordered by PID such that paging is stable.
     */
    public List<String> filterFdos(List<Filter> filters, long skip, long limit) {
        if (filters.isEmpty()) {
            return allFdos(skip, limit);
        }
        var match = match(filters).with("limit", limit).with("skip", skip);
        return collectResults(graph.query(match.cypher() + """
                // Return distinct FDO identifiers
                RETURN DISTINCT candidate.pid AS pid
                ORDER BY pid
                SKIP $skip
                LIMIT $limit
                """, match.parameters()));
    }

    /**
     * The number of FDOs {@link #filterFdos} would return over all pages.
     *
     * @param filters A list of filters.
     *
     * @return The number, which is exact unless there are more than {@link #COUNT_CAP}.
     */
    public Count countFdos(List<Filter> filters) {
        if (filters.isEmpty()) {
            var rows = graph.query("MATCH (fdo:FDO) RETURN count(fdo) AS n");
            return new Count(((Number) rows.getFirst().get("n")).longValue(), true);
        }
        var match = match(filters).with("cap", COUNT_CAP + 1);
        var rows = graph.query(match.cypher() + """
                WITH DISTINCT candidate
                LIMIT $cap
                RETURN count(candidate) AS n
                """, match.parameters());
        long n = ((Number) rows.getFirst().get("n")).longValue();
        return n > COUNT_CAP ? new Count(COUNT_CAP, false) : new Count(n, true);
    }

    /**
     * Check explicitly, which FDOs are having an attribute of type infoType with the provided value. In contrast to
     * a filter, the value has to be the one of the attribute, as there is a specific one that is looked for.
     *
     * @param infoType The attribute type or empty for wildcard check.
     * @param value The value the attribute of type infoType must have for the FDO to match.
     * @param skip The start index.
     * @param limit The max. number of returned pids.
     *
     * @return A list of FDO PIDs.
     */
    public List<String> backlinks(String infoType, String value, long skip, long limit) {
        return filterFdos(List.of(new Filter(infoType, List.of(value), true)), skip, limit);
    }

    private static List<Map<String, Object>> parameters(List<Filter> filters) {
        var parameters = new ArrayList<Map<String, Object>>();
        for (Filter filter : filters) {
            var entry = new java.util.HashMap<String, Object>();
            entry.put("info_type", filter.infoType());
            entry.put("values", filter.values());
            entry.put("exact", filter.exact());
            parameters.add(entry);
        }
        return parameters;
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
