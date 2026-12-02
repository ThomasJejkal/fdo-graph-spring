package edu.kit.datamanager.fdograph.core.query;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.graph.Neo4jGraph;
import edu.kit.datamanager.fdograph.core.model.Entities;
import edu.kit.datamanager.fdograph.core.model.Results.Count;
import edu.kit.datamanager.fdograph.core.model.Results.Entity;
import edu.kit.datamanager.fdograph.core.model.Results.EntityDetail;
import edu.kit.datamanager.fdograph.core.model.Results.Page;
import edu.kit.datamanager.fdograph.core.model.Results.Role;
import org.springframework.stereotype.Service;

/**
 * People and organizations among the values: who they are, what they are linked to, and which FDOs carry them. An
 * organization carries the FDOs of its people, and of the people of the organizations below it.
 */
@Service
public class EntityService {

    /** How many members and children an entity detail lists. */
    public static final int LIST_CAP = 25;
    /** How many levels of organizations are walked, which also bounds a circle of them. */
    static final int MAX_DEPTH = 10;

    private static final Pattern ORCID_ID = Pattern.compile("(?:https?://orcid\\.org/)?(\\d{4}-\\d{4}-\\d{4}-\\d{3}[\\dX])");
    private static final Pattern ROR_ID = Pattern.compile("(?:https?://ror\\.org/)?(0[0-9a-z]{8})");

    /** Selects {@code carrier}: the entity itself, and the people of it and the organizations below it. */
    private static final String CARRIERS = """
            MATCH (entity:Value { raw_value: $id })
            MATCH (entity) <-[:HAS_PARENT*0..%d]- (:Value) <-[:AFFILIATED_WITH*0..1]- (carrier:Value)
            WITH DISTINCT carrier
            """.formatted(MAX_DEPTH);

    private static final String ENTITY_COLUMNS = """
            node.raw_value AS id, node.name AS name, node.alt_names AS alt_names, node.description AS description
            """;

    private final Neo4jGraph graph;

    public EntityService(Neo4jGraph graph) {
        this.graph = graph;
    }

    /**
     * Search people and organizations by name. An ORCiD or ROR identifier, with or without its URL, is looked up
     * directly. Otherwise, the names the enrichment found are searched as in {@link SearchService}.
     *
     * @param text A Lucene query, or an identifier.
     * @param kind {@link Entities#PERSON} or {@link Entities#ORGANIZATION}, or null for both.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return The best match first, each with the number of FDOs that carry the value itself.
     */
    public List<Entity> search(String text, String kind, long skip, long limit) {
        String id = identifier(text.strip());
        if (id != null && (kind == null || kind.equals(Entities.kind(id)))) {
            var found = find(id);
            if (found.isPresent() && skip == 0) {
                return List.of(found.get());
            }
        }
        var prefixes = kind == null ? List.of(Entities.ORCID, Entities.ROR)
                : List.of(Entities.PERSON.equals(kind) ? Entities.ORCID : Entities.ROR);
        var parameters = new HashMap<String, Object>();
        parameters.put("text", SearchService.boosted(text));
        parameters.put("prefixes", prefixes);
        parameters.put("skip", skip);
        parameters.put("limit", limit);
        return graph.query("""
                CALL db.index.fulltext.queryNodes('value_text', $text) YIELD node, score
                WHERE any(prefix IN $prefixes WHERE node.raw_value STARTS WITH prefix)
                WITH node, score
                ORDER BY score DESC
                SKIP $skip
                LIMIT $limit
                CALL (node) {
                    OPTIONAL MATCH (node) <-[:HAS_VALUE]- (:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                    RETURN count(DISTINCT fdo) AS fdo_count
                }
                RETURN %s, fdo_count, score
                ORDER BY score DESC
                """.formatted(ENTITY_COLUMNS), parameters).stream().map(row -> entity(row, null)).toList();
    }

