package edu.kit.datamanager.fdograph.core.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.Facet;
import org.junit.jupiter.api.Test;

class FacetServiceTest {

    private static Map<String, Object> row(String type, String value, long n) {
        return Map.of("info_type", type, "info_type_name", type + "-name", "value", value, "n", n);
    }

    @Test
    void valuesAreListedMostCommonFirstPerInfoType() {
        var facets = FacetService.build(List.of(
                row("license", "MIT", 2), row("license", "CC0", 7), row("type", "Dataset", 6),
                row("type", "Study", 4)), 10);

        assertThat(facets).extracting(Facet::infoType).containsExactly("type", "license");
        var license = facets.get(1);
        assertThat(license.values()).extracting(v -> v.value()).containsExactly("CC0", "MIT");
        assertThat(license.fdoCount()).isEqualTo(9);
        assertThat(license.more()).isZero();
    }

    @Test
    void ATypeWithOneValueForEveryFdoIsLeftOut() {
        var facets = FacetService.build(List.of(row("kind", "Dataset", 10), row("license", "MIT", 4)), 10);

        assertThat(facets).extracting(Facet::infoType).containsExactly("license");
    }

    @Test
    void aSingleValueOfSomeFdosStaysAsItNarrowsDown() {
        assertThat(FacetService.build(List.of(row("license", "MIT", 9)), 10)).hasSize(1);
    }

    @Test
    void onlyTheMostCommonValuesAreListedAndTheRestCounted() {
        var rows = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < FacetService.VALUES_PER_FACET + 3; i++) {
            rows.add(row("method", "m%02d".formatted(i), 20 - i));
        }

        var facet = FacetService.build(rows, 1_000).getFirst();

        assertThat(facet.values()).hasSize(FacetService.VALUES_PER_FACET);
        assertThat(facet.values().getFirst().value()).isEqualTo("m00");
        assertThat(facet.more()).isEqualTo(3);
    }

    @Test
    void theFdosOfATypeNeverExceedTheSample() {
        // an FDO with two values is counted once per value in the rows
        var facet = FacetService.build(List.of(row("keyword", "a", 8), row("keyword", "b", 8)), 10).getFirst();

        assertThat(facet.fdoCount()).isEqualTo(10);
    }

    @Test
    void aFilterNeedsATypeAloneOrValues() {
        assertThat(new Filter("t", null).typeOnly()).isTrue();
        assertThat(new Filter("t", List.of()).typeOnly()).isTrue();
        assertThat(new Filter("t", List.of("v")).typeOnly()).isFalse();
        assertThat(new Filter(null, List.of()).typeOnly()).isFalse();
    }
}
