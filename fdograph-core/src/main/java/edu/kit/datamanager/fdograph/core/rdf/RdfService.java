package edu.kit.datamanager.fdograph.core.rdf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.FdoGraphProperties;
import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Results.Triple;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.springframework.stereotype.Service;

/** Maps FDOs into RDF through the predicates the graph's info types are mapped to. */
@Service
public class RdfService {

    public static final String HANDLE_NS = "https://hdl.handle.net/";

    private final Neo4jGraph graph;
    private final Map<String, String> valueNamespaces;

    public RdfService(Neo4jGraph graph, FdoGraphProperties properties) {
        this.graph = graph;
        this.valueNamespaces = properties.rdfNamespaces();
    }

    /**
     * The triples of the FDOs, each with the predicate subsuming the attribute's info type. An
     * object is a link only if it is an FDO itself, else the plain term.
     */
    public List<Triple> exportTriples(List<String> pids) {
        var rows = graph.query("""
                UNWIND $pids AS pid
                // seek the indexed :Value namespace, :FDO only refines it
                MATCH (fdo:Value:FDO { raw_value: pid }) -[:HAS_ATTR]-> (attr:Attribute) -[:HAS_VALUE]-> (value)
                MATCH (predicate:Property) -[:SUBSUMES]-> (:InfoType) <-[:HAS_TYPE]- (attr)
                RETURN fdo.raw_value AS subject, predicate.pid AS predicate, value.raw_value AS object,
                       value:FDO AS linked
                """, Map.of("pids", pids));
        var triples = new ArrayList<Triple>(rows.size());
        for (var row : rows) {
            boolean linked = (Boolean) row.get("linked");
            String object = (String) row.get("object");
            triples.add(new Triple(
                    HANDLE_NS + row.get("subject"),
                    (String) row.get("predicate"),
                    linked ? HANDLE_NS + object : object));
        }
        return triples;
    }

    /** The curie expansions the predicates carry, keyed by prefix. */
    public Map<String, String> predicateNamespaces() {
        var namespaces = new LinkedHashMap<String, String>();
        for (var row : graph.query("""
                MATCH (predicate:Property)
                RETURN DISTINCT predicate.prefix AS prefix, predicate.namespace AS namespace
                """)) {
            namespaces.put((String) row.get("prefix"), (String) row.get("namespace"));
        }
        return namespaces;
    }

    /** The RDF model of the FDOs, whichever syntax the caller then writes it in. */
    public Model exportModel(List<String> pids) {
        var triples = exportTriples(pids);
        var predicateNamespaces = predicateNamespaces();
        var model = ModelFactory.createDefaultModel();
        for (Triple triple : triples) {
            int colon = triple.predicate().indexOf(':');
            String namespace = predicateNamespaces.get(triple.predicate().substring(0, colon));
            var predicate = model.createProperty(namespace + triple.predicate().substring(colon + 1));
            model.add(model.createResource(triple.subject()), predicate, toObject(model, triple.object()));
        }
        bindUsedPrefixes(model, predicateNamespaces);
        return model;
    }

    /** Urls are the only IRIs among the values, expanded handles included. */
    private static RDFNode toObject(Model model, String value) {
        return value.startsWith("http://") || value.startsWith("https://")
                ? model.createResource(value)
                : model.createLiteral(value);
    }

    /** Only prefixes something is written under, as a prefix nothing uses is mere noise. */
    private void bindUsedPrefixes(Model model, Map<String, String> predicateNamespaces) {
        var used = new ArrayList<String>();
        model.listStatements().forEachRemaining(statement -> {
            used.add(statement.getSubject().getURI());
            used.add(statement.getPredicate().getURI());
            if (statement.getObject().isURIResource()) {
                used.add(statement.getObject().asResource().getURI());
            }
        });
        var namespaces = new LinkedHashMap<String, String>(valueNamespaces);
        namespaces.putAll(predicateNamespaces);
        namespaces.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .filter(ns -> used.stream().anyMatch(iri -> iri != null && iri.startsWith(ns.getValue())))
                .forEach(ns -> model.setNsPrefix(ns.getKey(), ns.getValue()));
    }
}
