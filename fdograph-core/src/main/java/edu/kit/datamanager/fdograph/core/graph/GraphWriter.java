package edu.kit.datamanager.fdograph.core.graph;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Curie;
import edu.kit.datamanager.fdograph.core.model.Enrichment;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.core.model.Props;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The only step of the ingest that touches Neo4j: the Cypher write passes.
 */
@Component
public class GraphWriter {

    private static final Logger log = LoggerFactory.getLogger(GraphWriter.class);

    public static final int BATCH_SIZE = 1000;
    public static final int ATTRIBUTE_BATCH_SIZE = 10_000;

    private final Neo4jGraph graph;

    public GraphWriter(Neo4jGraph graph) {
        this.graph = graph;
    }

    /**
     * A value nothing enriched still speaks for itself, if its info type is a literal one.
     */
    public static Props literalProps(Props infoType, String value) {
        String name = infoType.name() == null ? "" : infoType.name().toLowerCase(Locale.ROOT);
        if (name.endsWith("name") || name.endsWith("resourcetype")) {
            return Props.ofName(value);
        }
        if (name.endsWith("description")) {
            return Props.ofDescription(value);
        }
        return Props.EMPTY;
    }

    public static List<Map<String, Object>> distinctInfoTypes(
            List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        var infoTypes = new LinkedHashMap<String, Map<String, Object>>();
        for (String pid : fdoPids) {
            for (Attr attr : records.get(pid)) {
                infoTypes.computeIfAbsent(attr.infoType(), term -> Map.of(
                        "info_type", term,
                        "enriched_info_type", enrichment.infoType(term).toMap()));
            }
        }
        return new ArrayList<>(infoTypes.values());
    }

    public static List<Map<String, Object>> distinctAttributes(
            List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        var attributes = new LinkedHashMap<String, Map<String, Object>>();
        for (String pid : fdoPids) {
            for (Attr attr : records.get(pid)) {
                attributes.computeIfAbsent(attr.key(), key -> {
                    Props enriched = enrichment.value(attr.value());
                    if (enriched.isEmpty()) {
                        enriched = literalProps(enrichment.infoType(attr.infoType()), attr.value());
                    }
                    return Map.of(
                            "attribute", key,
                            "info_type", attr.infoType(),
                            "value", attr.value(),
                            "enriched_value", enriched.toMap());
                });
            }
        }
        return new ArrayList<>(attributes.values());
    }

    /**
     * Three passes: info types, then distinct attributes matching them, then the FDOs.
     */
    public void ingestFdos(List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        var infoTypes = distinctInfoTypes(fdoPids, records, enrichment);
        writeInfoTypes(infoTypes);
        log.info("Ingested {} info types", infoTypes.size());

        var attributes = distinctAttributes(fdoPids, records, enrichment);
        for (var batch : batches(attributes, ATTRIBUTE_BATCH_SIZE)) {
            writeAttributes(batch);
        }
        log.info("Ingested {} attributes", attributes.size());

        for (var batch : batches(fdoPids, BATCH_SIZE)) {
            writeFdos(batch, records);
        }
        log.info("Ingested {} FDOs", fdoPids.size());
    }

    /**
     * Pass 1 of 3. Every distinct info type, so the later passes can MATCH them.
     */
    public void writeInfoTypes(List<Map<String, Object>> infoTypes) {
        graph.write("""
                UNWIND $rows AS row
                MERGE (info_type:InfoType { term: row.info_type })
                SET info_type += row.enriched_info_type
                """, Map.of("rows", infoTypes));
    }

    /**
     * Pass 2 of 3. Every distinct attribute with its value and both edges.
     */
    public void writeAttributes(List<Map<String, Object>> attributes) {
        graph.write("""
                UNWIND $rows AS row
                MERGE (attribute:Attribute { key: row.attribute })
                WITH row, attribute
                MATCH (info_type:InfoType { term: row.info_type })
                MERGE (attribute) -[:TYPE]-> (info_type)
                
                MERGE (value:Value { term: row.value })
                SET value += row.enriched_value
                MERGE (attribute) -[:VALUE]-> (value)
                """, Map.of("rows", attributes));
    }

