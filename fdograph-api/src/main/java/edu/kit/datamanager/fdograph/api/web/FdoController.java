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
            @RequestBody FilterRequest request, @RequestParam(defaultValue = Limits.DEFAULT) long limit) {
        for (Filter filter : request.filters()) {
            if (filter.values() == null || filter.values().isEmpty()) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "a filter needs at least one value");
            }
        }
        return filters.filterFdos(request.filters(), Limits.check(limit));
    }

    /**
     * The FDOs pointing at a term, optionally only through one info type. The term is a query
     * parameter, as a PID contains a slash.
     */
    @GetMapping("/backlinks")
    public List<String> backlinks(
            @RequestParam String term,
            @RequestParam(required = false) String infoType,
            @RequestParam(defaultValue = Limits.DEFAULT) long limit) {
        return filters.backlinks(infoType, term, Limits.check(limit));
    }
}