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

/** Which values are compounds, and what is made of the answers of PubChem and ChEBI, from a stand-in server. */
class CompoundsTest {

    private static final String MASS = "21.T11969/6c4d3deac9a49b65886a";
    private static final String PUBCHEM = "21.T11969/f9cb9b53273ce0da7739";
    private static final String CHEBI = "21.T11969/2d73f89f4c5b50db60b4";

    private static final String STERONE = "{\"" + MASS + "\": 232.4, \"" + PUBCHEM
            + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/1108\"}";
    private static final String ONLY_MASS = "{\"" + MASS + "\": 541.3250399999998}";
    private static final String ONLY_PUBCHEM = "{\"" + PUBCHEM + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/66412\"}";

    private static final String PUBCHEM_STERONE = """
            {"InformationList": {"Information": [
              {"CID": 1108, "Title": "Sterone-ring"},
              {"CID": 1108, "Description": "Toxic in large doses.", "DescriptionSourceName": "OEHHA"},
              {"CID": 1108, "Description": "Sterone-ring is a steroid.", "DescriptionSourceName": "ChEBI"}]}}""";
    private static final String PUBCHEM_NO_DESCRIPTION = """
            {"InformationList": {"Information": [{"CID": 66412, "Title": "2-Ethyl-2-oxazoline"}]}}""";
    private static final String CHEBI_WATER = """
            {"id": 15377, "name": "water", "definition": "An oxygen hydride."}""";