    /** The identifier as the graph writes it, if the text is one. */
    static String identifier(String text) {
        var orcid = ORCID_ID.matcher(text);
        if (orcid.matches()) {
            return Entities.ORCID + orcid.group(1);
        }
        var ror = ROR_ID.matcher(text);
        if (ror.matches()) {
            return Entities.ROR + ror.group(1);
        }
        return null;
    }

    private Optional<Entity> find(String id) {
        return graph.query("""
                MATCH (node:Value { raw_value: $id })
                CALL (node) {
                    OPTIONAL MATCH (node) <-[:HAS_VALUE]- (:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                    RETURN count(DISTINCT fdo) AS fdo_count
                }
                RETURN %s, fdo_count
                """.formatted(ENTITY_COLUMNS), Map.of("id", id)).stream().findFirst().map(row -> entity(row, null));
    }

    /**
     * A person or organization with its links, the roles it is found in, and the FDOs it has all in all.
     *
     * @param id The ORCiD or ROR URL.
     *
     * @return The detail, empty if no such value is in the graph.
     */
    public Optional<EntityDetail> inspect(String id) {
        var self = graph.query("""
                MATCH (node:Value { raw_value: $id })
                RETURN %s
                """.formatted(ENTITY_COLUMNS), Map.of("id", id));
        if (self.isEmpty()) {
            return Optional.empty();
        }
        long fdoCount = number(graph.query(CARRIERS + """
                MATCH (carrier) <-[:HAS_VALUE]- (:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                RETURN count(DISTINCT fdo) AS n
                """, Map.of("id", id)), "n");
        long memberCount = number(graph.query("""
                MATCH (:Value { raw_value: $id }) <-[:HAS_PARENT*0..%d]- (:Value) <-[:AFFILIATED_WITH]- (person:Value)
                RETURN count(DISTINCT person) AS n
                """.formatted(MAX_DEPTH), Map.of("id", id)), "n");
        var entity = entity(self.getFirst(), fdoCount,
                Entities.ORGANIZATION.equals(Entities.kind(id)) ? memberCount : null);

        var roles = graph.query(CARRIERS + """
                MATCH (carrier) <-[:HAS_VALUE]- (attr:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                MATCH (attr) -[:HAS_TYPE]-> (type:InfoType)
                RETURN type.pid AS pid, type.name AS name, count(DISTINCT fdo) AS n
                ORDER BY n DESC, pid
                """, Map.of("id", id)).stream().map(row -> new Role(
                (String) row.get("pid"), (String) row.get("name"), ((Number) row.get("n")).longValue())).toList();

        var affiliations = linked("""
                MATCH (:Value { raw_value: $id }) -[:AFFILIATED_WITH]-> (node:Value)
                RETURN %s ORDER BY name, id
                """, id);
        var parents = linked("""
                MATCH (:Value { raw_value: $id }) -[:HAS_PARENT]-> (node:Value)
                RETURN %s ORDER BY name, id
                """, id);
        var children = linked("""
                MATCH (:Value { raw_value: $id }) <-[:HAS_PARENT]- (node:Value)
                RETURN %s ORDER BY name, id LIMIT %d
                """, id);
        long childCount = number(graph.query("""
                MATCH (:Value { raw_value: $id }) <-[:HAS_PARENT]- (child:Value)
                RETURN count(child) AS n
                """, Map.of("id", id)), "n");
        var members = graph.query("""
                MATCH (:Value { raw_value: $id }) <-[:HAS_PARENT*0..%d]- (:Value) <-[:AFFILIATED_WITH]- (node:Value)
                WITH DISTINCT node
                ORDER BY node.name, node.raw_value
                LIMIT %d
                CALL (node) {
                    OPTIONAL MATCH (node) <-[:HAS_VALUE]- (:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                    RETURN count(DISTINCT fdo) AS fdo_count
                }
                RETURN %s, fdo_count
                """.formatted(MAX_DEPTH, LIST_CAP, ENTITY_COLUMNS), Map.of("id", id))
                .stream().map(row -> entity(row, null)).toList();
        return Optional.of(new EntityDetail(entity, roles, affiliations, parents, members, children, childCount));
    }

