package edu.kit.datamanager.fdograph.ingest.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import edu.kit.datamanager.fdograph.core.model.Attr;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The handle and DTR fetches against a local stand-in server. */
class HandleApiTest {

    private HttpServer server;
    private HandleApi api;
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final AtomicInteger flaky = new AtomicInteger();
    private final Map<String, String> upgrades = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String key = exchange.getRequestURI().toString();
            upgrades.put(key, String.valueOf(exchange.getRequestHeaders().getFirst("Upgrade")) + exchange.getProtocol());
            if (key.contains("flaky") && flaky.incrementAndGet() < 3) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            byte[] body = bodies.getOrDefault(key, "").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statuses.getOrDefault(key, 200), body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        var http = new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10));
        api = new HandleApi(http, "http://localhost:" + server.getAddress().getPort() + "/");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void aRecordKeepsRepeatedAttributesAndSkipsTheHandleSystemOnes() {
        bodies.put("/api/handles/21.T1/x", """
                {"values": [
                  {"type": "URL", "data": {"format": "string", "value": "https://example.org"}},
                  {"type": "HS_ADMIN", "data": {"format": "admin", "value": {"handle": "0.NA/21.T1"}}},
                  {"type": "21.T1/contact", "data": {"format": "string", "value": "https://orcid.org/1"}},
                  {"type": "21.T1/contact", "data": {"format": "string", "value": "https://orcid.org/2"}},
                  {"type": "21.T1/name", "data": {"format": "string", "value": "Foo"}}
                ]}
                """);

        assertThat(api.fetchRecord("21.T1/x")).containsExactly(
                new Attr("21.T1/contact", "https://orcid.org/1"),
                new Attr("21.T1/contact", "https://orcid.org/2"),
                new Attr("21.T1/name", "Foo"));
    }

    @Test
    void aRecordWithANonStringValueIsRefused() {
        bodies.put("/api/handles/21.T1/x", """
                {"values": [{"type": "21.T1/odd", "data": {"format": "base64", "value": "AAAA"}}]}
                """);

        assertThatThrownBy(() -> api.fetchRecord("21.T1/x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base64");
    }

    @Test
    void anInfoTypeParsesItsNestedJsonStrings() {
        bodies.put("/21.T1/type?locatt=view:json", """
                {"name": "contact", "validationSchema": "{\\"type\\": \\"string\\"}", "note": "{not json"}
                """);

        var entry = api.fetchInfoType("21.T1/type");

        assertThat(entry).containsEntry("name", "contact").containsEntry("note", "{not json");
        assertThat(entry.get("validationSchema")).isEqualTo(Map.of("type", "string"));
    }

    @Test
    void anUnregisteredInfoTypeIsEmpty() {
        statuses.put("/21.T1/gone?locatt=view:json", 404);
        statuses.put("/21.T1/bad?locatt=view:json", 400);

        assertThat(api.fetchInfoType("21.T1/gone")).isEmpty();
        assertThat(api.fetchInfoType("21.T1/bad")).isEmpty();
    }

    @Test
    void otherErrorsAreRaised() {
        statuses.put("/21.T1/denied?locatt=view:json", 403);

        assertThatThrownBy(() -> api.fetchInfoType("21.T1/denied"))
                .isInstanceOf(HttpFetcher.HttpFetchException.class)
                .hasMessageContaining("403");
    }

    @Test
    void serverErrorsAreTriedAgainTwice() {
        bodies.put("/api/handles/flaky", "{\"values\": []}");

        assertThat(api.fetchRecord("flaky")).isEmpty();
        assertThat(flaky).hasValue(3);
    }

    @Test
    void aServerThatKeepsFailingEndsInTheLastResponse() {
        statuses.put("/api/handles/down", 502);

        assertThatThrownBy(() -> api.fetchRecord("down"))
                .isInstanceOf(HttpFetcher.HttpFetchException.class)
                .hasMessageContaining("502");
    }

    @Test
    void aDroppedConnectionIsTriedAgain() throws IOException {
        var drops = new AtomicInteger();
        try (var socket = new java.net.ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress())) {
            Thread.startVirtualThread(() -> {
                while (!socket.isClosed()) {
                    try (var client = socket.accept()) {
                        client.getInputStream().read(new byte[4096]);
                        if (drops.incrementAndGet() > 2) {
                            var body = "{\"values\": []}";
                            client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + body.length()
                                    + "\r\nConnection: close\r\n\r\n" + body).getBytes(StandardCharsets.UTF_8));
                        }
                    } catch (IOException e) {
                        return;
                    }
                }
            });
            var flakyApi = new HandleApi(new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10)),
                    "http://localhost:" + socket.getLocalPort() + "/");

            assertThat(flakyApi.fetchRecord("x")).isEmpty();
            assertThat(drops).hasValue(3);
        }
    }

    @Test
    void aConnectionThatKeepsFailingEndsInAnError() throws IOException {
        int closedPort;
        try (var socket = new java.net.ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        var deadApi = new HandleApi(new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(1)),
                "http://localhost:" + closedPort + "/");

        assertThatThrownBy(() -> deadApi.fetchRecord("x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("6 attempts");
    }

    @Test
    void requestsAreSentAsPlainHttp11() {
        bodies.put("/api/handles/plain", "{\"values\": []}");

        api.fetchRecord("plain");

        assertThat(upgrades.get("/api/handles/plain")).isEqualTo("nullHTTP/1.1");
    }
}