package edu.kit.datamanager.fdograph.api.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.FdoHit;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeHit;
import edu.kit.datamanager.fdograph.core.model.Results.Match;
import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import edu.kit.datamanager.fdograph.core.model.Results.Count;
import edu.kit.datamanager.fdograph.core.model.Results.Facet;
import edu.kit.datamanager.fdograph.core.model.Results.FacetValue;
import edu.kit.datamanager.fdograph.core.model.Results.Facets;
import edu.kit.datamanager.fdograph.core.model.Results.Entity;
import edu.kit.datamanager.fdograph.core.model.Results.EntityDetail;
import edu.kit.datamanager.fdograph.core.model.Results.FdoAttribute;
import edu.kit.datamanager.fdograph.core.model.Results.FdoSummary;
import edu.kit.datamanager.fdograph.core.model.Results.FdoValue;
import edu.kit.datamanager.fdograph.core.model.Results.GraphEdge;
import edu.kit.datamanager.fdograph.core.model.Results.GraphNode;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeSummary;
import edu.kit.datamanager.fdograph.core.model.Results.Neighborhood;
import edu.kit.datamanager.fdograph.core.model.Results.Overview;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import edu.kit.datamanager.fdograph.core.model.Results.Role;
import edu.kit.datamanager.fdograph.core.query.EntityService;
import edu.kit.datamanager.fdograph.core.query.FacetService;
import edu.kit.datamanager.fdograph.core.query.FdoService;
import edu.kit.datamanager.fdograph.core.query.FilterService;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService;
import edu.kit.datamanager.fdograph.core.query.SearchService;
import edu.kit.datamanager.fdograph.core.query.StatisticsService;
import edu.kit.datamanager.fdograph.core.rdf.RdfService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.neo4j.driver.exceptions.ClientException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;

/** The REST layer over mocked services: parameters in, JSON or RDF out, no database. */
@WebMvcTest
class ControllerTest {

    private static final String PID = "21.T11981/49eba74a-4f36-4a9f-aaa2-ae78a63e8c1a";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SearchService search;

    @MockitoBean
    FilterService filters;

    @MockitoBean
    InfoTypeService infoTypes;

    @MockitoBean
    RdfService rdf;

    @MockitoBean
    FdoService fdos;

    @MockitoBean
    FacetService facets;

    @MockitoBean
    EntityService entities;

    @MockitoBean
    StatisticsService statistics;

    private static Model model() {
        var model = ModelFactory.createDefaultModel();
        model.setNsPrefix("schema", "https://schema.org/");
        model.add(model.createResource("https://hdl.handle.net/" + PID),
                model.createProperty("https://schema.org/dateCreated"), "2023-09-18T00:00:00");
        return model;
    }

    private ResultActions rdf(String accept, String query) throws Exception {
        when(filters.allFdos(eq(0L), anyLong())).thenReturn(List.of(PID));
        when(rdf.exportModel(anyList())).thenReturn(model());
        var request = get("/fdos/rdf" + query);
        if (accept != null) {
            request.accept(accept);
        }
        return mvc.perform(request);
    }