    /**
     * Pass 3 of 3. The FDOs and their links to the attributes pass 2 already wrote. Only two
     * fields per row: the payload, not the graph work, is what this costs.
     */
    public void writeFdos(List<String> fdoPids, Map<String, List<Attr>> records) {
        var rows = new ArrayList<Map<String, Object>>();
        for (String pid : fdoPids) {
            for (Attr attr : records.get(pid)) {
                rows.add(Map.of("fdo", pid, "attribute", attr.key()));
            }
        }
        graph.write("""
                UNWIND $rows AS row
                MERGE (fdo:Value { term: row.fdo }) // FDOs live in the Value namespace
                SET fdo:FDO
                WITH row, fdo
                MATCH (attribute:Attribute { key: row.attribute })
                MERGE (fdo) -[:HAS_ATTR]-> (attribute)
                """, Map.of("rows", rows));
    }

    /**
     * One end of a mapping: a handle is an info type, a curie stands in for one.
     */
    private static Map<String, Object> mappingEnd(Curie curie, Enrichment enrichment) {
        if (curie.isHandle()) {
            // a handle is only an info type, so this re-sets the label it merged on
            return Map.of("label", "InfoType", "term", curie.name(),
                    "props", enrichment.infoType(curie.name()).toMap());
        }
        // the expansion rides along so the rdf export can serialise the curie as a real iri
        return Map.of("label", "Predicate", "term", curie.curie(),
                "props", Map.of("prefix", curie.prefix(), "namespace", curie.namespace()));
    }

    public void writeMappings(List<Mapping> mappings, Enrichment enrichment) {
        var rows = new ArrayList<Map<String, Object>>();
        for (Mapping mapping : mappings) {
            var row = new LinkedHashMap<String, Object>();
            row.put("subject", mappingEnd(mapping.subject(), enrichment));
            row.put("object", mappingEnd(mapping.object(), enrichment));
            row.put("predicate", mapping.predicate());
            row.put("mapping_justification", mapping.mappingJustification());
            // an author is a value with no info type of its own
            row.put("author", Map.of("term", mapping.author(), "props", enrichment.value(mapping.author()).toMap()));
            row.put("mapping_date", mapping.mappingDate());
            rows.add(row);
        }
        graph.write("""
                UNWIND $rows AS row
                MERGE (subject:InfoType { term: row.subject.term })
                SET subject:$(row.subject.label), subject += row.subject.props
                MERGE (object:InfoType { term: row.object.term })
                SET object:$(row.object.label), object += row.object.props
                MERGE (subject) <-[:SUBJECT]- (mapping:Mapping { predicate: row.predicate })
                      -[:OBJECT]-> (object)
                ON CREATE SET
                    mapping.mapping_justification = row.mapping_justification,
                    mapping.mapping_date = row.mapping_date
                MERGE (author:Value {term: row.author.term})
                ON CREATE SET author += row.author.props
                MERGE (mapping) -[:AUTHOR]-> (author)
                """, Map.of("rows", rows));
        calculateSubsumes();
    }

    void calculateSubsumes() {
        var direct = graph.write("""
                MATCH (subject)<-[:SUBJECT]-(mapping:Mapping)-[:OBJECT]->(object)
                WITH mapping,
                     CASE mapping.predicate
                       WHEN 'skos:exactMatch' THEN [[subject, object], [object, subject]]
                       WHEN 'skos:narrowMatch' THEN [[subject, object]]
                       WHEN 'skos:broadMatch' THEN [[object, subject]]
                       END AS pairs
                UNWIND pairs AS pair
                WITH pair[0] AS broader, pair[1] AS narrower
                MERGE (broader)-[:SUBSUMES]->(narrower)
                """);
        var transitive = graph.write("""
                MATCH (a:InfoType)-[:SUBSUMES*]->(b:InfoType)
                WHERE a <> b  // exactMatch goes both ways, so paths close back into self-loops
                WITH collect(DISTINCT [a, b]) AS pairs // collect all before proceeding
                UNWIND pairs AS pair
                WITH pair[0] AS broader, pair[1] AS narrower
                MERGE (broader)-[:SUBSUMES]->(narrower)
                """);
        log.info("Added {} direct and {} transitive SUBSUMES edges",
                direct.counters().relationshipsCreated(), transitive.counters().relationshipsCreated());
    }

    static <T> List<List<T>> batches(List<T> items, int size) {
        var batches = new ArrayList<List<T>>();
        for (int from = 0; from < items.size(); from += size) {
            batches.add(items.subList(from, Math.min(items.size(), from + size)));
        }
        return batches;
    }
}
