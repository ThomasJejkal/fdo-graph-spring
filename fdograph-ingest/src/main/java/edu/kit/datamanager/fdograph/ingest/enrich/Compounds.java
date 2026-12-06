package edu.kit.datamanager.fdograph.ingest.enrich;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Names and descriptions of the values of the {@code Compound} type {@code 21.T11969/d15381199a44a16dc88d}. Such a
 * value is a JSON object with any of a molar mass (g/mol), the URL of a ChEBI term and the URL of a PubChem compound:
 * <pre>{"21.T11969/6c4d3deac9a49b65886a": 232.4, "21.T11969/f9cb9b53273ce0da7739": "https://pubchem.ncbi.nlm.nih.gov/compound/1108"}</pre>
 *
 * <p>The name is the compound's name, the PubChem title, else the ChEBI name, followed by the molar mass in
 * parentheses. A value with only a molar mass has it as name. The description is PubChem's (the one from ChEBI if
 * it has one), else ChEBI's definition, and links to where it is from.
 */
@Component
public class Compounds implements ValueEnricher {

    static final String MOLAR_MASS = "21.T11969/6c4d3deac9a49b65886a";
    static final String CHEBI_URL = "21.T11969/2d73f89f4c5b50db60b4";
    static final String PUBCHEM_URL = "21.T11969/f9cb9b53273ce0da7739";

    private static final Pattern CHEBI = Pattern.compile("^https?://purl\\.obolibrary\\.org/obo/CHEBI_(\\d+)$");
    private static final Pattern PUBCHEM = Pattern.compile("^https?://pubchem\\.ncbi\\.nlm\\.nih\\.gov/compound/(\\d+)$");

    private static final int BAD_REQUEST = 400;
    private static final int NOT_FOUND = 404;
    private static final String UNIT = "g/mol";
    private static final String PUBCHEM_API = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/cid/";
    private static final String CHEBI_API = "https://www.ebi.ac.uk/chebi/backend/api/public/compound/";
    private static final String PUBCHEM_PAGE = "https://pubchem.ncbi.nlm.nih.gov/compound/";
    private static final String CHEBI_PAGE = "https://www.ebi.ac.uk/chebi/searchId.do?chebiId=CHEBI:";
    private static final String PREFERRED_SOURCE = "ChEBI";

    private final HttpFetcher http;
    private final String pubchemApi;
    private final String chebiApi;

    @Autowired
    public Compounds(HttpFetcher http) {
        this(http, PUBCHEM_API, CHEBI_API);
    }

    public Compounds(HttpFetcher http, String pubchemApi, String chebiApi) {
        this.http = http;
        this.pubchemApi = pubchemApi;
        this.chebiApi = chebiApi;
    }

    /** PubChem asks for no more than five requests a second. */
    @Override
    public int threads() {
        return 1;
    }

    /** PubChem and ChEBI refine descriptions and names slowly; ChEBI releases monthly. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(30);
    }

    @Override
    public boolean matches(String term) {
        if (term == null || !term.stripLeading().startsWith("{")) {
            return false;
        }
        return term.contains(MOLAR_MASS) || term.contains(CHEBI_URL) || term.contains(PUBCHEM_URL);
    }

    /**
     * Reads the value and asks PubChem and ChEBI about the compound it points at. A compound they do not know leaves
     * out their part; a value with just a molar mass needs no request.
     */
    @Override
    public Map<String, Object> fetch(String term) {
        var value = parse(term);
        var entry = new LinkedHashMap<String, Object>();
        if (value.get(MOLAR_MASS) instanceof Number mass && Double.isFinite(mass.doubleValue())
                && mass.doubleValue() >= 0) {
            entry.put("molarMass", mass.doubleValue());
        }
        String chebi = id(CHEBI, value.get(CHEBI_URL));
        if (chebi != null) {
            entry.put("chebiId", chebi);
            fromChebi(chebi, entry);
        }
        String pubchem = id(PUBCHEM, value.get(PUBCHEM_URL));
        if (pubchem != null) {
            entry.put("pubchemId", pubchem);
            fromPubchem(pubchem, entry);
        }
        return entry;
    }

    private Map<String, Object> parse(String term) {
        for (String candidate : List.of(term, term.replace('\'', '"'))) { // the Python project wrote single quotes
            try {
                return http.parseObject(candidate);
            } catch (RuntimeException e) {
                // try the next reading
            }
        }
        return Map.of();
    }

