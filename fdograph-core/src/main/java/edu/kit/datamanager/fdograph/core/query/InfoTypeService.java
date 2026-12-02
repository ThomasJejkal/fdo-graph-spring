package edu.kit.datamanager.fdograph.core.query;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Results.GraphEdge;
import edu.kit.datamanager.fdograph.core.model.Results.GraphNode;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeSummary;
import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.Neighborhood;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import org.springframework.stereotype.Service;

@Service
public class InfoTypeService {

    public static final String KIND_INFO_TYPE = "info-type";
    public static final String KIND_PROPERTY = "property";

    /** How many types a neighborhood holds at most, as one around a broad property such as a schema.org one is huge. */
    public static final int MAX_NEIGHBORHOOD = 150;
    public static final int MAX_DEPTH = 3;

    /** The order of the info type list. */
    public enum Sort {
        /** Most used first. */
        USAGE,
        NAME,
        /** Most mappings first. */
        MAPPINGS
    }

    private static final String SUMMARIES = """
            MATCH (t:InfoType)
            WHERE $pid IS NULL OR t.pid = $pid
            RETURN t.pid AS pid,
                   t.name AS name,
                   t.description AS description,
                   t.alt_names AS alt_names,
                   CASE WHEN t:Property THEN 'property' ELSE 'info-type' END AS kind,
                   count { (t) <-[:HAS_SUBJECT|HAS_OBJECT]- (:Mapping) } AS mappings,
                   count { (t) -[:SUBSUMES]-> () } AS subsumes,
                   count { (t) <-[:SUBSUMES]- () } AS subsumed_by
            """;

    private final Neo4jGraph graph;
    private final TypeUsage usage;

    public InfoTypeService(Neo4jGraph graph, TypeUsage usage) {
        this.graph = graph;
        this.usage = usage;
    }

    /**
     * List the info types and mapping targets with how much they are used and mapped. There are few of them in
     * comparison to FDOs, so they are filtered and ordered here instead of by the database.
     *
     * @param text Only types having this in PID, name, alternative names or description, ignoring case.
     * @param kind {@link #KIND_INFO_TYPE} or {@link #KIND_PROPERTY} or null for both.
     * @param mapped True for types taking part in a mapping, false for those that do not, null for both.
     * @param used True for types FDOs are written with, false for those no FDO carries, null for both.
     * @param sort The order of the types, ties broken by PID.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return The requested page of info types, with the number of all that matched.
     */
    public Page<InfoTypeSummary> listInfoTypes(
            String text, String kind, Boolean mapped, Boolean used, Sort sort, long skip, long limit) {
        String needle = text == null || text.isBlank() ? null : text.strip().toLowerCase(Locale.ROOT);
        var all = summaries(null).stream()
                .filter(type -> kind == null || kind.equals(type.kind()))
                .filter(type -> mapped == null || mapped == (type.mappings() > 0))
                .filter(type -> used == null || used == (type.fdoCount() > 0))
                .filter(type -> needle == null || matches(type, needle))
                .sorted(order(sort).thenComparing(InfoTypeSummary::pid))
                .toList();
        int from = (int) Math.min(skip, all.size());
        int to = (int) Math.min(from + limit, all.size());
        return new Page<>(all.size(), true, all.subList(from, to));
    }

    /** One info type with its usage, or empty if the graph does not know it. */
    public Optional<InfoTypeSummary> inspectInfoType(String pid) {
        return summaries(pid).stream().findFirst();
    }

    private List<InfoTypeSummary> summaries(String pid) {
        var used = usage.all();
        var parameters = new java.util.HashMap<String, Object>();
        parameters.put("pid", pid);
        return graph.query(SUMMARIES, parameters).stream().map(row -> {
            var type = used.getOrDefault((String) row.get("pid"), TypeUsage.Usage.NONE);
            return new InfoTypeSummary(
                    (String) row.get("pid"), (String) row.get("name"), (String) row.get("description"),
                    strings(row.get("alt_names")), (String) row.get("kind"), type.fdos(), type.values(),
                    ((Number) row.get("mappings")).longValue(), ((Number) row.get("subsumes")).longValue(),
                    ((Number) row.get("subsumed_by")).longValue());
        }).toList();
    }

