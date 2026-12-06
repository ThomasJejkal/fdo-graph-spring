package edu.kit.datamanager.fdograph.ingest.enrich;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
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

/** The DTR PIDs that are recognized, and the fetch of their name and description against a stand-in server. */
class DtrEntriesTest {

    private static final String PROFILE = "21.T11148/20dab4d8e6f07348d173";

    private HttpServer server;
    private DtrEntries entries;
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(path + "?" + exchange.getRequestURI().getQuery());
            int status = path.endsWith("aaaaaaaaaaaaaaaaaaaa") ? 404 : path.endsWith("bbbbbbbbbbbbbbbbbbbb") ? 403 : 200;
            String body = path.endsWith("cccccccccccccccccccc")
                    ? "<!DOCTYPE html><html></html>"
                    : path.endsWith("dddddddddddddddddddd")
                            ? "{\"identifier\": \"x\", \"properties\": []}"
                            : "{\"identifier\": \"%s\", \"name\": \"NMRXIV NMR Type Information Profile\", "
                                    .formatted(PROFILE) + "\"description\": \"A profile for NMR data.\", "
                                    + "\"standards\": [{\"name\": \"21.T11148/631080d008dfbf1ec49e\"}]}";
            byte[] bytes = (status == 200 ? body : "{}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        var http = new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10));
        entries = new DtrEntries(http, "http://localhost:" + server.getAddress().getPort() + "/");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void recognizesDtrPids() {
        assertThat(List.of(PROFILE, "21.T11148/b9b76f887845e32d29f7", "21.T11969/7A19F6D5C8E63DD6BFCB"))
                .allMatch(entries::matches);
    }

    @Test
    void leavesOtherValuesAlone() {
        assertThat(List.of(
                "21.T11981/49eba74a-4f36-4a9f-aaa2-ae78a63e8c1a",
                "10.5281/zenodo.1234",
                "21.T11148/20dab4d8e6f07348d17",
                "21.T11148/20dab4d8e6f07348d173a",
                "https://hdl.handle.net/" + PROFILE,
                "https://orcid.org/0000-0001-8895-1289",
                ""))
                .noneMatch(entries::matches);
    }

    @Test
    void fetchesTheDefinitionAsJsonAndKeepsNameAndDescription() {
        var entry = entries.fetch(PROFILE);

        assertThat(requests).containsExactly("/" + PROFILE + "?locatt=view:json");
        assertThat(entry).containsOnlyKeys("name", "description");
        var props = entries.enrich(PROFILE, entry);
        assertThat(props.name()).isEqualTo("NMRXIV NMR Type Information Profile");
        assertThat(props.description()).isEqualTo("A profile for NMR data.");
        assertThat(props.altNames()).isEmpty();
    }

    @Test
    void anEntryWithoutDescriptionKeepsTheName() {
        var entry = Map.<String, Object>of("name", "application/json");

        var props = entries.enrich("21.T11148/ca9fd0b2414177b79ac2", entry);

        assertThat(props.name()).isEqualTo("application/json");
        assertThat(props.description()).isNull();
    }

    @Test
    void anUnregisteredPidLeavesAnEmptyEntry() {
        assertThat(entries.fetch("21.T11148/aaaaaaaaaaaaaaaaaaaa")).isEmpty();
        assertThat(entries.enrich("21.T11148/aaaaaaaaaaaaaaaaaaaa", Map.of()).isEmpty()).isTrue();
    }

    @Test
    void aPidThatResolvesToNoDefinitionLeavesAnEmptyEntry() {
        assertThat(entries.fetch("21.T11148/cccccccccccccccccccc")).isEmpty();
        assertThat(entries.fetch("21.T11148/dddddddddddddddddddd")).isEmpty();
    }

    @Test
    void otherErrorsAreRaised() {
        assertThatThrownBy(() -> entries.fetch("21.T11148/bbbbbbbbbbbbbbbbbbbb"))
                .isInstanceOf(HttpFetcher.HttpFetchException.class);
    }

    @Test
    void aNullEntryEnrichesToNothing() {
        assertThat(entries.enrich(PROFILE, null).isEmpty()).isTrue();
    }
}
