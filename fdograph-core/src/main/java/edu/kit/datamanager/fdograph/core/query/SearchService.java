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
     * FDOs by the summed score of their matching values, so words may match different ones. Each
     * FDO comes with its matches best first, so the caller can see what its score is made of.
     */
    @SuppressWarnings("unchecked")
    public List<FdoHit> searchFdos(String text, long limit) {
        var rows = graph.query("""
                CALL db.index.fulltext.queryNodes('value_text', $text)
                YIELD node AS valueNode, score
                MATCH (fdo:FDO) -[:HAS_ATTR]-> (:Attribute) -[:HAS_VALUE]-> (valueNode)
                WITH fdo, valueNode, coalesce(valueNode.name, valueNode.raw_value) AS name, score
                ORDER BY score DESC
                WITH fdo, collect({raw_value: valueNode.raw_value, name: name, score: score}) AS matches,
                     sum(score) AS score
                RETURN fdo.pid AS pid, score, matches
                ORDER BY score DESC
                LIMIT $limit
                """, Map.of("text", boosted(text), "limit", limit));
        return rows.stream().map(row -> new FdoHit(
                (String) row.get("pid"),
                ((Number) row.get("score")).doubleValue(),
                ((List<Map<String, Object>>) row.get("matches")).stream()
                        .map(m -> new Match((String) m.get("raw_value"), (String) m.get("name"),
                                ((Number) m.get("score")).doubleValue()))
                        .toList())).toList();
    }

    public List<InfoTypeHit> searchInfoTypes(String text, long limit) {
        var rows = graph.query("""
                CALL db.index.fulltext.queryNodes('info_type_text', $text)
                YIELD node AS infoTypeNode, score
                RETURN infoTypeNode.pid AS pid, coalesce(infoTypeNode.name, infoTypeNode.pid) AS name, score
                ORDER BY score DESC
                LIMIT $limit
                """, Map.of("text", boosted(text), "limit", limit));
        return rows.stream().map(row -> new InfoTypeHit(
                (String) row.get("pid"), (String) row.get("name"),
                ((Number) row.get("score")).doubleValue())).toList();
    }
}