    private static boolean matches(InfoTypeSummary type, String needle) {
        return contains(type.pid(), needle) || contains(type.name(), needle) || contains(type.description(), needle)
                || type.altNames().stream().anyMatch(alt -> contains(alt, needle));
    }

    private static boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static Comparator<InfoTypeSummary> order(Sort sort) {
        return switch (sort == null ? Sort.USAGE : sort) {
            case USAGE -> Comparator.comparingLong(InfoTypeSummary::fdoCount).reversed();
            case MAPPINGS -> Comparator.comparingLong(InfoTypeSummary::mappings).reversed();
            case NAME -> Comparator.comparing(
                    (InfoTypeSummary type) -> (type.name() == null ? type.pid() : type.name()).toLowerCase(Locale.ROOT));
        };
    }

    /**
     * The info types connected to the given one by mappings, up to {@code depth} mappings away, and the mappings
     * between all of them. A type is connected to both subject and object of its mappings. The neighborhood holds at
     * most {@link #MAX_NEIGHBORHOOD} types, nearest first.
     *
     * @param pid The PID of the info type in the middle.
     * @param depth The number of mappings to follow, between 1 and {@link #MAX_DEPTH}.
     *
     * @return The neighborhood, empty if the graph does not know the type.
     */
    public Optional<Neighborhood> inspectNeighborhood(String pid, int depth) {
        if (graph.query("MATCH (t:InfoType {pid: $pid}) RETURN t.pid AS pid", Map.of("pid", pid)).isEmpty()) {
            return Optional.empty();
        }
        var nodes = new LinkedHashSet<String>();
        nodes.add(pid);
        var frontier = List.of(pid);
        boolean truncated = false;
        for (int level = 0; level < Math.min(depth, MAX_DEPTH) && !frontier.isEmpty(); level++) {
            var next = new ArrayList<String>();
            for (var edge : edges(frontier)) {
                for (String end : List.of(edge.source(), edge.target())) {
                    if (nodes.contains(end)) {
                        continue;
                    }
                    if (nodes.size() >= MAX_NEIGHBORHOOD) {
                        truncated = true;
                    } else {
                        nodes.add(end);
                        next.add(end);
                    }
                }
            }
            frontier = next;
        }
        // edges between types found on different levels, and between those on the last one
        var edges = edges(List.copyOf(nodes)).stream()
                .filter(edge -> nodes.contains(edge.source()) && nodes.contains(edge.target()))
                .toList();
        return Optional.of(new Neighborhood(pid, truncated, nodeInfo(nodes), edges));
    }

    private List<GraphEdge> edges(List<String> pids) {
        return graph.query("""
                UNWIND $pids AS pid
                MATCH (s:InfoType {pid: pid}) <-[:HAS_SUBJECT]- (m:Mapping) -[:HAS_OBJECT]-> (o:InfoType)
                RETURN s.pid AS source, o.pid AS target, m.predicate AS predicate
                UNION
                UNWIND $pids AS pid
                MATCH (o:InfoType {pid: pid}) <-[:HAS_OBJECT]- (m:Mapping) -[:HAS_SUBJECT]-> (s:InfoType)
                RETURN s.pid AS source, o.pid AS target, m.predicate AS predicate
                """, Map.of("pids", pids)).stream().map(row -> new GraphEdge(
                (String) row.get("source"), (String) row.get("target"), (String) row.get("predicate"))).toList();
    }

    private List<GraphNode> nodeInfo(Set<String> pids) {
        var used = usage.all();
        var info = new java.util.HashMap<String, GraphNode>();
        for (var row : graph.query("""
                UNWIND $pids AS pid
                MATCH (t:InfoType {pid: pid})
                RETURN t.pid AS pid, coalesce(t.name, t.pid) AS label,
                       CASE WHEN t:Property THEN 'property' ELSE 'info-type' END AS kind
                """, Map.of("pids", List.copyOf(pids)))) {
            String pid = (String) row.get("pid");
            info.put(pid, new GraphNode(pid, (String) row.get("label"), (String) row.get("kind"),
                    used.getOrDefault(pid, TypeUsage.Usage.NONE).fdos()));
        }
        return pids.stream().map(info::get).filter(java.util.Objects::nonNull).toList();
    }

