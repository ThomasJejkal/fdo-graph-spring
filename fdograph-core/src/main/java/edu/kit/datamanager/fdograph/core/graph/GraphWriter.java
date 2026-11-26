package edu.kit.datamanager.fdograph.core.graph;

import java.util.*;

import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Curie;
import edu.kit.datamanager.fdograph.core.model.Enrichment;
import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.core.model.Props;
import org.neo4j.driver.summary.ResultSummary;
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
        log.info("Ingesting {} infoTypeNodes", infoTypeNodes.size());
        writeInfoTypeNodes(infoTypeNodes);
        log.info("Successfully ingested {} infoTypeNodes", infoTypeNodes.size());

        //collect and write attribute nodes in batches
        var attributeNodes = collectAttributeNodes(fdoPids, records, enrichment);

        log.info("Ingesting {} attributeNodes", attributeNodes.size());
        for (var batch : batches(attributeNodes, ATTRIBUTE_BATCH_SIZE)) {
            log.info("Ingesting next batch of attributes...");
            writeAttributeNodes(batch);
        }
        log.info("Successfully ingested {} attributeNodes", attributeNodes.size());

        //collect and write FDOs in batches
        var fdoNodes = collectFdoNodes(fdoPids, records);
        log.info("Ingesting {} FDOs", fdoPids.size());
        for (var batch : batches(fdoNodes, BATCH_SIZE)) {
            log.info("Ingesting next batch of FDOs...");
            writeFdos(batch);
        }
        log.info("Successfully ingested {} FDOs", fdoPids.size());

        //link the values to the values they point at, e.g., ORCiDs to their organizations
        writeValueLinks(enrichment);

        //remove attributes that were part of a previous version of an FDO, but are no longer. This has to happen after
        //all FDO batches are written, as the attributes of one FDO may be spread over multiple batches.
        var fdoAttributeHashes = collectFdoAttributeHashes(fdoPids, records);
        for (var batch : batches(fdoAttributeHashes, BATCH_SIZE)) {
            removeStaleAttributes(batch);
        }
    }

    /**
     * Prepare the graph contents for all info types. The function will go through all PIDs and though all attributes
     * per PID and extract the info type as well as the enrichment information. Both are put into a map of which the
     * hash is the info type and the value are the graph contents, i.e., into_type and enriched_info_type.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param records The map of FDO record where the FDO PID is the hash.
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
                        "pid", attrInfoType,
                        "enrichment_map", enrichment.infoType(attrInfoType).toMap()));
            }
        }
        return new ArrayList<>(infoTypeNodes.values());
    }

    /**
     * Write all info type nodes to the graph. The provided list of nodes comes from distinctInfoTypes and be
     * directly used. The model looks as follows:
     *
     * infoTypeNode:InfoType {pid, ...enrichment_map)
     *
     * @param infoTypeMaps A list of maps containing the info type pid and the enrichment information
     *                     in field with enriched_info_type.
     */
    public void writeInfoTypeNodes(List<Map<String, Object>> infoTypeMaps) {
        graph.write("""
                UNWIND $infoTypeMaps AS infoTypeMap //for all infoTypeMaps
                MERGE (infoTypeNode:InfoType { pid: infoTypeMap.pid }) //find or create InfoType node with pid property
                SET infoTypeNode += infoTypeMap.enrichment_map //add enriched information to node
                """, Map.of("infoTypeMaps", infoTypeMaps));
    }

    /**
     * Collect information for attribute nodes. The method will traverse all FDOs and their records and will obtain
     * available enrichment information for each attribute values. Based in this, it will create a map of nodes
     * containing the attribute hash, the info type, the value, and the enrichment contents.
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
                //
                attributeNodes.computeIfAbsent(attr.hash(), hash -> {
                    Props enriched = enrichment.value(attr.value());
                    if (enriched.isEmpty()) {
                        //no enrichment found, use naive enrichment
                        enriched = literalProps(enrichment.infoType(attr.infoType()), attr.value());
                    }
                    return Map.of(
                            "hash", hash,
                            "info_type", attr.infoType(),
                            "raw_value", attr.value(),
                            "enrichment_map", enriched.toMap());
                });
            }
        }
        return new ArrayList<>(attributeNodes.values());
    }

    /**
     * Write the attribute nodes to the graph. The model is as follows:
     *
     * node:Attribute(hash:attributeNode.hash, parent:attributeNode.parent) - :TYPE -> node:InfoType(pid:attributeNode.info_type)
     * node:Attribute - :VALUE -> node:Value(raw_value:attributeNode.raw_value + attributeNode.enriched_values)
     *
     * Afterward, attribute nodes in the graph, that no longer appear for the parent FDO, are removed, as well as value nodes.
     *
     * @param attributeMaps Map contents, i.e., all properties of all attribute nodes to add.
     */
    private void writeAttributeNodes(List<Map<String, Object>> attributeMaps) {
        graph.write("""
                UNWIND $attributeMaps AS attributeMap //go over all maps
                MERGE (attributeNode:Attribute { hash: attributeMap.hash}) //find or create attribute node with hash and parent
                WITH attributeMap, attributeNode //pass attributeMap and attribute (test if needed)
                MATCH (infoTypeNode:InfoType { pid: attributeMap.info_type }) //obtain InfoType node (this will stop here if node is missing)
                MERGE (attributeNode) -[:HAS_TYPE]-> (infoTypeNode) //link attribute and infoTypeNode nodes via :TYPE
                
                MERGE (attributeValueNode:Value { raw_value: attributeMap.raw_value }) //find or create attribute value node and assign property term
                SET attributeValueNode += attributeMap.enrichment_map //assign enriched properties to value node
                MERGE (attributeNode) -[:HAS_VALUE]-> (attributeValueNode) //link attribute and value nodes via :HAS_VALUE
                """, Map.of("attributeMaps", attributeMaps));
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
     * Prepare the graph contents for all FDOs. The method will go through all PIDs and though all attributes
     * per PID and will for each pair create a map of fdo and attribute hash. All maps are then returned as list. There
     * is no further content added, as types and attributes are ingested separately before, such that additional
     * enrichment information is already in the graph.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param records The map of FDO records where the FDO pid is the key.
     *
     * @return A list containing a map of fdo PID and attribute hash for each attribute.
     */
    private List<Map<String, Object>> collectFdoNodes(List<String> fdoPids, Map<String, List<Attr>> records){
        var fdoNodes = new ArrayList<Map<String, Object>>();
        for (String fdoPid : fdoPids) {
            List<Attr> fdoAttributes = records.get(fdoPid);
            for (Attr fdoAttribute : fdoAttributes) {
                fdoNodes.add(Map.of("pid", fdoPid, "attributeHash", fdoAttribute.hash()));
            }
        }
        return fdoNodes;
    }

    /**
     * Write all FDOs to the collected map. The method takes all pid-attribute_hash tuples as flat list and writes them
     * sequentially. Links between an already written FDO and additional attributes are established automatically. FDO
     * nodes have two types: Value and FDO. The model is as follows:
     *
     * node:Value:FDO(pid:fdoMap.pid) - :HAS_ATTR -> node:Attribute(hash:attributeHash)
     *
     * @param fdoMaps A list of FDO property maps containing the FDO pid and the attribute hash.
     */
    public void writeFdos(List<Map<String, Object>> fdoMaps) {
        graph.write("""
                UNWIND $fdoMaps AS fdoMap //for all maps
                MERGE (fdo:Value { raw_value: fdoMap.pid }) // find or create Value node with raw_value attribute
                SET fdo.pid = fdoMap.pid //set pid property in addition for FDOs
                SET fdo:FDO //add FDO label to node additionally
                WITH fdoMap, fdo //use fdoMap and fdo node afterwards
                MATCH (attribute:Attribute { hash: fdoMap.attributeHash }) //find Attribute node for node's attribute value
                MERGE (fdo) -[:HAS_ATTR]-> (attribute) //link fdo node and attribute node via :HAS_ATTR
                """, Map.of("fdoMaps", fdoMaps));
    }

    /**
     * Collect the complete set of current attribute hashes per FDO. In contrast to collectFdoNodes, there is one entry
     * per FDO, as stale attribute detection needs to know the entire record of an FDO at once.
     *
     * @param fdoPids The list of FDO PIDs.
     * @param records The map of FDO records where the FDO pid is the key.
     *
     * @return A list containing a map of fdo PID and the list of distinct attribute hashes for each FDO.
     */
    public static List<Map<String, Object>> collectFdoAttributeHashes(
            List<String> fdoPids, Map<String, List<Attr>> records) {
        var fdoAttributeHashes = new ArrayList<Map<String, Object>>();
        for (String fdoPid : fdoPids) {
            var hashes = new LinkedHashSet<String>();
            for (Attr attr : records.get(fdoPid)) {
                hashes.add(attr.hash());
            }
            fdoAttributeHashes.add(Map.of("pid", fdoPid, "hashes", new ArrayList<>(hashes)));
        }
        return fdoAttributeHashes;
    }

    /**
     * Remove attributes that are no longer part of an updated FDO. Attributes are shared between FDOs, as they are
     * identified by the hash of info type and value only. Therefore, the procedure is as follows:
     *
     * 1. The :HAS_ATTR link between the FDO and each attribute not contained in the current hash list is removed.
     * 2. Attributes that are not linked from any FDO anymore are deleted together with their links, i.e., the :HAS_TYPE
     *    link, which leaves the InfoType node untouched.
     * 3. Value nodes only used by deleted attributes are deleted, too. Value nodes that are an FDO or are still used
     *    elsewhere, e.g., by other attributes or as mapping author, are kept. The same goes for the values they link
     *    to, see {@link #DELETE_UNUSED_VALUES}.
     *
     * InfoType and Mapping nodes are never touched. Attributes still used by another FDO are kept.
     *
     * @param fdoMaps A list of maps containing the FDO pid and the list of all current attribute hashes (hashes).
     */
    public void removeStaleAttributes(List<Map<String, Object>> fdoMaps) {
        var summary = graph.write("""
                UNWIND $fdoMaps AS fdoMap //for all FDOs
                MATCH (fdo:Value { raw_value: fdoMap.pid }) -[link:HAS_ATTR]-> (attribute:Attribute) //find all attributes currently linked
                WHERE NOT attribute.hash IN fdoMap.hashes //that are not part of the updated FDO
                DELETE link //unlink from FDO
                WITH collect(DISTINCT attribute) AS candidates //aggregate to make sure all links are gone before continuing
                UNWIND candidates AS attribute
                WITH attribute WHERE NOT EXISTS { () -[:HAS_ATTR]-> (attribute) } //continue only for attributes no other FDO uses
                OPTIONAL MATCH (attribute) -[:HAS_VALUE]-> (valueNode:Value) //remember value node before deleting the attribute
                DETACH DELETE attribute //deletes also the :HAS_TYPE and :HAS_VALUE links, but not the nodes behind
                WITH collect(DISTINCT valueNode) AS candidates //aggregate to make sure all attributes are gone before continuing
                """ + DELETE_UNUSED_VALUES, Map.of("fdoMaps", fdoMaps));
        var counters = summary.counters();
        if (counters.nodesDeleted() > 0 || counters.relationshipsDeleted() > 0) {
            log.info("Removed {} stale nodes and {} stale relationships", counters.nodesDeleted(),
                    counters.relationshipsDeleted());
        }
    }

    /**
     * Cypher tail that deletes the values that nobody uses anymore. It expects a list of candidates, the
     * values that may have lost their use, and looks at them and at all values they link to, directly or not.
     *
     * A value is in use if it is an FDO, an attribute value, or a mapping author, or if it can be reached by links
     * from such a value. Only values on that path are in use, so a value that only links to others does not keep
     * them alive, and neither does a circle of values only linking to each other. A reference count would not delete
     * the latter. The relationship types do not matter, as only :Value nodes are on the path, which excludes the
     * :HAS_ATTR relationship from an FDO to its attributes.
     */
    private static final String DELETE_UNUSED_VALUES = """
            UNWIND candidates AS candidate
            MATCH (candidate) (()-[]->(:Value))* (suspect:Value) //the candidate itself and all values linked from it
            WITH collect(DISTINCT suspect) AS suspects //aggregate to make sure all suspects are known before deleting
            UNWIND suspects AS suspect
            WITH suspect WHERE NOT suspect:FDO //the value is not an FDO
                AND NOT EXISTS { (:Attribute) -[:HAS_VALUE]-> (suspect) } //nor an attribute value
                AND NOT EXISTS { (:Mapping) -[:HAS_AUTHOR]-> (suspect) } //nor a mapping author
                AND NOT EXISTS { //and no such value links to it, directly or via other values (walked backwards from it)
                    (suspect) (()<-[]-(:Value))+ (root:Value)
                    WHERE root:FDO OR EXISTS { (:Attribute) -[:HAS_VALUE]-> (root) } OR EXISTS { (:Mapping) -[:HAS_AUTHOR]-> (root) }
                }
            WITH collect(suspect) AS unused //aggregate to make sure all are judged before the first one is deleted
            FOREACH (value IN unused | DETACH DELETE value)
            """;

    /**
     * Write the links between values, e.g., an ORCiD and the organization it is affiliated with, to the graph. The
     * model is as follows:
     *
     * node:Value(raw_value:source) - :{relation} -> node:Value(raw_value:target + enriched props)
     *
     * The target values are created if they do not exist, which is the only way for a value to enter the graph without
     * being attribute value or mapping author. Their relation to the source is merged, so repeating this changes nothing.
     * Circular links are harmless: the nodes are identified by their raw value, so a link back leads to the existing
     * node.
     *
     * Links that a source had before, but no longer has, are removed, and so are the values that nothing uses
     * anymore because of that. Only the sources named in the enrichment are looked at, and a source with an empty
     * list of links loses all of them.
     *
     * @param enrichment The enrichment holding the links and the props of the values they point at.
     */
    public void writeValueLinks(Enrichment enrichment) {
        var nodes = new LinkedHashMap<String, Map<String, Object>>();
        var edges = new LinkedHashSet<Map<String, Object>>();
        var sources = new ArrayList<Map<String, Object>>();
        //walk though all source-links entries in the provided enrichment
        enrichment.links().forEach((source, links) -> {
            var current = new ArrayList<Map<String, Object>>();
            //walk through all links of a certain source, e.g., a single ORCiD URL
            for (Link link : links) {
                //collect nodes and edged including their relation type for this link
                nodes.computeIfAbsent(link.target(), target -> Map.of(
                        "raw_value", target, "props", enrichment.value(target).toMap()));
                var edge = Map.<String, Object>of("source", source, "relation", link.relation(), "target", link.target());
                edges.add(edge);
                current.add(Map.of("relation", link.relation(), "target", link.target()));
            }
            //remember current links from source to remove orphaned links at the end
            sources.add(Map.of("source", source, "links", current));
        });
        if (sources.isEmpty()) {
            //no links at all in this enrichment, just return
            return;
        }
        log.info("Ingesting {} links to {} values", edges.size(), nodes.size());
        for (var batch : batches(new ArrayList<>(nodes.values()), ATTRIBUTE_BATCH_SIZE)) {
            graph.write("""
                    UNWIND $nodes AS node
                    MERGE (value:Value { raw_value: node.raw_value }) //find or create the linked value
                    SET value += node.props //assign enriched properties
                    """, Map.of("nodes", batch));
        }
        //all nodes are there before the first link is written, so the order of the links does not matter
        for (var batch : batches(new ArrayList<>(edges), ATTRIBUTE_BATCH_SIZE)) {
            graph.write("""
                    UNWIND $edges AS edge
                    MATCH (source:Value { raw_value: edge.source })
                    MATCH (target:Value { raw_value: edge.target })
                    MERGE (source) -[:$(edge.relation)]-> (target)
                    """, Map.of("edges", batch));
        }
        //remove what is no longer linked, after the links are written, so values that are still used stay
        for (var batch : batches(sources, BATCH_SIZE)) {
            var summary = graph.write("""
                    UNWIND $sources AS entry
                    MATCH (source:Value { raw_value: entry.source }) -[stale]-> (target:Value) //all links of the source
                    WHERE NOT any(link IN entry.links WHERE link.relation = type(stale) AND link.target = target.raw_value)
                    DELETE stale //that are not among the current ones
                    WITH collect(DISTINCT target) AS candidates //aggregate to make sure all links are gone before continuing
                    """ + DELETE_UNUSED_VALUES, Map.of("sources", batch));
            var counters = summary.counters();
            if (counters.nodesDeleted() > 0 || counters.relationshipsDeleted() > 0) {
                log.info("Removed {} stale nodes and {} stale links", counters.nodesDeleted(),
                        counters.relationshipsDeleted());
            }
        }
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
            triple.put("author", Map.of("raw_value", mapping.author(), "props", enrichment.value(mapping.author()).toMap()));
            triple.put("mapping_date", mapping.mappingDate());
            triples.add(triple);
        }
        graph.write("""
                UNWIND $triples AS triple
                //find or create InfoType node for subject pid/iri
                MERGE (subject:InfoType  {
                        pid: CASE
                            WHEN triple.subject.pid IS NOT NULL THEN triple.subject.pid
                            ELSE triple.subject.iri
                        END
                })
                SET subject:$(triple.subject.label), subject += triple.subject.props //add additional props to object, e.g., namespace and prefix (see below)
                //find or create IntoType node for object pid/iri
                MERGE (object:InfoType {
                        pid: CASE
                            WHEN triple.object.pid IS NOT NULL THEN triple.object.pid
                            ELSE triple.object.iri
                        END
                })
                SET object:$(triple.object.label), object += triple.object.props //add additional props to object, e.g., namespace and prefix (see below)
                MERGE (subject) <-[:HAS_SUBJECT]- (mapping:Mapping { predicate: triple.predicate })
                -[:HAS_OBJECT]-> (object) //link subject and object via mapping, the predicate is part of the identity so it is already included here
                ON CREATE SET //set additional properties which are not part of the identity afterward
                    mapping.mapping_justification = triple.mapping_justification,
                    mapping.mapping_date = triple.mapping_date
                MERGE (author:Value {raw_value: triple.author.raw_value}) //find or create author node
                ON CREATE SET author += triple.author.props //add additional props to author (actually already done before already if author existed)
                MERGE (mapping) -[:HAS_AUTHOR]-> (author)
                """, Map.of("triples", triples));
        //the authors are written now, so they can be linked
        writeValueLinks(enrichment);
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
            // for handles, keep only the InfoType label and use the existing enrichment (actually already added with the InfoType node)
            return Map.of("label", "InfoType", "pid", curie.name(),
                    "props", enrichment.infoType(curie.name()).toMap());
        }
        // for other mapping ends, add Property label and build custom enrichment from prefix and namespace, as there is nothing, yet.
        return Map.of("label", "Property", "iri", curie.curie(),
                "props", Map.of("prefix", curie.prefix(), "namespace", curie.namespace()));
    }

    /**
     * Create direct and transitive subsumption, i.e., broader matches subsume narrower matches, for mappings and
     * types.
     */
    private void calculateSubsumes() {
        var direct = graph.write("""
                MATCH (subject)<-[:HAS_SUBJECT]-(mapping:Mapping)-[:HAS_OBJECT]->(object)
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
