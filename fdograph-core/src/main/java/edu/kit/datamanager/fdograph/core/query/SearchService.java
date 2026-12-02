package edu.kit.datamanager.fdograph.core.query;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Results.FdoHit;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeHit;
import edu.kit.datamanager.fdograph.core.model.Results.Match;
import org.springframework.stereotype.Service;

@Service
public class SearchService {

    /** Field weights for fulltext query. */
    private static final Map<String, Integer> FIELDS = new LinkedHashMap<>();

    static {
        FIELDS.put("name", 5);
        FIELDS.put("alt_names", 3);
        FIELDS.put("description", 1);
    }

    private final Neo4jGraph graph;

    public SearchService(Neo4jGraph graph) {
        this.graph = graph;
    }

    /** The lucene query in each field; phrases, fuzziness etc. are the caller's to ask for. */
    static String boosted(String text) {
        return FIELDS.entrySet().stream()
                .map(field -> "%s:(%s)^%d".formatted(field.getKey(), text, field.getValue()))
                .collect(Collectors.joining(" OR "));
    }

    /**
     * Search for FDOs using the fulltext search for the provided value. Multiple matches for one FDO will increase its
     * final score, as single scores are summed up. As a result, the PID, the overall score, and the map of matches for
     * each FDO is returned.
     *
     * @param value The value to search for.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return A list of FdoHit objects.
     */
    @SuppressWarnings("unchecked")
    public List<FdoHit> searchFdos(String value, long skip, long limit) {
        var rows = graph.query("""
                CALL db.index.fulltext.queryNodes('value_text', $text) //search full text index
                YIELD node AS valueNode, score
                MATCH (fdo:FDO) -[:HAS_ATTR]-> (:Attribute) -[:HAS_VALUE]-> (valueNode) //obtain FDO node for value node
                WITH fdo, valueNode, coalesce(valueNode.name, valueNode.raw_value) AS name, score //extract name or raw_value and score
                ORDER BY score DESC
                WITH fdo, collect({raw_value: valueNode.raw_value, name: name, score: score}) AS matches,
                     sum(score) AS score //sum all scores in case of multiple matches per FDO
                RETURN fdo.pid AS pid, score, matches //return PID, score and all matches for each FDO
                ORDER BY score DESC
                SKIP $skip
                LIMIT $limit
                """, Map.of("text", boosted(value), "limit", limit, "skip", skip));
        return rows.stream().map(row -> new FdoHit(
                (String) row.get("pid"),
                ((Number) row.get("score")).doubleValue(),
                ((List<Map<String, Object>>) row.get("matches")).stream()
                        .map(m -> new Match((String) m.get("raw_value"), (String) m.get("name"),
                                ((Number) m.get("score")).doubleValue()))
                        .toList())).toList();
    }

    /**
     * The PIDs of the FDOs a fulltext search finds, the best match first. Unlike {@link #searchFdos} this carries no
     * matches, so it is cheap enough to be combined with filters.
     *
     * @param value The Lucene query.
     * @param cap The most FDOs to return.
     *
     * @return The PIDs, ordered by the summed score of their matching values.
     */
    public List<String> rankedFdoPids(String value, long cap) {
        var rows = graph.query("""
                CALL db.index.fulltext.queryNodes('value_text', $text)
                YIELD node AS valueNode, score
                MATCH (fdo:FDO) -[:HAS_ATTR]-> (:Attribute) -[:HAS_VALUE]-> (valueNode)
                WITH fdo, sum(score) AS score
                ORDER BY score DESC, fdo.pid
                LIMIT $cap
                RETURN fdo.pid AS pid
                """, Map.of("text", boosted(value), "cap", cap));
        return rows.stream().map(row -> (String) row.get("pid")).toList();
    }

    /**Search info types by the provided value in their fulltext index. Search will include the enrichment output for
     * the info types, i.e., their name, alt_names, and description. Each result will contain the info type PID, the
     * name and the score.
     *
     * @param value The value to search for.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return A list of InfoTypeHit objects.
     */
    public List<InfoTypeHit> searchInfoTypes(String value, long skip, long limit) {
        var rows = graph.query("""
                CALL db.index.fulltext.queryNodes('info_type_text', $text)
                YIELD node AS infoTypeNode, score
                RETURN infoTypeNode.pid AS pid, coalesce(infoTypeNode.name, infoTypeNode.pid) AS name, score
                ORDER BY score DESC
                SKIP $skip
                LIMIT $limit
                """, Map.of("text", boosted(value), "limit", limit, "skip", skip));
        return rows.stream().map(row -> new InfoTypeHit(
                (String) row.get("pid"), (String) row.get("name"),
                ((Number) row.get("score")).doubleValue())).toList();
    }
}
