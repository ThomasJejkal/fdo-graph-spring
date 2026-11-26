package edu.kit.datamanager.fdograph.ingest.enrich;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The ROR fetch against a local stand-in server. */
class RorFetchTest {

    private HttpServer server;
    private Ror ror;
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(path);
            int status = path.endsWith("/gone") ? 404 : path.endsWith("/denied") ? 403 : 200;
            byte[] body = (status == 200 ? "{\"id\": \"https://ror.org/x\", \"names\": []}" : "{}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        var http = new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10));
        ror = new Ror(http, "http://localhost:" + server.getAddress().getPort() + "/v2/organizations/");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void fetchesByTheIdAtTheEndOfTheUrl() {
        var entry = ror.fetch("https://ror.org/04xfq0f34");

        assertThat(requests).containsExactly("/v2/organizations/04xfq0f34");
        assertThat(entry).containsEntry("id", "https://ror.org/x");
    }

    @Test
    void anIdThatDoesNotExistLeavesAnEmptyEntry() {
        assertThat(ror.fetch("https://ror.org/gone")).isEmpty();
    }

    @Test
    void otherErrorsAreRaised() {
        assertThatThrownBy(() -> ror.fetch("https://ror.org/denied")).isInstanceOf(HttpFetcher.HttpFetchException.class);
    }
}
