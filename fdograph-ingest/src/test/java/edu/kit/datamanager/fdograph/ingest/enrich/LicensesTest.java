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

/** Which license URLs are recognized, and what the SPDX API and the URL alone make of them. */
class LicensesTest {

    private static final String CC_BY_4 = """
            {"isDeprecatedLicenseId": false, "isFsfLibre": true, "licenseText": "long",
             "name": "Creative Commons Attribution 4.0 International", "licenseId": "CC-BY-4.0",
             "isOsiApproved": false}""";

    private HttpServer server;
    private Licenses licenses;
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(path);
            int status = path.contains("Unknown") || path.contains("9.9") ? 404 : path.contains("Denied") ? 403 : 200;
            byte[] body = (status == 200 ? CC_BY_4 : "{}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        var http = new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10));
        licenses = new Licenses(http, "http://localhost:" + server.getAddress().getPort() + "/licenses/");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void recognizesSpdxCreativeCommonsAndCdlaUrls() {
        assertThat(List.of(
                "https://spdx.org/licenses/CC-BY-4.0.json",
                "https://spdx.org/licenses/CC-BY-4.0",
                "https://spdx.org/licenses/AGPL-3.0.json",
                "https://creativecommons.org/licenses/by/4.0/",
                "https://creativecommons.org/licenses/by/4.0/deed.en",
                "http://creativecommons.org/licenses/by-sa/3.0/igo/",
                "https://creativecommons.org/publicdomain/zero/1.0/legalcode",
                "https://creativecommons.org/publicdomain/zero/1.0",
                "https://cdla.dev/permissive-2-0/"))
                .allMatch(licenses::matches);
    }

    @Test
    void leavesOtherValuesAlone() {
        assertThat(List.of(
                "https://allenai.org/impact-license",
                "https://creativecommons.org/about/",
                "https://spdx.org/licenses/",
                "https://orcid.org/0000-0001-8895-1289",
                "21.T11148/b9b76f887845e32d29f7",
                ""))
                .noneMatch(licenses::matches);
    }

    @Test
    void takesNameAndDescriptionFromSpdx() {
        var entry = licenses.fetch("https://spdx.org/licenses/CC-BY-4.0.json");

        assertThat(requests).containsExactly("/licenses/CC-BY-4.0.json");
        assertThat(entry).containsEntry("source", "spdx").doesNotContainKey("licenseText");
        var props = licenses.enrich("https://spdx.org/licenses/CC-BY-4.0.json", entry);
        assertThat(props.name()).isEqualTo("Creative Commons Attribution 4.0 International");
        assertThat(props.altNames()).containsExactly("CC-BY-4.0", "CC BY 4.0");
        assertThat(props.description()).startsWith("Others may share and adapt the work").contains("SPDX license CC-BY-4.0.");
    }

    @Test
    void aCreativeCommonsUrlIsResolvedAsItsSpdxIdentifier() {
        for (String url : List.of(
                "https://creativecommons.org/licenses/by/4.0/",
                "https://creativecommons.org/licenses/by/4.0/deed.en",
                "https://creativecommons.org/licenses/by/4.0/legalcode")) {
            licenses.fetch(url);
        }

        assertThat(requests).containsOnly("/licenses/CC-BY-4.0.json").hasSize(3);
    }

    @Test
    void creativeCommonsVariantsMapToTheirIdentifiers() {
        licenses.fetch("https://creativecommons.org/licenses/by-nc-sa/4.0/");
        licenses.fetch("http://creativecommons.org/licenses/by-sa/3.0/igo/");
        licenses.fetch("https://creativecommons.org/publicdomain/zero/1.0/legalcode");
        licenses.fetch("https://creativecommons.org/licenses/by/3.0/");

        assertThat(requests).containsExactly("/licenses/CC-BY-NC-SA-4.0.json", "/licenses/CC-BY-SA-3.0-IGO.json",
                "/licenses/CC0-1.0.json", "/licenses/CC-BY-3.0.json");
    }

    @Test
    void aCdlaUrlIsResolvedAsItsSpdxIdentifier() {
        licenses.fetch("https://cdla.dev/permissive-2-0/");
        licenses.fetch("https://cdla.dev/sharing-1-0");

        assertThat(requests).containsExactly("/licenses/CDLA-Permissive-2.0.json", "/licenses/CDLA-Sharing-1.0.json");
    }

    @Test
    void withoutSpdxTheUrlAloneGivesNameAndDescription() {
        var url = "https://creativecommons.org/licenses/by-nc/9.9/";
        var entry = licenses.fetch(url);
        var props = licenses.enrich(url, entry);

        assertThat(entry).containsEntry("source", "url").containsEntry("licenseId", "CC-BY-NC-9.9");
        assertThat(props.name()).isEqualTo("Creative Commons Attribution-NonCommercial 9.9 Unported");
        assertThat(props.altNames()).containsExactly("CC-BY-NC-9.9", "CC BY-NC 9.9");
        assertThat(props.description()).isEqualTo(
                "Others may share and adapt the work for non-commercial purposes only, if the creator is credited.");
    }

    @Test
    void creativeCommonsZeroAndCdlaAreNamedByTheUrlToo() {
        var zero = licenses.enrich("u", licenses.fetch("https://creativecommons.org/publicdomain/zero/9.9/"));
        var cdla = licenses.enrich("u", licenses.fetch("https://cdla.dev/sharing-9-9"));

        assertThat(zero.name()).isEqualTo("Creative Commons Zero v9.9 Universal");
        assertThat(cdla.name()).isEqualTo("Community Data License Agreement Sharing 9.9");
    }

    @Test
    void thePublicDomainMarkHasNoSpdxIdentifier() {
        var url = "https://creativecommons.org/publicdomain/mark/1.0/";
        var props = licenses.enrich(url, licenses.fetch(url));

        assertThat(requests).isEmpty();
        assertThat(props.name()).isEqualTo("Creative Commons Public Domain Mark 1.0");
    }

    @Test
    void anUnlistedSpdxIdentifierIsNamedByItself() {
        var url = "https://spdx.org/licenses/Unknown-1.0";
        var entry = licenses.fetch(url);

        assertThat(entry).containsEntry("source", "url").containsEntry("licenseId", "Unknown-1.0");
        assertThat(licenses.enrich(url, entry).name()).isEqualTo("Unknown-1.0");
    }

    @Test
    void otherErrorsAreRaised() {
        assertThatThrownBy(() -> licenses.fetch("https://spdx.org/licenses/Denied-1.0"))
                .isInstanceOf(HttpFetcher.HttpFetchException.class);
    }

    @Test
    void anEmptyEntryEnrichesToNothing() {
        assertThat(licenses.enrich("https://spdx.org/licenses/X.json", java.util.Map.of()).isEmpty()).isTrue();
        assertThat(licenses.enrich("https://spdx.org/licenses/X.json", null).isEmpty()).isTrue();
    }
}
