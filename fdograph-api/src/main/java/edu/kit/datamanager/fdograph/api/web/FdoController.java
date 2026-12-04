package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.Count;
import edu.kit.datamanager.fdograph.core.model.Results.Facets;
import edu.kit.datamanager.fdograph.core.model.Results.FdoSummary;
import edu.kit.datamanager.fdograph.core.model.Results.FdoValue;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import edu.kit.datamanager.fdograph.core.query.FacetService;
import edu.kit.datamanager.fdograph.core.query.FdoService;
import edu.kit.datamanager.fdograph.core.query.FilterService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/fdos")
public class FdoController {

    /** The most FDOs a summary is made of at once, as every one comes with all its attributes. */
    static final int MAX_SUMMARIES = 200;

    /**
     * Every filter has to hold; a filter holds if the FDO carries any of its values, under its
     * info type or one the info type subsumes. A missing info type matches any. A filter with an info type and
     * no values holds if the FDO has an attribute of the type, whatever its value.
     */
    public record FilterRequest(List<Filter> filters) {

        public FilterRequest {
            filters = filters == null ? List.of() : List.copyOf(filters);
        }
    }

    private final FilterService filters;
    private final FdoService fdos;
    private final FacetService facets;

    public FdoController(FilterService filters, FdoService fdos, FacetService facets) {
        this.filters = filters;
        this.fdos = fdos;
        this.facets = facets;
    }

    /**
     * The FDOs satisfying all filters, by PID. With {@code q}, a Lucene query, the FDOs are those the fulltext index
     * finds for it that satisfy the filters, the best match first.
     */
    @PostMapping("/filter")
    public List<String> filter(
            @RequestBody FilterRequest request,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip) {
        check(request);
        if (q != null) {
            return filters.searchFdos(Limits.text(q), request.filters(), Limits.checkSkip(skip), Limits.checkLimit(limit));
        }
        return filters.filterFdos(request.filters(), Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    /**
     * The number of FDOs a filter matches over all pages, up to a cap, which is told by {@code exact} being false.
     * Takes the same body and {@code q} as the filter itself.
     */
    @PostMapping("/filter/count")
    public Count count(@RequestBody FilterRequest request, @RequestParam(required = false) String q) {
        check(request);
        if (q != null) {
            return filters.countSearch(Limits.text(q), request.filters());
        }
        return filters.countFdos(request.filters());
    }

    /**
     * Return all FDOs linked to a specific attribute specified by info type and value. Internally, the filter
     * functionality is used with a single filter. Therefore, the same rules apply as for filtering, i.e., providing
     * no info type applied a wildcard query using only the value. The value has to be the one of the attribute.
     */
    @GetMapping("/backlinks")
    public List<String> backlinks(
            @RequestParam String value,
            @RequestParam(required = false) String infoType,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return filters.backlinks(infoType, value, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    /**
     * The FDOs with all their attributes and a title, in the order of the PIDs. PIDs the graph does not know are
     * left out. This is what a list of PIDs from a filter or a search needs to be shown as more than PIDs.
     */
    @GetMapping("/summary")
    public List<FdoSummary> summary(@RequestParam("pid") List<String> pids) {
        if (pids.size() > MAX_SUMMARIES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "at most " + MAX_SUMMARIES + " pids at once");
        }
        return fdos.summaries(pids);
    }

    /**
     * The FDOs with an attribute of an info type, one row per attribute with its value, e.g., all FDOs with a
     * {@code dateCreated} and the date. Types the info type subsumes count, too. {@code q} restricts the values.
     */
    @GetMapping("/by-info-type")
    public Page<FdoValue> byInfoType(
            @RequestParam String infoType,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return fdos.byInfoType(infoType, q, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    /**
     * What the FDOs of a filter, or of a fulltext search narrowed down by it, have to narrow down by: for info types
     * with few different values, the most common values and how many FDOs have them. It is counted for the first
     * 1,000 FDOs of the result only, which {@code complete} tells. Takes the same body and {@code q} as the filter.
     */
    @PostMapping("/facets")
    public Facets facets(@RequestBody FilterRequest request, @RequestParam(required = false) String q) {
        check(request);
        return facets.facets(q == null ? null : Limits.text(q), request.filters());
    }

    private static void check(FilterRequest request) {
        for (Filter filter : request.filters()) {
            if (filter.infoType() == null && filter.values().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "a filter needs at least one value, or an info type");
            }
        }
    }
}