    @Test
    void searchFdosReturnsTheHitsWithTheirMatches() throws Exception {
        when(search.searchFdos("Heck", 0,25)).thenReturn(
                List.of(new FdoHit(PID, 2.5, List.of(new Match("https://orcid.org/1", "Joshua Heck", 2.5)))));

        mvc.perform(get("/search/fdos").param("q", "Heck"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pid").value(PID))
                .andExpect(jsonPath("$[0].score").value(2.5))
                .andExpect(jsonPath("$[0].matches[0].name").value("Joshua Heck"));
    }

    @Test
    void searchTakesALimitAndRefusesBadOnes() throws Exception {
        when(search.searchInfoTypes("date", 0,3)).thenReturn(List.of(new InfoTypeHit("21.T1/d", "dateCreated", 1.0)));

        mvc.perform(get("/search/info-types").param("q", "date").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("dateCreated"));
        mvc.perform(get("/search/info-types").param("q", "date").param("limit", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/search/info-types").param("q", "date").param("limit", "10001")).andExpect(status().isBadRequest());
        mvc.perform(get("/search/fdos").param("q", " ")).andExpect(status().isBadRequest());
        mvc.perform(get("/search/fdos")).andExpect(status().isBadRequest());
    }

    @Test
    void aDatabaseRejectionOfTheSearchTextIsABadRequest() throws Exception {
        when(search.searchFdos(any(), eq(0L), anyLong())).thenThrow(new ClientException("Failed to parse query"));

        mvc.perform(get("/search/fdos").param("q", "(unbalanced"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Failed to parse query"));
    }

    @Test
    void filterTakesTheFiltersInTheBody() throws Exception {
        when(filters.filterFdos(anyList(), eq(0L), anyLong())).thenReturn(List.of(PID));

        mvc.perform(post("/fdos/filter").param("limit", "7").contentType(MediaType.APPLICATION_JSON).content("""
                {"filters": [{"infoType": "21.T11969/b736c3898dd1f6603e2c", "values": ["Dataset"]},
                             {"infoType": null, "values": ["a", "b"]}]}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(PID));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Filter>> captor = ArgumentCaptor.forClass(List.class);
        verify(filters).filterFdos(captor.capture(),eq(0L), eq(7L));
        org.assertj.core.api.Assertions.assertThat(captor.getValue()).containsExactly(
                new Filter("21.T11969/b736c3898dd1f6603e2c", List.of("Dataset")),
                new Filter(null, List.of("a", "b")));
    }

    @Test
    void anEmptyFilterListMeansEveryFdo() throws Exception {
        when(filters.filterFdos(List.of(), 0,25)).thenReturn(List.of(PID));

        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(PID));
    }

    @Test
    void aFilterWithoutValuesAndWithoutInfoTypeIsRefused() throws Exception {
        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON)
                .content("{\"filters\": [{\"infoType\": null, \"values\": []}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void backlinksTakeThePidAsQueryParameter() throws Exception {
        when(filters.backlinks(null, PID, 0,25)).thenReturn(List.of("21.T1/other"));
        when(filters.backlinks("21.T1/type", PID, 0,25)).thenReturn(List.of());

        mvc.perform(get("/fdos/backlinks").param("value", PID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("21.T1/other"));
        mvc.perform(get("/fdos/backlinks").param("value", PID).param("infoType", "21.T1/type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void infoTypeMappingsAndValues() throws Exception {
        when(infoTypes.inspectMappings("21.T1/x")).thenReturn(List.of(new MappingRow(
                "21.T1/x", "hasMetadata", "skos:exactMatch", "hdo:HDO_00006069", null,
                "semapv:ManualMappingCuration", "2025-01-31", "https://orcid.org/1", "Said Fathalla")));
        when(infoTypes.inspectValues("21.T1/x", null, 0, 25)).thenReturn(List.of(new ValueRow("Dataset", "Dataset", 2)));

        mvc.perform(get("/info-types/mappings").param("term", "21.T1/x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].predicateId").value("skos:exactMatch"))
                .andExpect(jsonPath("$[0].objectLabel").doesNotExist())
                .andExpect(jsonPath("$[0].authorLabel").value("Said Fathalla"));
        mvc.perform(get("/info-types/values").param("value", "21.T1/x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].occurrences").value(2));
    }

    @Test
    void filterCountTakesTheSameBodyAndSaysIfItIsExact() throws Exception {
        when(filters.countFdos(anyList())).thenReturn(new Count(100_000, false));

        mvc.perform(post("/fdos/filter/count").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"infoType\": null, \"values\": [\"a\"], \"exact\": true}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(100_000))
                .andExpect(jsonPath("$.exact").value(false));
        mvc.perform(post("/fdos/filter/count").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"values\": []}]}"))
                .andExpect(status().isBadRequest());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Filter>> captor = ArgumentCaptor.forClass(List.class);
        verify(filters).countFdos(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue())
                .containsExactly(new Filter(null, List.of("a"), true));
    }

    @Test
    void aTextOnTheFilterEndpointsSearchesThenNarrowsDownByTheFilters() throws Exception {
        when(filters.searchFdos(eq("spectro*"), anyList(), eq(0L), eq(25L))).thenReturn(List.of(PID));
        when(filters.countSearch(eq("spectro*"), anyList())).thenReturn(new Count(10_000, false));

        mvc.perform(post("/fdos/filter").param("q", "spectro*").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"infoType\": null, \"values\": [\"a\"]}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(PID));
        mvc.perform(post("/fdos/filter/count").param("q", "spectro*").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(10_000))
                .andExpect(jsonPath("$.exact").value(false));

        verify(filters, never()).filterFdos(anyList(), anyLong(), anyLong());
        verify(filters, never()).countFdos(anyList());
    }

    @Test
    void aFilterMayNameAnInfoTypeWithoutValues() throws Exception {
        when(filters.filterFdos(anyList(), eq(0L), anyLong())).thenReturn(List.of(PID));

        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"infoType\": \"21.T1/license\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(PID));
        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"infoType\": \"21.T1/license\", \"values\": []}]}"))
                .andExpect(status().isOk());
        // neither a type nor a value says nothing
        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"values\": []}]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/fdos/filter/count").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{}]}"))
                .andExpect(status().isBadRequest());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Filter>> captor = ArgumentCaptor.forClass(List.class);
        verify(filters, org.mockito.Mockito.times(2)).filterFdos(captor.capture(), eq(0L), anyLong());
        org.assertj.core.api.Assertions.assertThat(captor.getValue())
                .containsExactly(new Filter("21.T1/license", List.of()));
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getFirst().typeOnly()).isTrue();
    }

    @Test
    void facetsTakeTheSameBodyAndTextAsTheFilter() throws Exception {
        when(facets.facets(isNull(), anyList())).thenReturn(new Facets(2, true, List.of(
                new Facet("21.T1/license", "license", 2, 0, List.of(new FacetValue("MIT", null, 2))))));
        when(facets.facets(eq("spectro*"), anyList())).thenReturn(new Facets(1_000, false, List.of()));

        mvc.perform(post("/fdos/facets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filters\": [{\"infoType\": \"21.T1/type\", \"values\": [\"Dataset\"], \"exact\": true}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sample").value(2))
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.facets[0].infoType").value("21.T1/license"))
                .andExpect(jsonPath("$.facets[0].values[0].value").value("MIT"))
                .andExpect(jsonPath("$.facets[0].values[0].count").value(2));
        mvc.perform(post("/fdos/facets").param("q", "spectro*").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false));
        mvc.perform(post("/fdos/facets").param("q", " ").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aBlankTextIsRefusedOnTheFilterEndpoints() throws Exception {
        mvc.perform(post("/fdos/filter").param("q", " ").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/fdos/filter/count").param("q", " ").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fdoSummariesComeInTheOrderOfThePids() throws Exception {
        when(fdos.summaries(List.of(PID, "21.T1/b"))).thenReturn(List.of(new FdoSummary(PID, "elemental analysis",
                List.of(new FdoAttribute("21.T1/name", "name", "elemental analysis", null, false),
                        new FdoAttribute("21.T1/meta", "hasMetadata", "21.T1/b", null, true)), 3)));

        mvc.perform(get("/fdos/summary").param("pid", PID).param("pid", "21.T1/b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("elemental analysis"))
                .andExpect(jsonPath("$[0].referencedBy").value(3))
                .andExpect(jsonPath("$[0].attributes[1].fdo").value(true));
        mvc.perform(get("/fdos/summary")).andExpect(status().isBadRequest());
        var tooMany = get("/fdos/summary");
        for (int i = 0; i <= FdoController.MAX_SUMMARIES; i++) {
            tooMany.param("pid", "21.T1/" + i);
        }
        mvc.perform(tooMany).andExpect(status().isBadRequest());
    }

    @Test
    void fdosByInfoTypeAreAPageWithATotal() throws Exception {
        when(fdos.byInfoType("21.T1/date", "2023", 0, 25)).thenReturn(new Page<>(1, true,
                List.of(new FdoValue(PID, "21.T1/dateRfc", "2023-09-18T00:00:00", null))));

        mvc.perform(get("/fdos/by-info-type").param("infoType", "21.T1/date").param("q", "2023"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.exact").value(true))
                .andExpect(jsonPath("$.items[0].pid").value(PID))
                .andExpect(jsonPath("$.items[0].infoType").value("21.T1/dateRfc"));
        mvc.perform(get("/fdos/by-info-type")).andExpect(status().isBadRequest());
    }

    @Test
    void infoTypesAreListedAndFiltered() throws Exception {
        var type = new InfoTypeSummary("21.T1/date", "dateCreated", "when", List.of("created"), "info-type",
                12, 5, 2, 1, 0);
        when(infoTypes.listInfoTypes("date", "info-type", true, null, InfoTypeService.Sort.NAME, 0, 25))
                .thenReturn(new Page<>(1, true, List.of(type)));

        mvc.perform(get("/info-types").param("q", "date").param("kind", "info-type").param("mapped", "true")
                        .param("sort", "name"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].pid").value("21.T1/date"))
                .andExpect(jsonPath("$.items[0].fdoCount").value(12))
                .andExpect(jsonPath("$.items[0].altNames[0]").value("created"));
        mvc.perform(get("/info-types").param("kind", "banana")).andExpect(status().isBadRequest());
        mvc.perform(get("/info-types").param("sort", "banana")).andExpect(status().isBadRequest());
    }

    @Test
    void anInfoTypeAndItsNeighborhood() throws Exception {
        when(infoTypes.inspectInfoType("21.T1/date")).thenReturn(java.util.Optional.of(
                new InfoTypeSummary("21.T1/date", "dateCreated", null, null, "info-type", 12, 5, 2, 1, 0)));
        when(infoTypes.inspectInfoType("nope")).thenReturn(java.util.Optional.empty());
        when(infoTypes.inspectNeighborhood("21.T1/date", 2)).thenReturn(java.util.Optional.of(new Neighborhood(
                "21.T1/date", false,
                List.of(new GraphNode("21.T1/date", "dateCreated", "info-type", 12),
                        new GraphNode("schema:dateCreated", "schema:dateCreated", "property", 0)),
                List.of(new GraphEdge("21.T1/date", "schema:dateCreated", "skos:exactMatch")))));

        mvc.perform(get("/info-types/detail").param("pid", "21.T1/date"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("dateCreated"))
                .andExpect(jsonPath("$.altNames").isEmpty());
        mvc.perform(get("/info-types/detail").param("pid", "nope")).andExpect(status().isNotFound());
        mvc.perform(get("/info-types/neighborhood").param("pid", "21.T1/date").param("depth", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[1].kind").value("property"))
                .andExpect(jsonPath("$.edges[0].predicate").value("skos:exactMatch"));
        mvc.perform(get("/info-types/neighborhood").param("pid", "nope")).andExpect(status().isNotFound());
        mvc.perform(get("/info-types/neighborhood").param("pid", "21.T1/date").param("depth", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/info-types/neighborhood").param("pid", "21.T1/date").param("depth", "4"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theValuesOfAnInfoTypeCanBeSearched() throws Exception {
        when(infoTypes.inspectValues("21.T1/x", "data", 0, 25)).thenReturn(List.of(new ValueRow("Dataset", null, 2)));

        mvc.perform(get("/info-types/values").param("value", "21.T1/x").param("q", "data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].value").value("Dataset"));
    }

    @Test
    void entitiesAreSearchedByNameOrIdentifier() throws Exception {
        var heck = new Entity("https://orcid.org/0000-0001-8895-1289", "person", "Joshua Heck", List.of(), null, 3L, null);
        when(entities.search("Heck", "person", 0, 25)).thenReturn(List.of(heck));

        mvc.perform(get("/entities").param("q", "Heck").param("kind", "person"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Joshua Heck"))
                .andExpect(jsonPath("$[0].fdoCount").value(3))
                .andExpect(jsonPath("$[0].memberCount").doesNotExist());
        mvc.perform(get("/entities").param("q", "Heck").param("kind", "banana")).andExpect(status().isBadRequest());
        mvc.perform(get("/entities").param("q", " ")).andExpect(status().isBadRequest());
    }

    @Test
    void anEntityHasADetailAndItsFdos() throws Exception {
        String rwth = "https://ror.org/04xfq0f34";
        var org = new Entity(rwth, "organization", "RWTH Aachen University", List.of(), null, 7L, 2L);
        when(entities.inspect(rwth)).thenReturn(java.util.Optional.of(new EntityDetail(org,
                List.of(new Role("21.T1/contact", "contact", 7)), List.of(), List.of(), List.of(), List.of(), 0)));
        when(entities.inspect("nope")).thenReturn(java.util.Optional.empty());
        when(entities.fdos(rwth, "21.T1/contact", 0, 25))
                .thenReturn(new Page<>(1, true, List.of(PID)));

        mvc.perform(get("/entities/detail").param("id", rwth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entity.memberCount").value(2))
                .andExpect(jsonPath("$.roles[0].infoTypeName").value("contact"));
        mvc.perform(get("/entities/detail").param("id", "nope")).andExpect(status().isNotFound());
        mvc.perform(get("/entities/fdos").param("id", rwth).param("infoType", "21.T1/contact"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0]").value(PID));
    }

    @Test
    void theStatisticsAreOneOverview() throws Exception {
        when(statistics.overview()).thenReturn(new Overview(3, 10, 4, 30, 20, 8, 40, 90, 12, 5, 2, 1, 4, 3, 2,
                List.of(new edu.kit.datamanager.fdograph.core.model.Results.RelationshipCount("HAS_ATTR", 45)),
                List.of(new edu.kit.datamanager.fdograph.core.model.Results.InfoTypeUsage("21.T1/n", "name", 3, true)),
                List.of(), List.of(), "2026-12-02T10:00:00Z"));

        mvc.perform(get("/statistics/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fdos").value(3))
                .andExpect(jsonPath("$.mappedTypeUses").value(20))
                .andExpect(jsonPath("$.relationships[0].type").value("HAS_ATTR"))
                .andExpect(jsonPath("$.topInfoTypes[0].mapped").value(true))
                .andExpect(jsonPath("$.computedAt").value("2026-12-02T10:00:00Z"));
    }

    @Test
    void rdfIsTurtleByDefault() throws Exception {
        rdf(null, "").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/turtle"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("schema:dateCreated")));
        verify(filters).allFdos(0, 25);
    }

    @Test
    void rdfNegotiatesBetweenSyntaxes() throws Exception {
        rdf("text/turtle", "").andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/turtle"));
        rdf("application/rdf+xml", "").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/rdf+xml"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("rdf:RDF")));
        rdf("application/ld+json", "").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/ld+json"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("@id")));
        rdf("application/n-triples", "").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/n-triples"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<https://schema.org/dateCreated> \"2023-09-18T00:00:00\" .")));
    }

    @Test
    void rdfHonoursTheQualityOfTheAcceptHeader() throws Exception {
        rdf("application/rdf+xml;q=0.5, application/n-triples;q=0.9", "")
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/n-triples"));
    }

    @Test
    void rdfFormatParameterOverridesTheAcceptHeader() throws Exception {
        rdf("text/turtle", "?format=nt").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/n-triples"));
        rdf(null, "?format=rdf").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/rdf+xml"));
        rdf(null, "?format=jsonld").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/ld+json"));
    }

    @Test
    void rdfOfNamedPidsSkipsTheFdoListing() throws Exception {
        rdf(null, "?pid=" + PID + "&pid=21.T1/b").andExpect(status().isOk());

        verify(rdf).exportModel(List.of(PID, "21.T1/b"));
        org.mockito.Mockito.verify(filters, org.mockito.Mockito.never()).allFdos(eq(0L), anyLong());
    }

    @Test
    void rdfInAnUnsupportedSyntaxIsNotAcceptable() throws Exception {
        rdf("application/pdf", "").andExpect(status().isNotAcceptable());
        rdf(null, "?format=pdf").andExpect(status().isNotAcceptable());
    }
}