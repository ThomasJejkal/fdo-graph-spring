package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Looks at one info type: its mappings, and the values FDOs give it. */
@RestController
@RequestMapping("/info-types")
public class InfoTypeController {

    private final InfoTypeService infoTypes;

    public InfoTypeController(InfoTypeService infoTypes) {
        this.infoTypes = infoTypes;
    }

    @GetMapping("/mappings")
    public List<MappingRow> mappings(@RequestParam String term) {
        return infoTypes.inspectMappings(term);
    }

    @GetMapping("/values")
    public List<ValueRow> values(
            @RequestParam String value,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return infoTypes.inspectValues(value, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }
}