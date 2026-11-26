package edu.kit.datamanager.fdograph.ingest.pipeline;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.graph.GraphWriter;
import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.core.model.Curie;
import edu.kit.datamanager.fdograph.core.model.Enrichment;
import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.core.model.Props;

/**
 * Blows the corpus up, {@code scale} times along two axes at once.
 *
 * <p>Islands: every term copied, so each island is a disjoint data space with its own vocabulary.
 * Its searchable text too: every word tagged, so a search for one island's words finds no other.
 * Copies: within an island only the FDOs copied, so they share its attributes and hubs grow.
 * Index 0 keeps the original terms, so scale 1 is the corpus itself.
 */
public final class Scaler {

    private static final Pattern WORD = Pattern.compile("\\w+", Pattern.UNICODE_CHARACTER_CLASS);

    private Scaler() {
    }

    public record ScaledFdos(List<String> pids, Map<String, List<Attr>> records, Enrichment enrichment) {
    }

    public record ScaledMappings(List<Mapping> mappings, Enrichment enrichment) {
    }

    private static String suffix(String tag, int index) {
        return index == 0 ? "" : "~" + tag + index;
    }

    /** A distinct token to the fulltext index, and more than fuzzy search's 2 edits away. */
    static String tag(String text, int island) {
        return island == 0 ? text : WORD.matcher(text).replaceAll(word -> word.group() + "zz" + island);
    }

    private static Props tagProps(Props props, int island) {
        return new Props(
                props.name() == null ? null : tag(props.name(), island),
                props.altNames().stream().map(name -> tag(name, island)).toList(),
                props.description() == null ? null : tag(props.description(), island));
    }

    private static Map<String, Props> islandProps(Map<String, Props> props, int island) {
        String suffix = suffix("i", island);
        var scaled = new LinkedHashMap<String, Props>();
        props.forEach((term, termProps) -> scaled.put(term + suffix, tagProps(termProps, island)));
        return scaled;
    }

    /** The links of an island: its own copy of each source, linking to its own copy of each target. */
    private static void islandLinks(
            Map<String, List<Link>> links, int island, Map<String, List<Link>> scaled) {
        String suffix = suffix("i", island);
        links.forEach((source, targets) -> scaled.put(source + suffix,
                targets.stream().map(link -> new Link(link.relation(), link.target() + suffix)).toList()));
    }

    /** The values' props, literals included: write would name them after their term. */
    private static Map<String, Props> withLiterals(
            List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment) {
        var values = new LinkedHashMap<>(enrichment.values());
        for (String pid : fdoPids) {
            for (Attr attr : records.get(pid)) {
                if (values.get(attr.value()).isEmpty()) {
                    values.put(attr.value(), GraphWriter.literalProps(enrichment.infoType(attr.infoType()), attr.value()));
                }
            }
        }
        return values;
    }

    public static ScaledFdos scaleFdos(
            List<String> fdoPids, Map<String, List<Attr>> records, Enrichment enrichment, int scale) {
        var pids = new ArrayList<String>();
        var scaledRecords = new LinkedHashMap<String, List<Attr>>();
        var infoTypes = new LinkedHashMap<String, Props>();
        var values = new LinkedHashMap<String, Props>();
        var links = new LinkedHashMap<String, List<Link>>();
        var literalValues = withLiterals(fdoPids, records, enrichment);
        for (int island = 0; island < scale; island++) {
            String islandSuffix = suffix("i", island);
            infoTypes.putAll(islandProps(enrichment.infoTypes(), island));
            values.putAll(islandProps(literalValues, island));
            islandLinks(enrichment.links(), island, links);
            for (String pid : fdoPids) {
                // a value that is another FDO's pid stays a link within the island
                var record = records.get(pid).stream()
                        .map(attr -> new Attr(attr.infoType() + islandSuffix, attr.value() + islandSuffix))
                        .toList();
                for (int copy = 0; copy < scale; copy++) {
                    String scaledPid = pid + islandSuffix + suffix("c", copy);
                    pids.add(scaledPid);
                    scaledRecords.put(scaledPid, record);
                }
            }
        }
        return new ScaledFdos(pids, scaledRecords, new Enrichment(infoTypes, values, links));
    }

    private static Curie suffixCurie(Curie curie, String suffix) {
        return new Curie(curie.curie() + suffix, curie.prefix(), curie.name() + suffix, curie.namespace());
    }

    /** Only islands: mappings are vocabulary, which copies within an island share. */
    public static ScaledMappings scaleMappings(List<Mapping> mappings, Enrichment enrichment, int scale) {
        var scaled = new ArrayList<Mapping>();
        var infoTypes = new LinkedHashMap<String, Props>();
        var values = new LinkedHashMap<String, Props>();
        var links = new LinkedHashMap<String, List<Link>>();
        for (int island = 0; island < scale; island++) {
            String islandSuffix = suffix("i", island);
            infoTypes.putAll(islandProps(enrichment.infoTypes(), island));
            values.putAll(islandProps(enrichment.values(), island));
            islandLinks(enrichment.links(), island, links);
            for (Mapping mapping : mappings) {
                scaled.add(new Mapping(
                        suffixCurie(mapping.subject(), islandSuffix),
                        mapping.predicate(),
                        suffixCurie(mapping.object(), islandSuffix),
                        mapping.mappingJustification(),
                        mapping.author() + islandSuffix,
                        mapping.mappingDate()));
            }
        }
        return new ScaledMappings(scaled, new Enrichment(infoTypes, values, links));
    }
}