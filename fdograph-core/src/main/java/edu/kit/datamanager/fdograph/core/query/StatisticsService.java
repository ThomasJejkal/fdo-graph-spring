package edu.kit.datamanager.fdograph.core.query;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.FdoGraphProperties;
import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Entities;
import edu.kit.datamanager.fdograph.core.model.Results.InfoTypeUsage;
import edu.kit.datamanager.fdograph.core.model.Results.Overview;
import edu.kit.datamanager.fdograph.core.model.Results.RelationshipCount;
import org.springframework.stereotype.Service;

/**
 * What the graph holds as a whole. Counting takes a while on a big graph, so the result is reused for
 * {@link FdoGraphProperties#statisticsTtl()}.
 */
@Service
public class StatisticsService {

    private static final int TOP = 8;
    private static final Pattern SAFE_TYPE = Pattern.compile("[A-Za-z0-9_]+");

    private final Neo4jGraph graph;
    private final InfoTypeService infoTypes;
    private final EntityService entities;
    private final TypeUsage usage;
    private final Cached<Overview> overview;

    public StatisticsService(Neo4jGraph graph, InfoTypeService infoTypes, EntityService entities, TypeUsage usage,
            FdoGraphProperties properties) {
        this.graph = graph;
        this.infoTypes = infoTypes;
        this.entities = entities;
        this.usage = usage;
        this.overview = new Cached<>(properties.statisticsTtl(), this::compute);
    }

    public Overview overview() {
        return overview.get();
    }

    private Overview compute() {
        long fdos = count("MATCH (n:FDO) RETURN count(n) AS n");
        long values = count("MATCH (n:Value) RETURN count(n) AS n") - fdos;
        long properties = count("MATCH (n:Property) RETURN count(n) AS n");
        long attributes = count("MATCH (n:Attribute) RETURN count(n) AS n");
        long attributeLinks = count("MATCH () -[r:HAS_ATTR]-> () RETURN count(r) AS n");
        long mappings = count("MATCH (n:Mapping) RETURN count(n) AS n");
        long people = count("MATCH (n:Value) WHERE n.raw_value STARTS WITH $prefix RETURN count(n) AS n",
                Entities.ORCID);
        long organizations = count("MATCH (n:Value) WHERE n.raw_value STARTS WITH $prefix RETURN count(n) AS n",
                Entities.ROR);
        long fdoReferences = count("""
                MATCH (:FDO) -[:HAS_ATTR]-> (:Attribute) -[:HAS_VALUE]-> (:FDO)
                RETURN count(*) AS n
                """);

        var used = usage.all();
        var mapped = mappedInfoTypes();
        long usedTypes = used.entrySet().stream().filter(type -> type.getValue().fdos() > 0).count();
        long mappedTypes = used.entrySet().stream()
                .filter(type -> type.getValue().fdos() > 0 && mapped.contains(type.getKey())).count();
        long typeUses = used.values().stream().mapToLong(TypeUsage.Usage::fdos).sum();
        long mappedTypeUses = used.entrySet().stream().filter(type -> mapped.contains(type.getKey()))
                .mapToLong(type -> type.getValue().fdos()).sum();
        var clusters = clusterSizes();

        var top = infoTypes.listInfoTypes(null, InfoTypeService.KIND_INFO_TYPE, null, true,
                InfoTypeService.Sort.USAGE, 0, TOP).items().stream()
                .map(type -> new InfoTypeUsage(type.pid(), type.name() == null ? type.pid() : type.name(),
                        type.fdoCount(), type.mappings() > 0)).toList();

        return new Overview(fdos, usedTypes, mappedTypes, typeUses, mappedTypeUses, properties, attributes,
                attributeLinks, values, mappings, people, organizations, fdoReferences, clusters.size(),
                clusters.stream().mapToLong(Long::longValue).max().orElse(0), relationships(), top,
                entities.topPeople(TOP), entities.topOrganizations(TOP), Instant.now().toString());
    }

    private long count(String cypher) {
        return count(cypher, null);
    }

    private long count(String cypher, String prefix) {
        var rows = prefix == null ? graph.query(cypher) : graph.query(cypher, Map.of("prefix", prefix));
        return ((Number) rows.getFirst().get("n")).longValue();
    }

    /** The count of every relationship type, from the database's count store instead of a scan of all of them. */
    private List<RelationshipCount> relationships() {
        var counts = new ArrayList<RelationshipCount>();
        for (var row : graph.query("CALL db.relationshipTypes() YIELD relationshipType RETURN relationshipType")) {
            String type = (String) row.get("relationshipType");
            if (SAFE_TYPE.matcher(type).matches()) {
                counts.add(new RelationshipCount(type, count("MATCH () -[r:`" + type + "`]-> () RETURN count(r) AS n")));
            }
        }
        counts.sort(Comparator.comparingLong(RelationshipCount::count).reversed()
                .thenComparing(RelationshipCount::type));
        return counts;
    }

    private java.util.Set<String> mappedInfoTypes() {
        var mapped = new java.util.HashSet<String>();
        for (var row : graph.query("""
                MATCH (t:InfoType) <-[:HAS_SUBJECT|HAS_OBJECT]- (:Mapping)
                RETURN DISTINCT t.pid AS pid
                """)) {
            mapped.add((String) row.get("pid"));
        }
        return mapped;
    }

    /** The sizes of the groups of info types that mappings connect. */
    private List<Long> clusterSizes() {
        // union-find: every type starts as the root of its own group
        var parent = new HashMap<String, String>();
        for (var row : graph.query("""
                MATCH (s:InfoType) <-[:HAS_SUBJECT]- (:Mapping) -[:HAS_OBJECT]-> (o:InfoType)
                RETURN DISTINCT s.pid AS source, o.pid AS target
                """)) {
            String a = root(parent, (String) row.get("source"));
            String b = root(parent, (String) row.get("target"));
            if (!a.equals(b)) {
                parent.put(a, b);
            }
        }
        var sizes = new HashMap<String, Long>();
        for (String node : List.copyOf(parent.keySet())) {
            sizes.merge(root(parent, node), 1L, Long::sum);
        }
        return sizes.values().stream().filter(size -> size > 1).toList();
    }

    private static String root(Map<String, String> parent, String node) {
        parent.putIfAbsent(node, node);
        String current = node;
        while (!parent.get(current).equals(current)) {
            current = parent.get(current);
        }
        // compress the path, so later lookups are short
        String next = node;
        while (!next.equals(current)) {
            String following = parent.get(next);
            parent.put(next, current);
            next = following;
        }
        return current;
    }
}
