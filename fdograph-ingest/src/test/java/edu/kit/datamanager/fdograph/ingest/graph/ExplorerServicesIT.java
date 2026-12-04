package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.AWI;
import static edu.kit.datamanager.fdograph.testing.Fixtures.AWI_AUTHOR;
import static edu.kit.datamanager.fdograph.testing.Fixtures.CONTACT;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ELEMENTAL_ANALYSIS;
import static edu.kit.datamanager.fdograph.testing.Fixtures.HELMHOLTZ;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_SPECTROSCOPY;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID;
import static edu.kit.datamanager.fdograph.testing.Fixtures.ORCID_AT_RWTH;
import static edu.kit.datamanager.fdograph.testing.Fixtures.RESOURCE_TYPE;
import static edu.kit.datamanager.fdograph.testing.Fixtures.RWTH;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.Entity;
import edu.kit.datamanager.fdograph.core.model.Results.FdoAttribute;
import edu.kit.datamanager.fdograph.core.model.Results.GraphEdge;
import edu.kit.datamanager.fdograph.core.model.Results.GraphNode;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeSummary;
import edu.kit.datamanager.fdograph.core.model.Results.RelationshipCount;
import edu.kit.datamanager.fdograph.core.query.EntityService;
import edu.kit.datamanager.fdograph.core.query.FacetService;
import edu.kit.datamanager.fdograph.core.query.FdoService;
import edu.kit.datamanager.fdograph.core.query.FilterService;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService.Sort;
import edu.kit.datamanager.fdograph.core.query.StatisticsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The queries behind the web UI, over the fixture graph of three FDOs. */
@Neo4jTest
class ExplorerServicesIT {

    private static final String DATE_CREATED = "21.T11148/29f92bd203dd3eaa5a1f";
    private static final String DATE_CREATED_RFC = "21.T11148/aafd5fb4c7222e2d950a";
    private static final String SCHEMA_DATE_CREATED = "schema:dateCreated";
    private static final String HAS_METADATA = "21.T11148/d0773859091aeb451528";
    private static final String HDO_HAS_METADATA = "hdo:HDO_00006069";

    @Autowired
    FilterService filters;
    @Autowired
    FdoService fdos;
    @Autowired
    FacetService facets;
    @Autowired
    InfoTypeService infoTypes;
    @Autowired
    EntityService entities;
    @Autowired
    StatisticsService statistics;

    @Test
    void exactFiltersMatchTheWholeValueOnly() {
        assertThat(filters.filterFdos(List.of(new Filter(RESOURCE_TYPE, List.of("Dataset"), true)), 0, 25))
                .containsExactlyInAnyOrder(ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY);
        assertThat(filters.filterFdos(List.of(new Filter(RESOURCE_TYPE, List.of("data"), true)), 0, 25)).isEmpty();
        assertThat(filters.filterFdos(List.of(new Filter(RESOURCE_TYPE, List.of("data"), false)), 0, 25))
                .containsExactlyInAnyOrder(ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY);
    }

    @Test
    void backlinksNeedTheWholeValue() {
        assertThat(filters.backlinks(null, NMR_SPECTROSCOPY, 0, 25)).containsExactly(ELEMENTAL_ANALYSIS);
        assertThat(filters.backlinks(null, NMR_SPECTROSCOPY.substring(0, 20), 0, 25)).isEmpty();
    }

    @Test
    void filtersAreCounted() {
        assertThat(filters.countFdos(List.of())).isEqualTo(new edu.kit.datamanager.fdograph.core.model.Results.Count(3, true));
        assertThat(filters.countFdos(List.of(new Filter(RESOURCE_TYPE, List.of("Dataset")))).count()).isEqualTo(2);
        assertThat(filters.countFdos(List.of(new Filter(RESOURCE_TYPE, List.of("Collection")))).count()).isZero();
        // a filter of two values for one FDO is still counted once
        assertThat(filters.countFdos(List.of(new Filter(CONTACT, List.of(ORCID, ORCID_AT_RWTH), true))).count())
                .isEqualTo(1);
    }