    /** Obtain all mappings an info type takes part in, whether as subject or as object. There is currently no
     * limitation for the number of obtained mappings. By default, Neo4J will fetch ALL rows matching the query.
     *
     * @TODO Add limit if required.
     *
     * @param pid The PID of the info type.
     *
     * @return A list of mapping rows containing subject_id, subject_label, predicate_id, object_id, object_label,
     * mapping_justification, mapping_date, author_id, and author_label.
     */
    public List<MappingRow> inspectMappings(String pid) {
        var rows = graph.query("""
                MATCH (infoTypeNode:InfoType {pid: $pid})
                MATCH (mappingNode:Mapping) -[:HAS_SUBJECT|HAS_OBJECT]-> (infoTypeNode)
                MATCH (subject) <-[:HAS_SUBJECT]- (mappingNode) -[:HAS_OBJECT]-> (object)
                MATCH (mappingNode) -[:HAS_AUTHOR]-> (author:Value)
                RETURN subject.pid AS subject_id,
                       subject.name AS subject_label,
                       mappingNode.predicate AS predicate_id,
                       object.pid AS object_id,
                       object.name AS object_label,
                       mappingNode.mapping_justification AS mapping_justification,
                       mappingNode.mapping_date AS mapping_date,
                       author.raw_value AS author_id,
                       author.name AS author_label
                """, Map.of("pid", pid));
        return rows.stream().map(r -> new MappingRow(
                (String) r.get("subject_id"), (String) r.get("subject_label"),
                (String) r.get("predicate_id"), (String) r.get("object_id"),
                (String) r.get("object_label"), (String) r.get("mapping_justification"),
                (String) r.get("mapping_date"), (String) r.get("author_id"),
                (String) r.get("author_label"))).toList();
    }

    /** Return a list of values the provided info type refers to. The results are sorted by occurrence.
     *
     * @param pid The PID of the info type.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return A list of ValueRow objects containing raw_value, name, and occurrences of associated value nodes.
     */
    public List<ValueRow> inspectValues(String pid, long skip, long limit) {
        return inspectValues(pid, null, skip, limit);
    }

    /**
     * Like {@link #inspectValues(String, long, long)}, restricted to the values containing the given text in their
     * value or name, ignoring case, which is what a search box over the values of a type asks for.
     *
     * @param pid The PID of the info type.
     * @param text The text to look for, or null for all values.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return A list of ValueRow objects, the most used first.
     */
    public List<ValueRow> inspectValues(String pid, String text, long skip, long limit) {
        var parameters = new java.util.HashMap<String, Object>();
        parameters.put("pid", pid);
        parameters.put("text", text == null || text.isBlank() ? null : text.strip());
        parameters.put("limit", limit);
        parameters.put("skip", skip);
        var rows = graph.query("""
                MATCH (:InfoType { pid: $pid }) <-[:HAS_TYPE]- (attr) -[:HAS_VALUE]-> (value:Value)
                WHERE $text IS NULL
                   OR toLower(value.raw_value) CONTAINS toLower($text)
                   OR toLower(coalesce(value.name, '')) CONTAINS toLower($text)
                RETURN value.raw_value AS raw_value,
                       value.name AS name,
                       count { (attr) <-[:HAS_ATTR]- () } AS occurrences
                ORDER BY occurrences DESC, raw_value
                SKIP $skip
                LIMIT $limit
                """, parameters);
        return rows.stream().map(r -> new ValueRow(
                (String) r.get("raw_value"), (String) r.get("name"),
                ((Number) r.get("occurrences")).longValue())).toList();
    }

    private static List<String> strings(Object list) {
        if (!(list instanceof List<?> items)) {
            return List.of();
        }
        return items.stream().map(String::valueOf).toList();
    }
}
