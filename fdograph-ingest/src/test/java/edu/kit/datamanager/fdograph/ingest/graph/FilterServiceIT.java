package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.CONTACT;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ELEMENTAL_ANALYSIS;
import static edu.kit.datamanager.fdograph.testing.Fixtures.INDENO_THIOPHENE;
import static edu.kit.datamanager.fdograph.testing.Fixtures.LICENSE_URL;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NAME;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_METHOD;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_SPECTROSCOPY;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_TERM;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static edu.kit.datamanager.fdograph.testing.Fixtures.RESOURCE_TYPE;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.query.FilterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Neo4jTest
class FilterServiceIT {

    private static final List<String> ALL_FDOS = List.of(ELEMENTAL_ANALYSIS, INDENO_THIOPHENE, NMR_SPECTROSCOPY);
    private static final List<String> DATASETS = List.of(ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY);

    private static final String CC_BY_SA = "https://spdx.org/licenses/CC-BY-SA-4.0.json";
    private static final String AGPL = "https://spdx.org/licenses/AGPL-3.0.json";
    private static final String EA_METHOD = "http://purl.obolibrary.org/obo/CHMO_0001075";
    private static final String EA_ORCID = "https://orcid.org/0000-0002-9647-8839";
    private static final String IT_ORCID = "https://orcid.org/0000-0003-2017-4414";
    private static final String HAS_METADATA = "21.T11148/d0773859091aeb451528";
    private static final String HAD_PRIMARY_SOURCE = "21.T11148/a753134738da82809fc1";
    private static final String PRIMARY_SOURCE = "21.T11981/935ad20c-e8f7-485d-8987-b4f22431ff4b";

    @Autowired
    FilterService service;

    private List<String> filter(Filter... filters) {
        return service.filterFdos(List.of(filters), 0, 25);
    }

    private static Filter f(String infoType, String... values) {
        return new Filter(infoType, List.of(values));
    }

    @Test
    void allFdos() {
        assertThat(service.allFdos(0, 25)).containsExactlyInAnyOrderElementsOf(ALL_FDOS);
    }

    @Test
    void single() {
        assertThat(filter(f(RESOURCE_TYPE, "Dataset"))).containsExactlyInAnyOrderElementsOf(DATASETS);
        assertThat(filter(f(RESOURCE_TYPE, "Collection"))).isEmpty();
        // `Dataset` is a value in the graph, but never one of `name`
        assertThat(filter(f(NAME, "Dataset"))).isEmpty();
    }

    @Test
    void valuesMatchBySubstringAndIgnoreCase() {
        // the filter value only has to be contained in the stored value, in any case
        assertThat(filter(f(RESOURCE_TYPE, "data"))).containsExactlyInAnyOrderElementsOf(DATASETS);
        assertThat(filter(f(RESOURCE_TYPE, "TASE"))).containsExactlyInAnyOrderElementsOf(DATASETS);
        assertThat(filter(f(RESOURCE_TYPE, "tud"))).containsExactly(INDENO_THIOPHENE);
        // ... but not the other way round: the stored value must contain the filter value, not the reverse
        assertThat(filter(f(RESOURCE_TYPE, "Datasets"))).isEmpty();
        // the info type is still exact, so a substring in another info type's values does not leak in
        assertThat(filter(f(NAME, "data"))).isEmpty();
        // substring matching applies to each of several alternatives
        assertThat(filter(f(RESOURCE_TYPE, "tud", "data"))).containsExactlyInAnyOrderElementsOf(ALL_FDOS);
    }

    @Test
    void andUnmatched() {
        // the second filter matches nothing, which has to empty the whole search
        assertThat(filter(f(CONTACT, ORCID), f(RESOURCE_TYPE, "Collection"))).isEmpty();
    }

