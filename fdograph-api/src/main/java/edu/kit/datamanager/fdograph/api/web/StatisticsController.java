package edu.kit.datamanager.fdograph.api.web;

import edu.kit.datamanager.fdograph.core.model.Results.Overview;
import edu.kit.datamanager.fdograph.core.query.StatisticsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What the graph holds as a whole. */
@RestController
@RequestMapping("/statistics")
public class StatisticsController {

    private final StatisticsService statistics;

    public StatisticsController(StatisticsService statistics) {
        this.statistics = statistics;
    }

    /** Counts of everything in the graph, a few minutes old at most, see {@code computedAt}. */
    @GetMapping("/overview")
    public Overview overview() {
        return statistics.overview();
    }
}
