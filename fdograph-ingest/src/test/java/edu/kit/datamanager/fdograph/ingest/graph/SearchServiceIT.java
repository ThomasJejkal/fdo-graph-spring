package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.ELEMENTAL_ANALYSIS;
import static edu.kit.datamanager.fdograph.testing.Fixtures.INDENO_THIOPHENE;
import static edu.kit.datamanager.fdograph.testing.Fixtures.LICENSE_URL;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_METHOD;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_SPECTROSCOPY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Results.FdoHit;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeHit;
import edu.kit.datamanager.fdograph.core.model.Results.Match;
import edu.kit.datamanager.fdograph.core.query.SearchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Neo4jTest
class SearchServiceIT {

    private static final String INDENO_NAME = "(4E)-4-indeno[2,1-b]thiophen-4-ylideneindeno[2,1-b]thiophene";

    @Autowired
    SearchService search;

    /** FDOs and their best match, without scores, which are lucene's to decide and not ours. */
    private static List<List<String>> matched(List<FdoHit> hits) {
        return hits.stream().map(hit -> List.of(hit.term(), hit.matches().getFirst().name())).toList();
    }

    private static List<List<String>> named(List<InfoTypeHit> hits) {
        return hits.stream().map(hit -> List.of(hit.term(), hit.name())).toList();
    }

    @Test
    void noMatch() {
        assertThat(search.searchFdos("chromatography", 0,25)).isEmpty();
    }

    @Test
    void byEnriched() {
        assertThat(matched(search.searchFdos("Heck", 0,25))).containsExactly(List.of(ELEMENTAL_ANALYSIS, "Joshua Heck"));
        // two values of the FDO match about equally, so which one is the best is up to lucene's statistics
        var hits = search.searchFdos("carbon NMR", 0,25);
        assertThat(hits).extracting(FdoHit::term).containsExactly(NMR_SPECTROSCOPY);
        assertThat(hits.getFirst().matches()).extracting(Match::name).containsExactlyInAnyOrder(
                "13C nuclear magnetic resonance spectroscopy", "13C nuclear magnetic resonance spectroscopy (13C NMR)");
    }

    @Test
    void byLiteral() {
        var hits = search.searchFdos("indeno", 0,25);

        assertThat(matched(hits)).containsExactly(List.of(INDENO_THIOPHENE, INDENO_NAME));
        assertThat(hits.getFirst().score()).isPositive();
    }

    @Test
    void nameIsOfTheMatch() {
        // the same FDO, matched on another of its values, reports that value instead
        assertThat(matched(search.searchFdos("analysis", 0,25)))
                .containsExactly(List.of(ELEMENTAL_ANALYSIS, "elemental analysis"));
    }

    @Test
    void combinesValues() {
        // words may match different values of one FDO, whose score is then the sum of both
        var hits = search.searchFdos("Heck analysis", 0,25);

        assertThat(hits).hasSize(1);
        var hit = hits.getFirst();
        assertThat(hit.term()).isEqualTo(ELEMENTAL_ANALYSIS);
        assertThat(hit.matches()).extracting(Match::name).contains("Joshua Heck", "elemental analysis");
        assertThat(hit.score()).isCloseTo(hit.matches().stream().mapToDouble(Match::score).sum(), within(1e-4));
    }

    @Test
    void fuzzy() {
        assertThat(search.searchFdos("indeon", 0,25)).isEmpty();
        assertThat(matched(search.searchFdos("indeon~1", 0,25))).containsExactly(List.of(INDENO_THIOPHENE, INDENO_NAME));
    }

    @Test
    void infoTypesNoMatch() {
        assertThat(search.searchInfoTypes("chromatography", 0,25)).isEmpty();
    }

    @Test
    void infoTypes() {
        assertThat(named(search.searchInfoTypes("license", 0,25))).containsExactly(List.of(LICENSE_URL, "licenseURL"));
        assertThat(named(search.searchInfoTypes("CHMO", 0,25))).containsExactly(List.of(NMR_METHOD, "NMR_Method"));
    }

    @Test
    void ranksByScore() {
        var hits = search.searchInfoTypes("date", 0,25);

        assertThat(hits).extracting(InfoTypeHit::score).isSortedAccordingTo(java.util.Comparator.reverseOrder());
        assertThat(hits).hasSize(3);
    }

    @Test
    void limitCapsTheResult() {
        assertThat(search.searchInfoTypes("date", 0,1)).hasSize(1);
    }
}