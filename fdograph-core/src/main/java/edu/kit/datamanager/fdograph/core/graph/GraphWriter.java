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

    /**Max. number of FDOs per batch write.*/
    public static final int BATCH_SIZE = 1000;
    /**Max. number of attributes per batch write.*/
    public static final int ATTRIBUTE_BATCH_SIZE = 10_000;

    private final Neo4jGraph graph;

    public GraphWriter(Neo4jGraph graph) {
        this.graph = graph;
    }

    /**
     * Ingest all FDOs into the graph. This will be done in three steps: write info types, write attributes, and write
     * FDOs. Before writing, the according nodes are created by joining raw information and enrichment results.
     *
     * @param fdoPids The list of FDO PIDs to ingest.
     * @param records The map of FDO records to ingest.
     * @param enrichment The previously obtained enrichment information for types and attributes.
     */
    public void ingestFdos(List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        //collect and write info types in one go
        var infoTypeNodes = collectInfoTypeNodes(fdoPids, records, enrichment);
        writeInfoTypeNodes(infoTypeNodes);
        log.info("Ingested {} info types", infoTypeNodes.size());

        //collect and write attribute nodes in batches
        var attributeNodes = collectAttributeNodes(fdoPids, records, enrichment);
        for (var batch : batches(attributeNodes, ATTRIBUTE_BATCH_SIZE)) {
            writeAttributeNodes(batch);
        }
        log.info("Ingested {} attributeNodes", attributeNodes.size());

        //collect and write FDOs in batches
        var fdoNodes = collectFdoNodes(fdoPids, records);
        for (var batch : batches(fdoPids, BATCH_SIZE)) {
            writeFdos(fdoNodes);
        }
        log.info("Ingested {} FDOs", fdoPids.size());
    }

    /**
     * Collect information for attribute nodes. The method will traverse all FDOs and their records and will obtain
     * available enrichment information for each attribute values. Based in this, it will create a map of nodes
     * containing the attribute key, the info type, the value, and the enrichment contents.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param records The list of FDO records by PID.
     * @param enrichment The enrichment results previously obtained.
     *
     * @return A list of maps containing the attribute nodes.
     */
    public static List<Map<String, Object>> collectAttributeNodes(
            List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        var attributeNodes = new LinkedHashMap<String, Map<String, Object>>();
        for (String fdoPid : fdoPids) {
            for (Attr attr : records.get(fdoPid)) {
                attributeNodes.computeIfAbsent(attr.key(), key -> {
                    Props enriched = enrichment.value(attr.value());
                    if (enriched.isEmpty()) {
                        //no enrichment found, use naive enrichment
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
        return new ArrayList<>(attributeNodes.values());
    }

    /**
     * Write the attribute nodes to the graph.
     */
    private void writeAttributeNodes(List<Map<String, Object>> attributeNodes) {
        graph.write("""
                UNWIND attributeNodes AS attributeNode
                MERGE (attribute:Attribute { key: attributeNode.attribute })
                WITH attributeNode, attribute
                MATCH (info_type:InfoType { term: attributeNode.info_type })
                MERGE (attribute) -[:TYPE]-> (info_type)
                
                MERGE (value:Value { term: attributeNode.value })
                SET value += attributeNode.enriched_value
                MERGE (attribute) -[:VALUE]-> (value)
                """, Map.of("attributeNodes", attributeNodes));
    }

    /**
     * Apply naive props creation based on the type name. Called only if no enrichment was found for the type.
     *
     * @param infoType The type.
     * @param value The type value.
     *
     * @return Props for the type.
     */
    public static Props literalProps(Props infoType, String value) {
        String name = infoType.name() == null ? "" : infoType.name().toLowerCase(Locale.ROOT);
        //naive assignment of name props
        if (name.endsWith("name") || name.endsWith("resourcetype")) {
            return Props.ofName(value);
        }
        //naive assignment of description props
        if (name.endsWith("description")) {
            return Props.ofDescription(value);
        }
        return Props.EMPTY;
    }

    /**
     * Prepare the graph contents for all info types. The function will go through all PIDs and though all attributes
     * per PID and extract the info type as well as the enrichment information. Both are put into a map of which the
     * key is the info type and the value are the graph contents, i.e., into_type and enriched_info_type.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param records The map of FDO record where the FDO PID is the key.
     * @param enrichment The enrichment information for all types.
     *
     * @return A map containing keys into_type and enriched_info_type.
     */
    public static List<Map<String, Object>> collectInfoTypeNodes(
            List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        var infoTypeNodes = new LinkedHashMap<String, Map<String, Object>>();
        for (String fdoPid : fdoPids) {
            for (Attr fdoAttribute : records.get(fdoPid)) {
                infoTypeNodes.computeIfAbsent(fdoAttribute.infoType(), attrInfoType -> Map.of(
                        "info_type", attrInfoType,
                        "enriched_info_type", enrichment.infoType(attrInfoType).toMap()));
            }
        }
        return new ArrayList<>(infoTypeNodes.values());
    }

    /**
     * Write all info type nodes to the graph. The provided list of nodes comes from distinctInfoTypes and be directly used.
     *
     * @param infoTypeNodes A list of maps containing the info type id in field info_type and the enrichment information
     *                     in field with key enriched_info_type.
     */
    public void writeInfoTypeNodes(List<Map<String, Object>> infoTypeNodes) {
        graph.write("""
                UNWIND $infoTypeNodes AS infoTypeNode
                MERGE (info_type:InfoType { term: infoTypeNode.info_type })
                SET info_type += infoTypeNode.enriched_info_type
                """, Map.of("infoTypeNodes", infoTypeNodes));
    }

    /**
     * Prepare the graph contents for all FDOs. The function will go through all PIDs and though all attributes
     * per PID and will for each pair create a map of fdo and attribute key. All maps are then returned as list. There
     * is no further content added, as types and attributes are ingested separately before, such that additional
     * enrichment information is already in the graph.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param records The map of FDO record where the FDO PID is the key.
     *
     * @return A list containing a map of fdo PID and attribute key for each attribute.
     */
    private List<Map<String, Object>> collectFdoNodes(List<String> fdoPids, Map<String, List<Attr>> records){
        var fdoNodes = new ArrayList<Map<String, Object>>();
        for (String fdoPid : fdoPids) {
            List<Attr> fdoAttributes = records.get(fdoPid);
            for (Attr fdoAttribute : fdoAttributes) {
                fdoNodes.add(Map.of("fdo", fdoPid, "attribute", fdoAttribute.key()));
            }
        }
        return fdoNodes;
    }

    /**
     * Write all FDOs to the graph. The function brings together the PIDs and the attributes in multiple nodes all
     * linked to the same FDO by PID.
     *
     * @param fdoNodes A list of FDO nodes containing the FDO pid in attribute fdo and all attributes.
     */
    public void writeFdos(List<Map<String, Object>> fdoNodes) {

        graph.write("""
                UNWIND $nodes AS node
                MERGE (fdo:Value { term: node.fdo }) // FDOs live in the Value namespace
                SET fdo:FDO
                WITH node, fdo
                MATCH (attribute:Attribute { key: node.attribute })
                MERGE (fdo) -[:HAS_ATTR]-> (attribute)
                """, Map.of("nodes", fdoNodes));
    }

    /**
     * Write the provided mappings and enrichments to the graph. Enrichments may contain additional information for
     * subject, object, and the mapping author. After writing all
     *
     * @param mappings The list of mappings to write.
     * @param enrichment The enrichment information previously obtained.
     */
    public void writeMappings(List<Mapping> mappings, Enrichment enrichment) {
        var triples = new ArrayList<Map<String, Object>>();
        for (Mapping mapping : mappings) {
            var triple = new LinkedHashMap<String, Object>();
            triple.put("subject", mappingEnd(mapping.subject(), enrichment));
            triple.put("object", mappingEnd(mapping.object(), enrichment));
            triple.put("predicate", mapping.predicate());
            triple.put("mapping_justification", mapping.mappingJustification());
            // an author is a value with no info type of its own
            triple.put("author", Map.of("term", mapping.author(), "props", enrichment.value(mapping.author()).toMap()));
            triple.put("mapping_date", mapping.mappingDate());
            triples.add(triple);
        }
        graph.write("""
                UNWIND $triples AS triple
                MERGE (subject:InfoType { term: triple.subject.term })
                SET subject:$(triple.subject.label), subject += triple.subject.props
                MERGE (object:InfoType { term: triple.object.term })
                SET object:$(triple.object.label), object += triple.object.props
                MERGE (subject) <-[:SUBJECT]- (mapping:Mapping { predicate: triple.predicate })
                      -[:OBJECT]-> (object)
                ON CREATE SET
                    mapping.mapping_justification = triple.mapping_justification,
                    mapping.mapping_date = triple.mapping_date
                MERGE (author:Value {term: triple.author.term})
                ON CREATE SET author += triple.author.props
                MERGE (mapping) -[:AUTHOR]-> (author)
                """, Map.of("triples", triples));
        calculateSubsumes();
    }

    /**
     * Create node information for a mapping's end, i.e, a type node of a target IRI node. Additional props are either
     * results of a previous enrichment (types only) or prefix and namespace (target IRI).
     *
     * @param curie The IRI, which can be a handle URL or a mapping target IRI.
     * @param enrichment The enrichment previously applied for curie. Only evaluated for types.
     *
     * @return A map containing all note attributes.
     */
    private Map<String, Object> mappingEnd(Curie curie, Enrichment enrichment) {
        if (curie.isHandle()) {
            // a handle is only an info type, so this re-sets the label it merged on
            return Map.of("label", "InfoType", "term", curie.name(),
                    "props", enrichment.infoType(curie.name()).toMap());
        }
        // the expansion rides along so the rdf export can serialise the curie as a real iri
        return Map.of("label", "Predicate", "term", curie.curie(),
                "props", Map.of("prefix", curie.prefix(), "namespace", curie.namespace()));
    }

    /**
     * Create direct and transitive subsumption, i.e., broader matches subsume narrower matches, for mappings and
     * types.
     */
    private void calculateSubsumes() {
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

    /**
     * Split the provided list in batches of size elements.
     *
     * @param items The list of items.
     * @param size The size of one batch.
     *
     * @return A list of lists, each with max size elements.
     *
     * @param <T> The generic type of list items.
     */
    private <T> List<List<T>> batches(List<T> items, int size) {
        var batches = new ArrayList<List<T>>();
        for (int from = 0; from < items.size(); from += size) {
            batches.add(items.subList(from, Math.min(items.size(), from + size)));
        }
        return batches;
    }
}
