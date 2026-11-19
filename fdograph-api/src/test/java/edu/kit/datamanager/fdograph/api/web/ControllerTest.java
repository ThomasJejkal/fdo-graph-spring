package edu.kit.datamanager.fdograph.api.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Filter;
import edu.kit.datamanager.fdograph.core.model.Results.FdoHit;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeHit;
import edu.kit.datamanager.fdograph.core.model.Results.Match;
import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import edu.kit.datamanager.fdograph.core.query.FilterService;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService;
import edu.kit.datamanager.fdograph.core.query.SearchService;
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

    private static Model model() {
        var model = ModelFactory.createDefaultModel();
        model.setNsPrefix("schema", "https://schema.org/");
        model.add(model.createResource("https://hdl.handle.net/" + PID),
                model.createProperty("https://schema.org/dateCreated"), "2023-09-18T00:00:00");
        return model;
    }

    private ResultActions rdf(String accept, String query) throws Exception {
        when(filters.allFdos(anyLong())).thenReturn(List.of(PID));
        when(rdf.exportModel(anyList())).thenReturn(model());
        var request = get("/fdos/rdf" + query);
        if (accept != null) {
            request.accept(accept);
        }
        return mvc.perform(request);
    }

    @Test
    void searchFdosReturnsTheHitsWithTheirMatches() throws Exception {
        when(search.searchFdos("Heck", 25)).thenReturn(
                List.of(new FdoHit(PID, 2.5, List.of(new Match("https://orcid.org/1", "Joshua Heck", 2.5)))));

        mvc.perform(get("/search/fdos").param("q", "Heck"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].term").value(PID))
                .andExpect(jsonPath("$[0].score").value(2.5))
                .andExpect(jsonPath("$[0].matches[0].name").value("Joshua Heck"));
    }

    @Test
    void searchTakesALimitAndRefusesBadOnes() throws Exception {
        when(search.searchInfoTypes("date", 3)).thenReturn(List.of(new InfoTypeHit("21.T1/d", "dateCreated", 1.0)));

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
        when(search.searchFdos(any(), anyLong())).thenThrow(new ClientException("Failed to parse query"));

        mvc.perform(get("/search/fdos").param("q", "(unbalanced"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Failed to parse query"));
    }

    @Test
    void filterTakesTheFiltersInTheBody() throws Exception {
        when(filters.filterFdos(anyList(), anyLong())).thenReturn(List.of(PID));

        mvc.perform(post("/fdos/filter").param("limit", "7").contentType(MediaType.APPLICATION_JSON).content("""
                {"filters": [{"infoType": "21.T11969/b736c3898dd1f6603e2c", "values": ["Dataset"]},
                             {"infoType": null, "values": ["a", "b"]}]}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(PID));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Filter>> captor = ArgumentCaptor.forClass(List.class);
        verify(filters).filterFdos(captor.capture(), eq(7L));
        org.assertj.core.api.Assertions.assertThat(captor.getValue()).containsExactly(
                new Filter("21.T11969/b736c3898dd1f6603e2c", List.of("Dataset")),
                new Filter(null, List.of("a", "b")));
    }

    @Test
    void anEmptyFilterListMeansEveryFdo() throws Exception {
        when(filters.filterFdos(List.of(), 25)).thenReturn(List.of(PID));

        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(PID));
    }

    @Test
    void aFilterWithoutValuesIsRefused() throws Exception {
        mvc.perform(post("/fdos/filter").contentType(MediaType.APPLICATION_JSON)
                .content("{\"filters\": [{\"infoType\": \"x\", \"values\": []}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void backlinksTakeThePidAsQueryParameter() throws Exception {
        when(filters.backlinks(PID, null, 25)).thenReturn(List.of("21.T1/other"));
        when(filters.backlinks(PID, "21.T1/type", 25)).thenReturn(List.of());

        mvc.perform(get("/fdos/backlinks").param("term", PID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("21.T1/other"));
        mvc.perform(get("/fdos/backlinks").param("term", PID).param("infoType", "21.T1/type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void infoTypeMappingsAndValues() throws Exception {
        when(infoTypes.inspectMappings("21.T1/x")).thenReturn(List.of(new MappingRow(
                "21.T1/x", "hasMetadata", "skos:exactMatch", "hdo:HDO_00006069", null,
                "semapv:ManualMappingCuration", "2025-01-31", "https://orcid.org/1", "Said Fathalla")));
        when(infoTypes.inspectValues("21.T1/x", 25)).thenReturn(List.of(new ValueRow("Dataset", "Dataset", 2)));

        mvc.perform(get("/info-types/mappings").param("term", "21.T1/x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].predicateId").value("skos:exactMatch"))
                .andExpect(jsonPath("$[0].objectLabel").doesNotExist())
                .andExpect(jsonPath("$[0].authorLabel").value("Said Fathalla"));
        mvc.perform(get("/info-types/values").param("term", "21.T1/x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].occurrences").value(2));
    }

    @Test
    void rdfIsTurtleByDefault() throws Exception {
        rdf(null, "").andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/turtle"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("schema:dateCreated")));
        verify(filters).allFdos(25);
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
        org.mockito.Mockito.verify(filters, org.mockito.Mockito.never()).allFdos(anyLong());
    }

    @Test
    void rdfInAnUnsupportedSyntaxIsNotAcceptable() throws Exception {
        rdf("application/pdf", "").andExpect(status().isNotAcceptable());
        rdf(null, "?format=pdf").andExpect(status().isNotAcceptable());
    }
}