    @Test
    void aTextSearchIsNarrowedDownByFilters() {
        var datasets = List.of(new Filter(RESOURCE_TYPE, List.of("Dataset"), true));
        var collections = List.of(new Filter(RESOURCE_TYPE, List.of("Collection"), true));

        assertThat(filters.searchFdos("analysis", List.of(), 0, 25)).containsExactly(ELEMENTAL_ANALYSIS);
        assertThat(filters.searchFdos("analysis", datasets, 0, 25)).containsExactly(ELEMENTAL_ANALYSIS);
        assertThat(filters.searchFdos("analysis", collections, 0, 25)).isEmpty();
        assertThat(filters.searchFdos("chromatography", List.of(), 0, 25)).isEmpty();
        assertThat(filters.searchFdos("carbon NMR", datasets, 0, 25)).containsExactly(NMR_SPECTROSCOPY);

        assertThat(filters.countSearch("analysis", datasets))
                .isEqualTo(new edu.kit.datamanager.fdograph.core.model.Results.Count(1, true));
        assertThat(filters.countSearch("analysis", collections).count()).isZero();
        assertThat(filters.searchFdos("analysis", datasets, 1, 25)).isEmpty();
    }

    @Test
    void anInfoTypeAloneMatchesEveryFdoThatHasIt() {
        // all three FDOs have a resource type, and only some a method
        var withType = List.of(new Filter(RESOURCE_TYPE, List.of()));
        assertThat(filters.filterFdos(withType, 0, 25)).hasSize(3).isSorted();
        assertThat(filters.countFdos(withType).count()).isEqualTo(3);
        assertThat(filters.filterFdos(List.of(new Filter("21.T0/nosuchtype", List.of())), 0, 25)).isEmpty();

        // next to a value, the type is checked on the FDOs the value finds
        var datasetsWithType = List.of(new Filter(RESOURCE_TYPE, List.of("Dataset"), true), new Filter(CONTACT, List.of()));
        assertThat(filters.filterFdos(datasetsWithType, 0, 25)).containsExactlyInAnyOrder(ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY);
        var datasetsWithoutThatType = List.of(
                new Filter(RESOURCE_TYPE, List.of("Dataset"), true), new Filter("21.T0/nosuchtype", List.of()));
        assertThat(filters.filterFdos(datasetsWithoutThatType, 0, 25)).isEmpty();

        // two types alone, and narrowed down by a text
        assertThat(filters.countFdos(List.of(new Filter(RESOURCE_TYPE, List.of()), new Filter(CONTACT, List.of()))).count())
                .isPositive();
        assertThat(filters.searchFdos("analysis", withType, 0, 25)).containsExactly(ELEMENTAL_ANALYSIS);
    }

    @Test
    void facetsCountTheValuesOfTheFdosOfAResult() {
        var all = facets.facets(null, List.of());
        assertThat(all.sample()).isEqualTo(3);
        assertThat(all.complete()).isTrue();
        var resourceType = all.facets().stream().filter(f -> f.infoType().equals(RESOURCE_TYPE)).findFirst().orElseThrow();
        // Dataset, Dataset, Study
        assertThat(resourceType.values()).extracting(v -> v.value(), v -> v.count())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Dataset", 2L), org.assertj.core.groups.Tuple.tuple("Study", 1L));
        assertThat(resourceType.fdoCount()).isEqualTo(3);

        // the result decides what is counted, and what no longer narrows anything down is gone
        var datasets = facets.facets(null, List.of(new Filter(RESOURCE_TYPE, List.of("Dataset"), true)));
        assertThat(datasets.sample()).isEqualTo(2);
        assertThat(datasets.facets()).extracting(f -> f.infoType()).doesNotContain(RESOURCE_TYPE);

        assertThat(facets.facets("analysis", List.of()).sample()).isEqualTo(1);
        assertThat(facets.facets("chromatography", List.of()).facets()).isEmpty();
    }

    @Test
    void summariesTellHowManyFdosPointAtAnFdo() {
        var summaries = fdos.summaries(List.of(ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY));

        // the elemental analysis points at the NMR spectroscopy, and nothing points at the analysis
        assertThat(summaries).extracting(s -> s.pid(), s -> s.referencedBy())
                .containsExactly(org.assertj.core.groups.Tuple.tuple(ELEMENTAL_ANALYSIS, 0L),
                        org.assertj.core.groups.Tuple.tuple(NMR_SPECTROSCOPY, 1L));
    }

