package edu.kit.datamanager.fdograph.api.rdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpOutputMessage;

class RdfFormatsTest {

    private static Model model() {
        var model = ModelFactory.createDefaultModel();
        model.setNsPrefix("schema", "https://schema.org/");
        model.add(model.createResource("https://hdl.handle.net/21.T1/a"),
                model.createProperty("https://schema.org/dateCreated"), "2023-09-18T00:00:00");
        return model;
    }

    private static String write(MediaType type) throws Exception {
        var output = new MockHttpOutputMessage();
        output.getHeaders().setContentType(type);
        new RdfModelHttpMessageConverter().write(model(), type, output);
        return output.getBodyAsString(StandardCharsets.UTF_8);
    }

    private static Model read(String text, Lang lang) {
        var model = ModelFactory.createDefaultModel();
        RDFDataMgr.read(model, new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), lang);
        return model;
    }

    @Test
    void everyOfferedSyntaxHasAFormat() {
        for (MediaType type : RdfFormats.mediaTypes()) {
            assertThat(RdfFormats.formatFor(type)).as(type.toString()).isPresent();
        }
        assertThat(RdfFormats.mediaTypes()).first().isEqualTo(RdfFormats.TURTLE);
    }

    @Test
    void parametersAreIgnoredAndWildcardsRefused() {
        assertThat(RdfFormats.formatFor(MediaType.parseMediaType("text/turtle;charset=UTF-8"))).isPresent();
        assertThat(RdfFormats.formatFor(MediaType.ALL)).isEmpty();
        assertThat(RdfFormats.formatFor(MediaType.APPLICATION_JSON)).isEmpty();
        assertThat(RdfFormats.formatFor(null)).isEmpty();
    }

    @Test
    void theShortNamesPointAtOfferedTypes() {
        assertThat(RdfFormats.shortNames()).containsEntry("ttl", RdfFormats.TURTLE)
                .containsEntry("jsonld", RdfFormats.JSON_LD);
        assertThat(RdfFormats.shortNames().values()).allSatisfy(type -> assertThat(RdfFormats.mediaTypes()).contains(type));
    }

    @Test
    void writesEverySyntaxAsTheSameGraph() throws Exception {
        assertThat(read(write(RdfFormats.TURTLE), Lang.TURTLE).isIsomorphicWith(model())).isTrue();
        assertThat(read(write(RdfFormats.RDF_XML), Lang.RDFXML).isIsomorphicWith(model())).isTrue();
        assertThat(read(write(RdfFormats.JSON_LD), Lang.JSONLD).isIsomorphicWith(model())).isTrue();
        assertThat(read(write(RdfFormats.N_TRIPLES), Lang.NTRIPLES).isIsomorphicWith(model())).isTrue();
        assertThat(read(write(RdfFormats.RDF_JSON), Lang.RDFJSON).isIsomorphicWith(model())).isTrue();
    }

    @Test
    void turtleKeepsThePrefixesOfTheModel() throws Exception {
        assertThat(write(RdfFormats.TURTLE)).contains("@prefix schema: <https://schema.org/>");
    }

    @Test
    void theConverterNeverReads() {
        var converter = new RdfModelHttpMessageConverter();

        assertThat(converter.canRead(Model.class, RdfFormats.TURTLE)).isFalse();
        assertThat(converter.canWrite(Model.class, RdfFormats.TURTLE)).isTrue();
        assertThat(converter.canWrite(String.class, RdfFormats.TURTLE)).isFalse();
    }
}