    private static String id(Pattern pattern, Object url) {
        if (url instanceof String text) {
            var matcher = pattern.matcher(text.strip());
            if (matcher.matches()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    private void fromChebi(String id, Map<String, Object> entry) {
        var body = getOrNull(chebiApi + id + "/");
        if (body == null) {
            return;
        }
        putText(entry, "chebiName", body.get("name"));
        putText(entry, "chebiDefinition", body.get("definition"));
    }

    /** The first information has the title, the others each a description with the source it is from. */
    private void fromPubchem(String id, Map<String, Object> entry) {
        var body = getOrNull(pubchemApi + id + "/description/JSON");
        if (body == null || !(body.get("InformationList") instanceof Map<?, ?> list)
                || !(list.get("Information") instanceof List<?> items)) {
            return;
        }
        String chosen = null;
        String source = null;
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> information)) {
                continue;
            }
            if (!entry.containsKey("pubchemTitle")) {
                putText(entry, "pubchemTitle", information.get("Title"));
            }
            if (information.get("Description") instanceof String text && !text.isBlank()) {
                boolean preferred = PREFERRED_SOURCE.equals(information.get("DescriptionSourceName"));
                if (chosen == null || preferred && !PREFERRED_SOURCE.equals(source)) {
                    chosen = text.strip();
                    source = (String) information.get("DescriptionSourceName");
                }
            }
        }
        if (chosen != null) {
            entry.put("pubchemDescription", chosen);
        }
    }

    /** A compound the service does not know is no failure: it is just not described. */
    private Map<String, Object> getOrNull(String url) {
        var response = http.get(url, Map.of("Accept", "application/json"));
        if (response.status() == NOT_FOUND || response.status() == BAD_REQUEST) {
            return null;
        }
        if (response.isError()) {
            throw new HttpFetcher.HttpFetchException(url, response);
        }
        return http.parseObject(response.body());
    }

    private static void putText(Map<String, Object> entry, String key, Object text) {
        if (text instanceof String s && !s.isBlank()) {
            entry.put(key, s.strip());
        }
    }

    @Override
    public Props enrich(String term, Map<String, Object> entry) {
        if (entry == null || entry.isEmpty()) {
            return Props.EMPTY;
        }
        String chebi = text(entry.get("chebiName"));
        String pubchem = text(entry.get("pubchemTitle"));
        String compound = pubchem != null ? pubchem : chebi;
        String mass = entry.get("molarMass") instanceof Number n ? mass(n.doubleValue()) : null;
        if (compound == null && mass == null) {
            return Props.EMPTY;
        }
        String name = compound == null ? mass : mass == null ? compound : "%s (%s)".formatted(compound, mass);
        var alternatives = new ArrayList<String>();
        alternatives.add(pubchem);
        alternatives.add(chebi);
        return Props.of(name, alternatives, description(entry, compound, mass));
    }

    private static String description(Map<String, Object> entry, String compound, String mass) {
        String pubchemLink = entry.get("pubchemId") == null ? null : PUBCHEM_PAGE + entry.get("pubchemId");
        String chebiLink = entry.get("chebiId") == null ? null : CHEBI_PAGE + entry.get("chebiId");
        String fromPubchem = text(entry.get("pubchemDescription"));
        String fromChebi = text(entry.get("chebiDefinition"));
        if (fromPubchem != null && pubchemLink != null) {
            return cited(fromPubchem, "PubChem", pubchemLink);
        }
        if (fromChebi != null && chebiLink != null) {
            return cited(fromChebi, "ChEBI", chebiLink);
        }
        String source = pubchemLink != null ? "PubChem" : "ChEBI";
        String link = pubchemLink != null ? pubchemLink : chebiLink;
        if (link != null) {
            return cited(compound != null ? "A chemical compound; the service has no description of it."
                    : "A chemical compound that the service does not know.", source, link);
        }
        return "A substance that is only given by its molar mass of %s; the record does not say which compound it is."
                .formatted(mass);
    }

    private static String cited(String text, String source, String link) {
        return "%s (%s: %s)".formatted(text, source, link);
    }

    /** The molar mass with two decimals at most, as the records carry the full precision of a calculation. */
    private static String mass(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                + " " + UNIT;
    }

    private static String text(Object value) {
        return value instanceof String s && !s.isBlank() ? s : null;
    }
}
