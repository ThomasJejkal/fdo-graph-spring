package edu.kit.datamanager.fdograph.api.rdf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.jena.riot.RDFFormat;
import org.springframework.http.MediaType;

/**
 * The RDF syntaxes the export offers, by media type. The first is the default for a client that
 * accepts anything. Each also has a short name, for clients that cannot set an Accept header.
 */
public final class RdfFormats {

    public static final MediaType TURTLE = MediaType.parseMediaType("text/turtle");
    public static final MediaType RDF_XML = MediaType.parseMediaType("application/rdf+xml");
    public static final MediaType JSON_LD = MediaType.parseMediaType("application/ld+json");
    public static final MediaType N_TRIPLES = MediaType.parseMediaType("application/n-triples");
    public static final MediaType N_QUADS = MediaType.parseMediaType("application/n-quads");
    public static final MediaType TRIG = MediaType.parseMediaType("application/trig");
    public static final MediaType RDF_JSON = MediaType.parseMediaType("application/rdf+json");

    private static final Map<MediaType, RDFFormat> FORMATS = new LinkedHashMap<>();
    private static final Map<String, MediaType> SHORT_NAMES = new LinkedHashMap<>();

    static {
        FORMATS.put(TURTLE, RDFFormat.TURTLE_PRETTY);
        FORMATS.put(RDF_XML, RDFFormat.RDFXML_PRETTY);
        FORMATS.put(JSON_LD, RDFFormat.JSONLD_PRETTY);
        FORMATS.put(N_TRIPLES, RDFFormat.NTRIPLES);
        FORMATS.put(N_QUADS, RDFFormat.NQUADS);
        FORMATS.put(TRIG, RDFFormat.TRIG_PRETTY);
        FORMATS.put(RDF_JSON, RDFFormat.RDFJSON);

        SHORT_NAMES.put("ttl", TURTLE);
        SHORT_NAMES.put("rdf", RDF_XML);
        SHORT_NAMES.put("jsonld", JSON_LD);
        SHORT_NAMES.put("nt", N_TRIPLES);
        SHORT_NAMES.put("nq", N_QUADS);
        SHORT_NAMES.put("trig", TRIG);
        SHORT_NAMES.put("rj", RDF_JSON);
    }

    private RdfFormats() {
    }

    public static List<MediaType> mediaTypes() {
        return List.copyOf(FORMATS.keySet());
    }

    public static String[] mediaTypeValues() {
        return FORMATS.keySet().stream().map(MediaType::toString).toArray(String[]::new);
    }

    public static Map<String, MediaType> shortNames() {
        return Map.copyOf(SHORT_NAMES);
    }

    /**
     * The writer for a media type, ignoring parameters such as the charset.
     */
    public static Optional<RDFFormat> formatFor(MediaType mediaType) {
        if (mediaType == null) {
            return Optional.empty();
        }
        return FORMATS.entrySet().stream()
                .filter(entry -> entry.getKey().isCompatibleWith(mediaType) && !mediaType.isWildcardType()
                        && !mediaType.isWildcardSubtype())
                .map(Map.Entry::getValue)
                .findFirst();
    }
}