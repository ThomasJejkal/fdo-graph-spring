package edu.kit.datamanager.fdograph.testing;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.ingest.enrich.Compounds;
import edu.kit.datamanager.fdograph.ingest.enrich.DtrEntries;
import edu.kit.datamanager.fdograph.ingest.enrich.Licenses;
import edu.kit.datamanager.fdograph.ingest.enrich.OBOOntologyTerms;
import edu.kit.datamanager.fdograph.ingest.enrich.Orcids;
import edu.kit.datamanager.fdograph.ingest.enrich.Ror;
import edu.kit.datamanager.fdograph.ingest.enrich.UnescoThesaurus;
import edu.kit.datamanager.fdograph.ingest.enrich.ValueEnricher;
import edu.kit.datamanager.fdograph.ingest.pipeline.Stores;
import edu.kit.datamanager.fdograph.ingest.sssom.SssomReader;
import tools.jackson.databind.json.JsonMapper;

/**
 * The test corpus of three FDOs, copied from the Python project's {@code data/test}: what the
 * stores would hold after gathering, so no test needs the network.
 */
public final class Fixtures {

    public static final String ELEMENTAL_ANALYSIS = "21.T11981/49eba74a-4f36-4a9f-aaa2-ae78a63e8c1a";
    public static final String INDENO_THIOPHENE = "21.T11981/8d07d2ab-8bbd-4948-8d6b-124433f5e0e9";
    public static final String NMR_SPECTROSCOPY = "21.T11981/e7cb30cc-01d7-421e-aff8-7b34325367df";

    public static final String CONTACT = "21.T11148/1a73af9e7ae00182733b";
    public static final String LICENSE_URL = "21.T11148/2f314c8fe5fb6a0063a8";
    public static final String NAME = "21.T11148/6ae999552a0d2dca14d6";
    public static final String NMR_METHOD = "21.T11969/7a19f6d5c8e63dd6bfcb";
    public static final String RESOURCE_TYPE = "21.T11969/b736c3898dd1f6603e2c";
    public static final String NMR_TERM = "http://purl.obolibrary.org/obo/CHMO_0000595";
    /** Employed at RWTH, which the ORCID record identifies by GRID, so nothing is linked. */
    public static final String ORCID = "https://orcid.org/0000-0001-8895-1289";
    /** Employed at RWTH, identified by ROR. */
    public static final String ORCID_AT_RWTH = "https://orcid.org/0000-0002-4354-4353";
    /** A mapping author, employed at AWI, identified by ROR. */
    public static final String AWI_AUTHOR = "https://orcid.org/0000-0002-4366-3088";
    public static final String RWTH = "https://ror.org/04xfq0f34";
    /** Part of the Helmholtz Association. */
    public static final String AWI = "https://ror.org/032e6b942";
    public static final String HELMHOLTZ = "https://ror.org/0281dp749";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private Fixtures() {
    }

    /** The enrichers as the pipeline sees them, sorted by name; none of the tests fetch with them. */
    public static List<ValueEnricher> enrichers() {
        return List.of(new Compounds(null), new DtrEntries(null), new Licenses(null), new OBOOntologyTerms(null), new Orcids(null),
                new Ror(null), new UnescoThesaurus(null)).stream()
                .sorted(Comparator.comparing(ValueEnricher::name))
                .toList();
    }

    public static Stores stores() {
        var records = new LinkedHashMap<String, List<Attr>>();
        for (var pid : load("Records.json").entrySet()) {
            var attrs = new ArrayList<Attr>();
            for (Object pair : (List<?>) pid.getValue()) {
                var cells = (List<?>) pair;
                attrs.add(new Attr((String) cells.get(0), (String) cells.get(1)));
            }
            records.put(pid.getKey(), attrs);
        }
        // every enricher loads the fixture named after it, so a new plugin only needs its own <name>.json here
        var values = new LinkedHashMap<String, Stores.ValueEntry>();
        for (ValueEnricher enricher : enrichers()) {
            load(enricher.name() + ".json").forEach((value, entry) ->
                    values.put(value, new Stores.ValueEntry(enricher, castMap(entry))));
        }
        var infoTypes = new LinkedHashMap<String, Map<String, Object>>();
        load("InfoTypes.json").forEach((term, entry) -> infoTypes.put(term, castMap(entry)));
        return new Stores(records, infoTypes, values);
    }

    public static List<Mapping> mappings() {
        try (InputStream in = open("mappings/Helmholtz-KIP-mappings.tsv")) {
            var lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            return SssomReader.parse(lines, "Helmholtz-KIP-mappings.tsv");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Map<String, Object> load(String file) {
        try (InputStream in = open(file)) {
            return castMap(JSON.readValue(in, Object.class));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object json) {
        return (Map<String, Object>) json;
    }

    private static InputStream open(String file) {
        InputStream in = Fixtures.class.getResourceAsStream("/fixtures/" + file);
        if (in == null) {
            throw new IllegalStateException("Missing fixture " + file);
        }
        return in;
    }
}