package edu.kit.datamanager.fdograph.ingest.sssom;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.stream.Stream;

import edu.kit.datamanager.fdograph.core.model.Curie;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import org.yaml.snakeyaml.Yaml;

/**
 * A reader of SSSOM/TSV with the metadata embedded as a {@code #}-prefixed YAML header. This implementation is not
 * a full sssom reader but only evaluated columns needed to build the graph export, i.e., subject, predicate, object,
 * justification, author and date.
 */
public final class SssomReader {

    private static final String ORCID = "https://orcid.org/";
    private static final List<String> REQUIRED = List.of(
            "subject_id", "predicate_id", "object_id", "mapping_justification", "author_id", "mapping_date");

    private SssomReader() {
    }

    /**
     * Read all mappings of  {@code *.tsv} files located in the provided directory. Files are handled in operating
     * system specific order.
     *
     * @param directory The directory containing all tsv files.
     *
     * @return A list of all mappings in all found files.
     */
    public static List<Mapping> readDirectory(Path directory) {
        var mappings = new ArrayList<Mapping>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".tsv")).sorted().toList()) {
                mappings.addAll(read(file));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read mappings in " + directory, e);
        }
        return mappings;
    }

    /**Read all mappings from the provided sssom file.
     *
     * @param file The sssom file.
     *
     * @return The parsed mappings.
     */
    public static List<Mapping> read(Path file) {
        try {
            return parse(Files.readAllLines(file, StandardCharsets.UTF_8), file.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    /**
     * Parse the lined from a sssom file. All lines are previously read from source, while source is only provided
     * for logging reasons.
     *
     * @param lines  All contents of source.
     * @param source The source filename.
     * @return A list of parsed mappings.
     */
    public static List<Mapping> parse(List<String> lines, String source) {
        //separate header from contents
        var header = new StringBuilder();
        var rows = new ArrayList<String>();
        for (String line : lines) {
            if (line.startsWith("#")) {
                header.append(line.substring(1)).append('\n');
            } else if (!line.isBlank()) {
                rows.add(line);
            }
        }
        //load metadata and prefixMap
        Map<String, Object> metadata = loadMetadata(header.toString(), source);
        Map<String, String> prefixMap = prefixMap(metadata, source);
        if (rows.isEmpty()) {
            return List.of();
        }

        //Go though the first content row and check for all required columns
        List<String> columns = List.of(rows.getFirst().split("\t", -1));
        for (String required : REQUIRED) {
            if (!columns.contains(required) && !metadata.containsKey(required)) {
                throw new IllegalArgumentException("%s: column %s is missing".formatted(source, required));
            }
        }

        //build mappings from content rows
        var mappings = new ArrayList<Mapping>();
        for (int i = 1; i < rows.size(); i++) {
            String[] cells = rows.get(i).split("\t", -1);
            var row = new HashMap<String, String>();
            for (int c = 0; c < columns.size() && c < cells.length; c++) {
                row.put(columns.get(c), cells[c].strip());
            }
            try {
                mappings.add(toMapping(row, metadata, prefixMap));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("%s, row %d: %s".formatted(source, i, e.getMessage()), e);
            }
        }
        return mappings;
    }

    /**
     * Transform the provided row into a new mapping. In addition, metadata and prefixMap are provided.
     *
     * @param row       The contents of a single row.
     * @param metadata  The sssom metadata obtained from the header.
     * @param prefixMap The map of all supported prefixes.
     * @return The new mapping.
     */
    private static Mapping toMapping(Map<String, String> row, Map<String, Object> metadata, Map<String, String> prefixMap) {
        String author = first(value(row, metadata, "author_id"));
        if (!author.startsWith(ORCID)) {
            throw new IllegalArgumentException("author_id must be an ORCID iri, was " + author);
        }
        return new Mapping(
                Curie.parse(require(row, "subject_id"), prefixMap),
                require(row, "predicate_id"),
                Curie.parse(require(row, "object_id"), prefixMap),
                value(row, metadata, "mapping_justification"),
                author,
                value(row, metadata, "mapping_date"));
    }

    /**
     * Check the row content map for a value in the provided column to be present.
     *
     * @param row    The column-value map of a single row.
     * @param column The column name to search for.
     * @return The value if column was found, IllegalArgumentException otherwise.
     */
    private static String require(Map<String, String> row, String column) {
        String value = row.get(column);
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(column + " is empty");
        }
        return value;
    }

    /**
     * A cell, or else the mapping set's own value, which SSSOM propagates to every mapping.
     *
     * @param row The value-column map of a single row.
     * @param metadata The metadata of the sssom file.
     * @param column The name of the column to obtain the value for.
     *
     * @return The value in column or an inherited value based on the mapping set.
     */
    private static String value(Map<String, String> row, Map<String, Object> metadata, String column) {
        String value = row.get(column);
        if (value != null && !value.isEmpty()) {
            return value;
        }
        Object inherited = metadata.get(column);
        if (inherited instanceof List<?> list && !list.isEmpty()) {
            inherited = list.getFirst();
        }
        if (inherited == null) {
            throw new IllegalArgumentException(column + " is empty");
        }
        return text(inherited);
    }

    /**
     * Return the first value of a multivalued cell, which separates its values with a pipe.
     *
     * @param cell The potentially multivalued cell.
     *
     * @return The first value of the cell.
     */
    private static String first(String cell) {
        int pipe = cell.indexOf('|');
        return (pipe < 0 ? cell : cell.substring(0, pipe)).strip();
    }

    /**Load the sssom metadata from the provided header as yaml string.
     *
     * @param yaml The header as string.
     * @param source The source filename for logging.
     *
     * @return A map containing all header metadata.
     */
    private static Map<String, Object> loadMetadata(String yaml, String source) {
        if (yaml.isBlank()) {
            return Map.of();
        }
        Object loaded = new Yaml().load(yaml);
        if (loaded instanceof Map<?, ?> map) {
            var metadata = new LinkedHashMap<String, Object>();
            map.forEach((key, value) -> metadata.put(String.valueOf(key), value));
            return metadata;
        }
        throw new IllegalArgumentException(source + ": the # header is not a YAML mapping");
    }

    /**Load the prefix map from the provided metadata.
     *
     * @param metadata The metadata map obtained from the sssom header.
     * @param source The source filename for logging purposes.
     *
     * @return A hash-value map containing the prefix and the namespace.
     */
    private static Map<String, String> prefixMap(Map<String, Object> metadata, String source) {
        if (!(metadata.get("curie_map") instanceof Map<?, ?> curieMap)) {
            throw new IllegalArgumentException(source + ": the header has no curie_map");
        }
        var prefixes = new LinkedHashMap<String, String>();
        curieMap.forEach((prefix, namespace) -> prefixes.put(
                String.valueOf(prefix).toLowerCase(Locale.ROOT), String.valueOf(namespace)));
        return prefixes;
    }

    /**
     * Obtain the text representation of a value, which is either already a string or a date. In the later case,
     * the date is formatted and returned as string.
     *
     * @param value The value, which is either string or date.
     *
     * @return Either the unchanged value or the date value formatted as string.
     */
    private static String text(Object value) {
        if (value instanceof Date date) {
            var format = new SimpleDateFormat("yyyy-MM-dd");
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format.format(date);
        }
        return String.valueOf(value);
    }
}