    @Test
    void orValues() {
        // the two licenses between them cover all three FDOs
        assertThat(filter(f(LICENSE_URL, CC_BY_SA, AGPL))).containsExactlyInAnyOrderElementsOf(ALL_FDOS);
        // only one of these two alternatives exists in the graph
        assertThat(filter(f(RESOURCE_TYPE, "Study", "Collection"))).containsExactly(INDENO_THIOPHENE);
    }

    @Test
    void andFilters() {
        // both Datasets carry an NMR_Method, the Study carries none
        assertThat(filter(f(RESOURCE_TYPE, "Dataset"), f(NMR_METHOD, NMR_TERM, EA_METHOD)))
                .containsExactlyInAnyOrderElementsOf(DATASETS);
        // resourceType is single-valued, so no FDO can satisfy both filters
        assertThat(filter(f(RESOURCE_TYPE, "Dataset"), f(RESOURCE_TYPE, "Study"))).isEmpty();
    }

    @Test
    void andRepeatedInfoType() {
        // `contact` is multi-valued: one FDO holds both ORCIDs, so both filters hold
        assertThat(filter(f(CONTACT, ORCID), f(CONTACT, EA_ORCID))).containsExactly(ELEMENTAL_ANALYSIS);
        // these two ORCIDs never meet on the same FDO
        assertThat(filter(f(CONTACT, ORCID), f(CONTACT, IT_ORCID))).isEmpty();
    }

    @Test
    void matchingSeveralValuesFindsTheFdoOnce() {
        assertThat(filter(f(CONTACT, ORCID, EA_ORCID))).containsExactly(ELEMENTAL_ANALYSIS);
    }

    @Test
    void anyInfoType() {
        // `Dataset` is a resourceType here, but the filter never says so
        assertThat(filter(f(null, "Dataset"))).containsExactlyInAnyOrderElementsOf(DATASETS);
    }

    @Test
    void noFilters() {
        assertThat(filter()).containsExactlyInAnyOrderElementsOf(ALL_FDOS);
    }

    @Test
    void limit() {
        assertThat(service.filterFdos(List.of(), 0, 2)).hasSize(2);
        //there are 3 FDOs, so only one is left when skipping 2
        assertThat(service.filterFdos(List.of(), 2, 2)).hasSize(1);
        assertThat(service.filterFdos(List.of(f(RESOURCE_TYPE, "Dataset")), 0, 1)).hasSize(1);
    }

    @Test
    void byPredicate() {
        // no FDO carries the dateCreated handle, they all use the subsumed dateCreatedRfc3339
        assertThat(filter(f("schema:dateCreated", "2023-09-18T00:00:00"))).containsExactly(ELEMENTAL_ANALYSIS);
        // dateModified only narrow-matches its handle, so the predicate subsumes nothing
        assertThat(filter(f("schema:dateModified", "2023-09-18T00:00:00"))).isEmpty();
    }

    @Test
    void backlinks() {
        // the EA Dataset points at the NMR one through `hasMetadata`
        assertThat(service.backlinks(null, NMR_SPECTROSCOPY, 0,25)).containsExactly(ELEMENTAL_ANALYSIS);
        // the target of a backlink need not be an FDO itself
        assertThat(service.backlinks(null, PRIMARY_SOURCE, 0,25)).containsExactlyInAnyOrderElementsOf(ALL_FDOS);
        assertThat(service.backlinks(null, ELEMENTAL_ANALYSIS, 0,25)).isEmpty();
    }

    @Test
    void backlinksByInfoType() {
        assertThat(service.backlinks(HAS_METADATA, NMR_SPECTROSCOPY, 0, 25)).containsExactly(ELEMENTAL_ANALYSIS);
        // the link exists, but not under this info type
        assertThat(service.backlinks(HAD_PRIMARY_SOURCE, NMR_SPECTROSCOPY, 0,25)).isEmpty();
    }

    @Test
    void backlinksLimit() {
        assertThat(service.backlinks(null, PRIMARY_SOURCE, 0,2)).hasSize(2);
    }
}