package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.query.FilterService;
import edu.kit.datamanager.fdograph.core.rdf.RdfService;
import org.apache.jena.rdf.model.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The FDOs as RDF, in the syntax the client asks for: Turtle by default, also RDF/XML, JSON-LD,
 * N-Triples, N-Quads, TriG and RDF/JSON, by Accept header or {@code ?format=}.
 */
@RestController
@RequestMapping("/fdos")
public class RdfController {

    private final RdfService rdf;
    private final FilterService filters;

    public RdfController(RdfService rdf, FilterService filters) {
        this.rdf = rdf;
        this.filters = filters;
    }

    /** Of the given PIDs, or if none are given, of the first {@code limit} FDOs. */
    @GetMapping(path = "/rdf", produces = {
        "text/turtle", "application/rdf+xml", "application/ld+json", "application/n-triples",
        "application/n-quads", "application/trig", "application/rdf+json"})
    public Model rdf(
            @RequestParam(name = "pid", required = false) List<String> pids,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        List<String> selected = pids == null || pids.isEmpty() ? filters.allFdos(Limits.checkSkip(skip), Limits.checkLimit(limit)) : pids;
        return rdf.exportModel(selected);
    }
}