    /**
     * The PIDs of the FDOs of a person or organization, see {@link EntityDetail}.
     *
     * @param id The ORCiD or ROR URL.
     * @param infoType Only FDOs carrying it under this info type, e.g., as creator; null for any.
     * @param skip The number of results to skip.
     * @param limit The max. number of results.
     *
     * @return The requested page of PIDs, ordered such that paging is stable.
     */
    public Page<String> fdos(String id, String infoType, long skip, long limit) {
        var parameters = new HashMap<String, Object>();
        parameters.put("id", id);
        parameters.put("infoType", infoType);
        parameters.put("skip", skip);
        parameters.put("limit", limit);
        parameters.put("cap", FilterService.COUNT_CAP + 1);
        String match = CARRIERS + """
                MATCH (carrier) <-[:HAS_VALUE]- (attr:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                WHERE $infoType IS NULL OR EXISTS { (attr) -[:HAS_TYPE]-> (:InfoType { pid: $infoType }) }
                """;
        var pids = graph.query(match + """
                RETURN DISTINCT fdo.pid AS pid
                ORDER BY pid
                SKIP $skip
                LIMIT $limit
                """, parameters).stream().map(row -> (String) row.get("pid")).toList();
        long n = number(graph.query(match + """
                WITH DISTINCT fdo
                LIMIT $cap
                RETURN count(fdo) AS n
                """, parameters), "n");
        return Page.of(n > FilterService.COUNT_CAP ? new Count(FilterService.COUNT_CAP, false) : new Count(n, true),
                pids);
    }

    /** The people with the most FDOs. */
    public List<Entity> topPeople(int limit) {
        return graph.query("""
                MATCH (node:Value) <-[:HAS_VALUE]- (:Attribute) <-[:HAS_ATTR]- (fdo:FDO)
                WHERE node.raw_value STARTS WITH $prefix
                WITH node, count(DISTINCT fdo) AS fdo_count
                ORDER BY fdo_count DESC, node.raw_value
                LIMIT $limit
                RETURN %s, fdo_count
                """.formatted(ENTITY_COLUMNS), Map.of("prefix", Entities.ORCID, "limit", limit))
                .stream().map(row -> entity(row, null)).toList();
    }

    /** The organizations with the most people, those of the organizations below them included. */
    public List<Entity> topOrganizations(int limit) {
        return graph.query("""
                MATCH (person:Value) -[:AFFILIATED_WITH]-> (:Value) -[:HAS_PARENT*0..%d]-> (node:Value)
                WITH node, count(DISTINCT person) AS members
                ORDER BY members DESC, node.raw_value
                LIMIT $limit
                RETURN %s, members
                """.formatted(MAX_DEPTH, ENTITY_COLUMNS), Map.of("limit", limit))
                .stream().map(row -> entity(row, row.get("members") instanceof Number n ? n.longValue() : null))
                .toList();
    }

    private List<Entity> linked(String cypher, String id) {
        return graph.query(cypher.formatted(ENTITY_COLUMNS, LIST_CAP), Map.of("id", id))
                .stream().map(row -> entity(row, null)).toList();
    }

    private static Entity entity(Map<String, Object> row, Long memberCount) {
        Long fdoCount = row.get("fdo_count") instanceof Number n ? n.longValue() : null;
        return entity(row, fdoCount, memberCount);
    }

    private static Entity entity(Map<String, Object> row, Long fdoCount, Long memberCount) {
        String id = (String) row.get("id");
        String kind = Entities.kind(id);
        return new Entity(id, kind, (String) row.get("name"), strings(row.get("alt_names")),
                (String) row.get("description"), fdoCount, memberCount);
    }

    private static long number(List<Map<String, Object>> rows, String column) {
        return ((Number) rows.getFirst().get(column)).longValue();
    }

    private static List<String> strings(Object list) {
        return list instanceof List<?> items ? items.stream().map(String::valueOf).toList() : List.of();
    }
}
