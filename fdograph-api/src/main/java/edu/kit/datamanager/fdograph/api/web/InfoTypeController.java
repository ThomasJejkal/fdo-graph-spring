package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeSummary;
import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.Neighborhood;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Looks at info types: all of them, one of them, its mappings, and the values FDOs give it. */
@RestController
@RequestMapping("/info-types")
public class InfoTypeController {

    private final InfoTypeService infoTypes;

    public InfoTypeController(InfoTypeService infoTypes) {
        this.infoTypes = infoTypes;
    }

    /**
     * All info types and mapping targets with their usage, e.g., to pick one from a list. {@code q} looks into PID,
     * names and description, {@code kind} is {@code info-type} or {@code property}, {@code mapped} and {@code used}
     * restrict to types that are, or are not, mapped or used by FDOs, and {@code sort} is {@code usage} (default),
     * {@code name} or {@code mappings}.
     */
    @GetMapping
    public Page<InfoTypeSummary> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) Boolean mapped,
            @RequestParam(required = false) Boolean used,
            @RequestParam(defaultValue = "usage") String sort,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        if (kind != null && !kind.equals(InfoTypeService.KIND_INFO_TYPE) && !kind.equals(InfoTypeService.KIND_PROPERTY)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "kind must be info-type or property");
        }
        return infoTypes.listInfoTypes(q, kind, mapped, used, sort(sort), Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    /** One info type with its usage. */
    @GetMapping("/detail")
    public InfoTypeSummary detail(@RequestParam String pid) {
        return infoTypes.inspectInfoType(pid)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown info type " + pid));
    }

    /**
     * The info types connected to one by mappings, up to {@code depth} mappings away, and the mappings between them,
     * as nodes and edges. At most 150 types are returned, which {@code truncated} tells.
     */
    @GetMapping("/neighborhood")
    public Neighborhood neighborhood(
            @RequestParam String pid,
            @RequestParam(defaultValue = "1") int depth) {
        if (depth < 1 || depth > InfoTypeService.MAX_DEPTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "depth must be between 1 and " + InfoTypeService.MAX_DEPTH);
        }
        return infoTypes.inspectNeighborhood(pid, depth)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "unknown info type " + pid));
    }

    @GetMapping("/mappings")
    public List<MappingRow> mappings(@RequestParam String term) {
        return infoTypes.inspectMappings(term);
    }

    /** The values of the info type with how many FDOs have them, the most used first. {@code q} restricts the values. */
    @GetMapping("/values")
    public List<ValueRow> values(
            @RequestParam String value,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return infoTypes.inspectValues(value, q, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    private static Sort sort(String sort) {
        try {
            return Sort.valueOf(sort.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sort must be usage, name or mappings");
        }
    }
}
