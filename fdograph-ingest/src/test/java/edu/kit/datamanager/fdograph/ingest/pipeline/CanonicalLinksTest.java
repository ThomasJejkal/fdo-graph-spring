package edu.kit.datamanager.fdograph.ingest.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Attr;
import org.junit.jupiter.api.Test;

class CanonicalLinksTest {

    private static final String UPPER = "21.11152/A296E244-2F53-4B49-BBAA-682E707DB375";
    private static final String LOWER = UPPER.toLowerCase();
    private static final String FDO = "21.11152/0289C6F3-9135-45B1-A50A-C018ED3BB946";

    @Test
    void aLinkIsSpelledAsTheListedPidWhateverItsCase() {
        var records = Map.of(
                FDO, List.of(new Attr("t/meta", LOWER), new Attr("t/name", "a name")),
                UPPER, List.of(new Attr("t/name", "the metadata")));

        var result = IngestService.canonicalLinks(List.of(FDO, UPPER), records);

        assertThat(result.get(FDO)).containsExactly(new Attr("t/meta", UPPER), new Attr("t/name", "a name"));
        assertThat(result.get(UPPER)).containsExactly(new Attr("t/name", "the metadata"));
    }

    @Test
    void aLinkThatIsListedAsItIsStays() {
        var records = Map.of(FDO, List.of(new Attr("t/meta", UPPER)));

        assertThat(IngestService.canonicalLinks(List.of(FDO, UPPER), records)).isEqualTo(records);
    }

    @Test
    void ofTwoPidsDifferingInCaseTheFirstWinsAndEachListedOneStays() {
        var records = Map.of(FDO, List.of(new Attr("t/a", UPPER), new Attr("t/b", LOWER), new Attr("t/c", "other")));

        var result = IngestService.canonicalLinks(List.of(FDO, UPPER, LOWER), records);

        // both spellings are listed, so neither is touched
        assertThat(result.get(FDO)).containsExactly(new Attr("t/a", UPPER), new Attr("t/b", LOWER), new Attr("t/c", "other"));
    }

    @Test
    void valuesThatAreNoFdoStayAsTheyAre() {
        var records = Map.of(FDO, List.of(new Attr("t/x", "Dataset"), new Attr("t/y", "21.11152/unknown")));

        assertThat(IngestService.canonicalLinks(List.of(FDO), records)).isEqualTo(records);
    }
}
