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

    /** The mappings an info type takes part in, whether as subject or as object. */
    public List<MappingRow> inspectMappings(String term) {
        var rows = graph.query("""
                MATCH (info_type:InfoType {term: $term})
                MATCH (mapping:Mapping) -[:SUBJECT|OBJECT]-> (info_type)
                MATCH (subject) <-[:SUBJECT]- (mapping) -[:OBJECT]-> (object)
                MATCH (mapping) -[:AUTHOR]-> (author:Value)
                RETURN subject.term AS subject_id,
                       subject.name AS subject_label,
                       mapping.predicate AS predicate_id,
                       object.term AS object_id,
                       object.name AS object_label,
                       mapping.mapping_justification AS mapping_justification,
                       mapping.mapping_date AS mapping_date,
                       author.term AS author_id,
                       author.name AS author_label
                """, Map.of("term", term));
        return rows.stream().map(r -> new MappingRow(
                (String) r.get("subject_id"), (String) r.get("subject_label"),
                (String) r.get("predicate_id"), (String) r.get("object_id"),
                (String) r.get("object_label"), (String) r.get("mapping_justification"),
                (String) r.get("mapping_date"), (String) r.get("author_id"),
                (String) r.get("author_label"))).toList();
    }

    /** The values an info type holds, the most used first. */
    public List<ValueRow> inspectValues(String term, long limit) {
        var rows = graph.query("""
                MATCH (:InfoType { term: $term }) <-[:TYPE]- (attr) -[:VALUE]-> (value:Value)
                RETURN value.term AS term,
                       value.name AS name,
                       count { (attr) <-[:HAS_ATTR]- () } AS occurrences
                ORDER BY occurrences DESC
                LIMIT $limit
                """, Map.of("term", term, "limit", limit));
        return rows.stream().map(r -> new ValueRow(
                (String) r.get("term"), (String) r.get("name"),
                ((Number) r.get("occurrences")).longValue())).toList();
    }
}
