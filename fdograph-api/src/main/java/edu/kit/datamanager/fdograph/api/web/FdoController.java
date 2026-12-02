package edu.kit.datamanager.fdograph.api.web;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.query.FilterService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/fdos")
public class FdoController {

    /**
     * Every filter has to hold; a filter holds if the FDO carries any of its values, under its
     * info type or one the info type subsumes. A missing info type matches any.
     */
    public record FilterRequest(List<Filter> filters) {

        public FilterRequest {
            filters = filters == null ? List.of() : List.copyOf(filters);
        }
    }

    private final FilterService filters;

    public FdoController(FilterService filters) {
        this.filters = filters;
    }

    @PostMapping("/filter")
    public List<String> filter(
            @RequestBody FilterRequest request,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip) {
        for (Filter filter : request.filters()) {
            if (filter.values() == null || filter.values().isEmpty()) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "a filter needs at least one value");
            }
        }
        return filters.filterFdos(request.filters(), Limits.checkSkip(skip), Limits.checkLimit(limit));
    }

    /**
     * Return all FDOs linked to a specific attribute specified by info type and value. Internally, the filter
     * functionality is used with a single filter. Therefore, the same rules apply as for filtering, i.e., providing
     * no info type applied a wildcard query using only the value.
     */
    @GetMapping("/backlinks")
    public List<String> backlinks(
            @RequestParam String value,
            @RequestParam(required = false) String infoType,
            @RequestParam(defaultValue = Limits.DEFAULT_SKIP) long skip,
            @RequestParam(defaultValue = Limits.DEFAULT_LIMIT) long limit) {
        return filters.backlinks(infoType, value, Limits.checkSkip(skip), Limits.checkLimit(limit));
    }
}