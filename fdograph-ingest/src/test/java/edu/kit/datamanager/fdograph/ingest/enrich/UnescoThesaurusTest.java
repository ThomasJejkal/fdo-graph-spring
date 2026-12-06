package edu.kit.datamanager.fdograph.ingest.enrich;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Which UNESCO Thesaurus URIs are recognized, and what is taken from the API's answer, from a stand-in server. */
class UnescoThesaurusTest {

    private static final String CONCEPT = "http://vocabularies.unesco.org/thesaurus/concept1557";

    private static final String ANSWER = """
            {"graph": [
              {"uri": "http://vocabularies.unesco.org/thesaurus", "type": "skos:ConceptScheme"},
              {"uri": "http://vocabularies.unesco.org/thesaurus/concept10624", "type": "skos:Concept",
               "prefLabel": [{"lang": "en", "value": "Resources exploration"}],
               "related": {"uri": "http://vocabularies.unesco.org/thesaurus/concept1557"}},
              {"uri": "http://vocabularies.unesco.org/thesaurus/concept1557", "type": "skos:Concept",
               "prefLabel": [{"lang": "fr", "value": "Télédétection"}, {"lang": "en", "value": "Remote sensing"}],
               "altLabel": [{"lang": "en", "value": "Telemetry"}, {"lang": "fr", "value": "Capteur"},
                            {"lang": "en", "value": "Sensors"}],
               "skos:scopeNote": [{"lang": "es", "value": "Sistema"}, {"lang": "en", "value": "An advanced system."}]},
              {"uri": "http://vocabularies.unesco.org/thesaurus/single", "type": "skos:Concept",
               "prefLabel": {"lang": "en", "value": "Only one"}}
            ]}""";

    private HttpServer server;
    private UnescoThesaurus unesco;
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String query = URLDecoder.decode(exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8);
            requests.add(query);
            int status = query.endsWith("gone") ? 404 : query.endsWith("denied") ? 403 : 200;
            byte[] body = (status == 200 ? ANSWER : "{}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        var http = new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10));
        unesco = new UnescoThesaurus(http, "http://localhost:" + server.getAddress().getPort() + "/rest/v1/unesco/data");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void recognizesConceptsAndMicrothesauri() {
        assertThat(List.of(CONCEPT,
                "https://vocabularies.unesco.org/thesaurus/concept1557",
                "http://vocabularies.unesco.org/thesaurus/concept10081/",
                "http://vocabularies.unesco.org/thesaurus/mt6.55"))
                .allMatch(unesco::matches);
    }

    @Test
    void leavesOtherValuesAlone() {
        assertThat(List.of(
                "http://vocabularies.unesco.org/thesaurus",
                "http://vocabularies.unesco.org/ontology#MicroThesaurus",
                "http://vocabularies.unesco.org/thesaurus/concept1/extra",
                "http://purl.obolibrary.org/obo/CHMO_0000595",
                "https://other.org/thesaurus/concept1557",
                ""))
                .noneMatch(unesco::matches);
    }

    @Test
    void keepsTheEnglishLabelsAndDefinitionOfTheConceptAlone() {
        var entry = unesco.fetch(CONCEPT);

        assertThat(requests).containsExactly("format=application/json&uri=" + CONCEPT);
        assertThat(entry).containsOnlyKeys("prefLabel", "altLabels", "scopeNote");
        var props = unesco.enrich(CONCEPT, entry);
        assertThat(props.name()).isEqualTo("Remote sensing");
        assertThat(props.altNames()).containsExactly("Telemetry", "Sensors");
        assertThat(props.description()).isEqualTo("An advanced system.");
    }

    @Test
    void anHttpsValueIsAskedForAsHttp() {
        unesco.fetch("https://vocabularies.unesco.org/thesaurus/concept1557/");

        assertThat(requests).containsExactly("format=application/json&uri=" + CONCEPT);
    }

    @Test
    void aSingleTaggedValueIsAsGoodAsAList() {
        var props = unesco.enrich("x", unesco.fetch("http://vocabularies.unesco.org/thesaurus/single"));

        assertThat(props.name()).isEqualTo("Only one");
        assertThat(props.altNames()).isEmpty();
        assertThat(props.description()).isNull();
    }

    @Test
    void aConceptTheAnswerLacksLeavesAnEmptyEntry() {
        assertThat(unesco.fetch("http://vocabularies.unesco.org/thesaurus/concept7")).isEmpty();
    }

    @Test
    void aConceptThatDoesNotExistLeavesAnEmptyEntry() {
        assertThat(unesco.fetch("http://vocabularies.unesco.org/thesaurus/gone")).isEmpty();
        assertThat(unesco.enrich("x", Map.of()).isEmpty()).isTrue();
    }

    @Test
    void otherErrorsAreRaised() {
        assertThatThrownBy(() -> unesco.fetch("http://vocabularies.unesco.org/thesaurus/denied"))
                .isInstanceOf(HttpFetcher.HttpFetchException.class);
    }

    @Test
    void aNullEntryEnrichesToNothing() {
        assertThat(unesco.enrich(CONCEPT, null).isEmpty()).isTrue();
    }
}
