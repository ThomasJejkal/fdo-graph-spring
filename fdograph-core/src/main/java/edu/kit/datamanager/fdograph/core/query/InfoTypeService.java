package edu.kit.datamanager.fdograph.core.query;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import org.springframework.stereotype.Service;

@Service
public class InfoTypeService {

    private final Neo4jGraph graph;

    public InfoTypeService(Neo4jGraph graph) {
        this.graph = graph;
    }

    /** Obtain all mappings an info type takes part in, whether as subject or as object. There is currently no
     * limitation for the number of obtained mappings. By default, Neo4J will fetch ALL rows matching the query.
     *
     * @TODO Add limit if required.
     *
     * @param pid The PID of the info type.
     *
     * @return A list of mapping rows containing subject_id, subject_label, predicate_id, object_id, object_label,
     * mapping_justification, mapping_date, author_id, and author_label.
     */
    public List<MappingRow> inspectMappings(String pid) {
        var rows = graph.query("""
                MATCH (infoTypeNode:InfoType {pid: $pid})
                MATCH (mappingNode:Mapping) -[:HAS_SUBJECT|HAS_OBJECT]-> (infoTypeNode)
                MATCH (subject) <-[:HAS_SUBJECT]- (mappingNode) -[:HAS_OBJECT]-> (object)
                MATCH (mappingNode) -[:HAS_AUTHOR]-> (author:Value)
                RETURN subject.pid AS subject_id,
                       subject.name AS subject_label,
                       mappingNode.predicate AS predicate_id,
                       object.pid AS object_id,
                       object.name AS object_label,
                       mappingNode.mapping_justification AS mapping_justification,
                       mappingNode.mapping_date AS mapping_date,
                       author.raw_value AS author_id,
                       author.name AS author_label
                """, Map.of("pid", pid));
        return rows.stream().map(r -> new MappingRow(
                (String) r.get("subject_id"), (String) r.get("subject_label"),
                (String) r.get("predicate_id"), (String) r.get("object_id"),
                (String) r.get("object_label"), (String) r.get("mapping_justification"),
                (String) r.get("mapping_date"), (String) r.get("author_id"),
                (String) r.get("author_label"))).toList();
    }

    /** Return a list of values the provided info type refers to. The results are sorted by occurrence.
     *
     * @param pid The PID of the info type.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return A list of ValueRow objects containing raw_value, name, and occurrences of associated value nodes.
     */
    public List<ValueRow> inspectValues(String pid, long skip, long limit) {
        var rows = graph.query("""
                MATCH (:InfoType { pid: $pid }) <-[:HAS_TYPE]- (attr) -[:HAS_VALUE]-> (value:Value)
                RETURN value.raw_value AS raw_value,
                       value.name AS name,
                       count { (attr) <-[:HAS_ATTR]- () } AS occurrences
                ORDER BY occurrences DESC
                SKIP $skip
                LIMIT $limit
                """, Map.of("pid", pid, "limit", limit, "skip", skip));
        return rows.stream().map(r -> new ValueRow(
                (String) r.get("raw_value"), (String) r.get("name"),
                ((Number) r.get("occurrences")).longValue())).toList();
    }
}