    private HttpServer server;
    private Compounds compounds;
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(path);
            int status = 200;
            String body;
            if (path.contains("/cid/1108/")) {
                body = PUBCHEM_STERONE;
            } else if (path.contains("/cid/66412/")) {
                body = PUBCHEM_NO_DESCRIPTION;
            } else if (path.contains("/cid/403/") || path.contains("/chebi/403/")) {
                status = 403;
                body = "{}";
            } else if (path.contains("/cid/")) {
                status = path.contains("/cid/999999999999999/") ? 400 : 404;
                body = "";
            } else if (path.contains("/chebi/15377/")) {
                body = CHEBI_WATER;
            } else {
                status = 404;
                body = "{\"detail\": \"No Compound matches the given query.\"}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        var http = new HttpFetcher(JsonMapper.builder().build(), Duration.ofMillis(10));
        String base = "http://localhost:" + server.getAddress().getPort();
        compounds = new Compounds(http, base + "/pubchem/cid/", base + "/chebi/");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void recognizesTheCompoundObjects() {
        assertThat(List.of(STERONE, ONLY_MASS, ONLY_PUBCHEM,
                "{\"" + CHEBI + "\": \"http://purl.obolibrary.org/obo/CHEBI_15377\"}"))
                .allMatch(compounds::matches);
    }

    @Test
    void leavesOtherValuesAlone() {
        assertThat(List.of("{}", "{\"id\": \"https://orcid.org/0000-0001\"}", "Dataset",
                "21.T11148/b9b76f887845e32d29f7", "https://pubchem.ncbi.nlm.nih.gov/compound/1108", ""))
                .noneMatch(compounds::matches);
    }

    @Test
    void nameIsThePubchemTitleWithTheMolarMassInParentheses() {
        var props = compounds.enrich(STERONE, compounds.fetch(STERONE));

        assertThat(props.name()).isEqualTo("Sterone-ring (232.4 g/mol)");
        assertThat(props.altNames()).containsExactly("Sterone-ring");
    }

    @Test
    void descriptionIsThePubchemOneFromChebiAndLinksThere() {
        var props = compounds.enrich(STERONE, compounds.fetch(STERONE));

        assertThat(props.description())
                .isEqualTo("Sterone-ring is a steroid. (PubChem: https://pubchem.ncbi.nlm.nih.gov/compound/1108)");
    }

    @Test
    void aCompoundWithoutDescriptionSaysSoAndStillLinks() {
        var props = compounds.enrich(ONLY_PUBCHEM, compounds.fetch(ONLY_PUBCHEM));

        assertThat(props.name()).isEqualTo("2-Ethyl-2-oxazoline");
        assertThat(props.description()).startsWith("A chemical compound; the service has no description of it.")
                .endsWith("(PubChem: https://pubchem.ncbi.nlm.nih.gov/compound/66412)");
    }

    @Test
    void aMolarMassAloneIsTheNameAndGetsAGenericDescription() {
        var entry = compounds.fetch(ONLY_MASS);
        var props = compounds.enrich(ONLY_MASS, entry);

        assertThat(requests).isEmpty();
        assertThat(props.name()).isEqualTo("541.33 g/mol");
        assertThat(props.altNames()).isEmpty();
        assertThat(props.description()).contains("only given by its molar mass of 541.33 g/mol");
    }

    @Test
    void aChebiTermNamesTheCompoundIfPubchemHasNone() {
        String value = "{\"" + MASS + "\": 18.015, \"" + CHEBI + "\": \"http://purl.obolibrary.org/obo/CHEBI_15377\"}";
        var props = compounds.enrich(value, compounds.fetch(value));

        assertThat(props.name()).isEqualTo("water (18.02 g/mol)");
        assertThat(props.description())
                .isEqualTo("An oxygen hydride. (ChEBI: https://www.ebi.ac.uk/chebi/searchId.do?chebiId=CHEBI:15377)");
    }

    @Test
    void bothSourcesGiveBothNamesAndPubchemWins() {
        String value = "{\"" + CHEBI + "\": \"https://purl.obolibrary.org/obo/CHEBI_15377\", \"" + PUBCHEM
                + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/1108\"}";
        var props = compounds.enrich(value, compounds.fetch(value));

        assertThat(props.name()).isEqualTo("Sterone-ring");
        assertThat(props.altNames()).containsExactly("water");
    }

    @Test
    void anEmptyPubchemUrlAndUnknownCompoundsLeaveTheMassAsName() {
        String empty = "{\"" + MASS + "\": 100.5, \"" + PUBCHEM + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/\"}";
        String unknown = "{\"" + MASS + "\": 100.5, \"" + PUBCHEM + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/7\"}";

        assertThat(compounds.enrich(empty, compounds.fetch(empty)).name()).isEqualTo("100.5 g/mol");
        assertThat(compounds.enrich(unknown, compounds.fetch(unknown)).name()).isEqualTo("100.5 g/mol");
    }

    @Test
    void aCompoundNobodyKnowsAndWithoutMassStaysBare() {
        String value = "{\"" + PUBCHEM + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/7\"}";

        assertThat(compounds.enrich(value, compounds.fetch(value)).isEmpty()).isTrue();
    }

    @Test
    void urlsThatAreNotTheCompoundOnesAreNotAsked() {
        String value = "{\"" + PUBCHEM + "\": \"https://example.org/compound/1108\", \"" + CHEBI + "\": 5}";

        assertThat(compounds.fetch(value)).isEmpty();
        assertThat(requests).isEmpty();
    }

    @Test
    void readsPythonStyleQuotes() {
        String value = STERONE.replace('"', '\'');

        assertThat(compounds.enrich(value, compounds.fetch(value)).name()).isEqualTo("Sterone-ring (232.4 g/mol)");
    }

    @Test
    void aValueThatIsNoJsonObjectIsLeftBare() {
        assertThat(compounds.fetch("{not json " + MASS)).isEmpty();
        assertThat(compounds.enrich("x", Map.of()).isEmpty()).isTrue();
        assertThat(compounds.enrich("x", null).isEmpty()).isTrue();
    }

    @Test
    void aFailingServiceIsAnErrorNotAGap() {
        String value = "{\"" + PUBCHEM + "\": \"https://pubchem.ncbi.nlm.nih.gov/compound/403\"}";

        assertThatThrownBy(() -> compounds.fetch(value)).isInstanceOf(HttpFetcher.HttpFetchException.class);
    }

    @Test
    void roundsTheMolarMassToTwoDecimals() {
        assertThat(compounds.enrich("x", Map.of("molarMass", 1109.71084)).name()).isEqualTo("1109.71 g/mol");
        assertThat(compounds.enrich("x", Map.of("molarMass", 160.0)).name()).isEqualTo("160 g/mol");
    }
}
