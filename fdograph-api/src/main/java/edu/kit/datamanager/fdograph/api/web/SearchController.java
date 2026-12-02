package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Results.FdoHit;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeHit;
import edu.kit.datamanager.fdograph.core.query.SearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/** Fulltext search over the enriched names and descriptions; q is a Lucene query. */
@RestController
@RequestMapping("/search")
public class SearchController {

    private final SearchService search;

    public SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping("/fdos")
    public List<FdoHit> fdos(@RequestParam String q,
                             @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
                             @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return search.searchFdos(Limits.text(q), Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    @GetMapping("/info-types")
    public List<InfoTypeHit> infoTypes(
            @RequestParam String q,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return search.searchInfoTypes(Limits.text(q), Limits.checkSkip(skip), Limits.checkLimit(limit));
    }
}