    @Test
    void pagesAreOrderedByPid() {
        var all = filters.allFdos(0, 25);
        assertThat(all).isSorted();
        assertThat(filters.allFdos(1, 1)).containsExactly(all.get(1));
        var datasets = filters.filterFdos(List.of(new Filter(RESOURCE_TYPE, List.of("Dataset"))), 0, 25);
        assertThat(datasets).isSorted();
    }

    @Test
    void summariesCarryAllAttributesAndATitle() {
        var summaries = fdos.summaries(List.of(NMR_SPECTROSCOPY, "no-such-fdo", ELEMENTAL_ANALYSIS, NMR_SPECTROSCOPY));

        // the order of the request is kept, unknown and repeated PIDs are dropped
        assertThat(summaries).extracting(summary -> summary.pid())
                .containsExactly(NMR_SPECTROSCOPY, ELEMENTAL_ANALYSIS);
        var elementalAnalysis = summaries.get(1);
        assertThat(elementalAnalysis.title()).isNotEqualTo(ELEMENTAL_ANALYSIS);
        assertThat(elementalAnalysis.attributes()).hasSizeGreaterThan(10);
        assertThat(elementalAnalysis.attributes()).filteredOn(attribute -> attribute.infoType().equals(HAS_METADATA))
                .extracting(FdoAttribute::value, FdoAttribute::fdo)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(NMR_SPECTROSCOPY, true));
    }

    @Test
    void fdosByInfoTypeIncludeSubsumedTypes() {
        // no FDO carries the dateCreated handle itself, the date of all three is of the narrower RFC 3339 type
        var page = fdos.byInfoType(DATE_CREATED, null, 0, 25);
        assertThat(page.total()).isEqualTo(3);
        assertThat(page.exact()).isTrue();
        assertThat(page.items()).extracting(row -> row.infoType()).containsOnly(DATE_CREATED_RFC);
        assertThat(page.items()).extracting(row -> row.value()).contains("2023-09-18T00:00:00");

        var searched = fdos.byInfoType(DATE_CREATED, "2023", 0, 25);
        assertThat(searched.items()).extracting(row -> row.pid()).containsExactly(ELEMENTAL_ANALYSIS);
        assertThat(fdos.byInfoType(DATE_CREATED, null, 2, 25).items()).hasSize(1);
    }

    @Test
    void infoTypesAreListedWithTheirUsage() {
        var all = infoTypes.listInfoTypes(null, null, null, null, Sort.USAGE, 0, 1000);
        assertThat(all.total()).isEqualTo(all.items().size());
        assertThat(all.items()).extracting(InfoTypeSummary::fdoCount).isSortedAccordingTo(java.util.Comparator.reverseOrder());

        var resourceType = infoTypes.inspectInfoType(RESOURCE_TYPE).orElseThrow();
        assertThat(resourceType.kind()).isEqualTo("info-type");
        assertThat(resourceType.fdoCount()).isEqualTo(3);
        // Dataset, Dataset, Study
        assertThat(resourceType.distinctValues()).isEqualTo(2);

        var properties = infoTypes.listInfoTypes(null, "property", null, null, Sort.NAME, 0, 1000);
        assertThat(properties.items()).extracting(InfoTypeSummary::pid).contains(SCHEMA_DATE_CREATED);
        assertThat(properties.items()).allMatch(property -> property.fdoCount() == 0);

        var mapped = infoTypes.listInfoTypes(null, "info-type", true, true, Sort.MAPPINGS, 0, 1000);
        assertThat(mapped.items()).extracting(InfoTypeSummary::pid).contains(HAS_METADATA);
        assertThat(mapped.items()).allMatch(type -> type.mappings() > 0 && type.fdoCount() > 0);

        assertThat(infoTypes.listInfoTypes("datecreated", null, null, null, Sort.NAME, 0, 25).items())
                .extracting(InfoTypeSummary::pid).contains(DATE_CREATED, SCHEMA_DATE_CREATED);
        assertThat(infoTypes.listInfoTypes(null, null, null, null, Sort.NAME, 1000, 25).items()).isEmpty();
        assertThat(infoTypes.inspectInfoType("nosuchtype")).isEmpty();
    }

    @Test
    void theNeighborhoodFollowsMappingsInBothDirections() {
        var depthOne = infoTypes.inspectNeighborhood(HAS_METADATA, 1).orElseThrow();
        assertThat(depthOne.truncated()).isFalse();
        assertThat(depthOne.nodes()).extracting(GraphNode::id).containsExactlyInAnyOrder(HAS_METADATA, HDO_HAS_METADATA);
        assertThat(depthOne.edges()).containsExactly(new GraphEdge(HAS_METADATA, HDO_HAS_METADATA, "skos:exactMatch"));
        assertThat(depthOne.nodes()).filteredOn(node -> node.id().equals(HDO_HAS_METADATA))
                .extracting(GraphNode::kind).containsExactly("property");

        // from the property, both dates are one mapping away, and the one used by FDOs has a weight
        var fromProperty = infoTypes.inspectNeighborhood(SCHEMA_DATE_CREATED, 1).orElseThrow();
        assertThat(fromProperty.nodes()).extracting(GraphNode::id)
                .contains(SCHEMA_DATE_CREATED, DATE_CREATED, DATE_CREATED_RFC);
        assertThat(fromProperty.edges()).allMatch(edge -> edge.target().equals(SCHEMA_DATE_CREATED));

        // the two dates meet at the property only, so each reaches the other at depth 2
        var depthTwo = infoTypes.inspectNeighborhood(DATE_CREATED, 2).orElseThrow();
        assertThat(depthTwo.nodes()).extracting(GraphNode::id).contains(DATE_CREATED_RFC);
        assertThat(infoTypes.inspectNeighborhood(DATE_CREATED, 1).orElseThrow().nodes())
                .extracting(GraphNode::id).doesNotContain(DATE_CREATED_RFC);

        assertThat(infoTypes.inspectNeighborhood("nosuchtype", 1)).isEmpty();
    }

    @Test
    void valuesCanBeSearched() {
        assertThat(infoTypes.inspectValues(RESOURCE_TYPE, "data", 0, 25)).extracting(row -> row.value())
                .containsExactly("Dataset");
        assertThat(infoTypes.inspectValues(RESOURCE_TYPE, "DATA", 0, 25)).hasSize(1);
        assertThat(infoTypes.inspectValues(RESOURCE_TYPE, "nothing", 0, 25)).isEmpty();
        assertThat(infoTypes.inspectValues(RESOURCE_TYPE, "  ", 0, 25)).hasSize(2);
        assertThat(infoTypes.inspectValues(RESOURCE_TYPE, null, 0, 25).getFirst().occurrences()).isEqualTo(2);
    }

    @Test
    void entitiesAreFoundByNameAndByIdentifier() {
        var byName = entities.search("Heck", "person", 0, 25);
        assertThat(byName).extracting(Entity::id).contains(ORCID);
        assertThat(byName).filteredOn(entity -> entity.id().equals(ORCID)).singleElement().satisfies(entity -> {
            assertThat(entity.kind()).isEqualTo("person");
            assertThat(entity.name()).isEqualTo("Joshua Heck");
            assertThat(entity.fdoCount()).isGreaterThanOrEqualTo(1);
        });
        // the identifier works with and without its URL
        assertThat(entities.search("0000-0001-8895-1289", null, 0, 25)).extracting(Entity::id).containsExactly(ORCID);
        assertThat(entities.search(ORCID, "person", 0, 25)).extracting(Entity::id).containsExactly(ORCID);
        // ... but not for the wrong kind, which falls back to searching the names
        assertThat(entities.search(ORCID, "organization", 0, 25)).extracting(Entity::id).doesNotContain(ORCID);
        assertThat(entities.search("rwth", "organization", 0, 25)).extracting(Entity::id).contains(RWTH);
        assertThat(entities.search("rwth", "person", 0, 25)).extracting(Entity::id).doesNotContain(RWTH);
    }

    @Test
    void anOrganizationCarriesThePeopleBelowIt() {
        var rwth = entities.inspect(RWTH).orElseThrow();
        assertThat(rwth.entity().kind()).isEqualTo("organization");
        assertThat(rwth.members()).extracting(Entity::id).contains(ORCID_AT_RWTH);
        // the FDO of the person is the one of the organization
        assertThat(rwth.entity().fdoCount()).isGreaterThanOrEqualTo(1);
        assertThat(rwth.entity().memberCount()).isGreaterThanOrEqualTo(1);
        assertThat(rwth.roles()).extracting(role -> role.infoType()).contains(CONTACT);

        // the Helmholtz Association has no FDO people of its own, but the author of AWI, which is part of it
        var helmholtz = entities.inspect(HELMHOLTZ).orElseThrow();
        assertThat(helmholtz.children()).extracting(Entity::id).containsExactly(AWI);
        assertThat(helmholtz.childCount()).isEqualTo(1);
        assertThat(helmholtz.members()).extracting(Entity::id).contains(AWI_AUTHOR);
        assertThat(helmholtz.parents()).isEmpty();

        var awi = entities.inspect(AWI).orElseThrow();
        assertThat(awi.parents()).extracting(Entity::id).containsExactly(HELMHOLTZ);

        var person = entities.inspect(ORCID_AT_RWTH).orElseThrow();
        assertThat(person.affiliations()).extracting(Entity::id).containsExactly(RWTH);
        assertThat(person.entity().memberCount()).isNull();

        assertThat(entities.inspect("https://orcid.org/0000-0000-0000-0000")).isEmpty();
    }

    @Test
    void theFdosOfAnEntityIncludeThoseOfItsPeople() {
        assertThat(entities.fdos(ORCID_AT_RWTH, null, 0, 25).items()).contains(ELEMENTAL_ANALYSIS);
        // an organization has no attribute of its own, its people's FDOs are its FDOs
        var rwth = entities.fdos(RWTH, null, 0, 25);
        assertThat(rwth.items()).contains(ELEMENTAL_ANALYSIS).isSorted();
        assertThat(rwth.total()).isEqualTo(rwth.items().size());
        assertThat(rwth.exact()).isTrue();
        assertThat(entities.fdos(RWTH, CONTACT, 0, 25).items()).contains(ELEMENTAL_ANALYSIS);
        assertThat(entities.fdos(RWTH, RESOURCE_TYPE, 0, 25).items()).isEmpty();
        assertThat(entities.fdos("https://ror.org/000000000", null, 0, 25).total()).isZero();
    }

    @Test
    void theOverviewCountsTheGraph() {
        var overview = statistics.overview();

        assertThat(overview.fdos()).isEqualTo(3);
        assertThat(overview.infoTypes()).isPositive();
        assertThat(overview.mappedInfoTypes()).isBetween(1L, overview.infoTypes());
        assertThat(overview.mappedTypeUses()).isBetween(1L, overview.typeUses());
        assertThat(overview.properties()).isPositive();
        assertThat(overview.mappings()).isPositive();
        assertThat(overview.attributes()).isPositive();
        // attributes are shared, so FDOs hold at least as many as there are different ones
        assertThat(overview.attributeLinks()).isGreaterThanOrEqualTo(overview.attributes());
        assertThat(overview.people()).isPositive();
        assertThat(overview.organizations()).isGreaterThanOrEqualTo(3);
        assertThat(overview.fdoReferences()).isPositive();
        assertThat(overview.relationships()).extracting(RelationshipCount::type)
                .contains("HAS_ATTR", "HAS_TYPE", "HAS_VALUE", "AFFILIATED_WITH", "HAS_PARENT");
        assertThat(overview.relationships()).extracting(RelationshipCount::count)
                .isSortedAccordingTo(java.util.Comparator.reverseOrder());
        assertThat(overview.topInfoTypes()).isNotEmpty().hasSizeLessThanOrEqualTo(8);
        assertThat(overview.topPeople()).extracting(Entity::id).contains(ORCID);
        assertThat(overview.topOrganizations()).extracting(Entity::id).contains(RWTH);
        assertThat(overview.mappingClusters()).isPositive();
        assertThat(overview.largestCluster()).isGreaterThanOrEqualTo(2);
        assertThat(java.time.Instant.parse(overview.computedAt())).isBeforeOrEqualTo(java.time.Instant.now());
        // counted once, then reused
        assertThat(statistics.overview()).isSameAs(overview);
    }
}
