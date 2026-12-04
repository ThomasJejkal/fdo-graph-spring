package edu.kit.datamanager.fdograph.core.model;

import java.util.List;

/** The result shapes of the query services. */
public final class Results {

    private Results() {
    }

    /** One value of an FDO that matched a search, with the score of that value alone. */
    public record Match(String value, String name, double score) {
    }

    /** An FDO by the summed score of its matching values, the best match first. */
    public record FdoHit(String pid, double score, List<Match> matches) {
    }

    /**An InfoType that matched the search including the matching score.*/
    public record InfoTypeHit(String pid, String name, double score) {
    }

    /** One mapping an info type takes part in, as subject or as object. */
    public record MappingRow(
            String subjectId,
            String subjectLabel,
            String predicateId,
            String objectId,
            String objectLabel,
            String mappingJustification,
            String mappingDate,
            String authorId,
            String authorLabel) {
    }

    public record ValueRow(String value, String name, long occurrences) {
    }

    public record Triple(String subject, String predicate, String object) {
    }

    /** A number of FDOs; {@code exact} is false if counting stopped at a cap, so there are at least that many. */
    public record Count(long count, boolean exact) {
    }

    /**
     * One page of a result that is too big to send at once, with the size of the whole. {@code exact} is false if
     * counting stopped at a cap, so there are at least {@code total} in all.
     */
    public record Page<T>(long total, boolean exact, List<T> items) {

        public Page {
            items = List.copyOf(items);
        }

        public static <T> Page<T> of(Count count, List<T> items) {
            return new Page<>(count.count(), count.exact(), items);
        }
    }

    /** An FDO that has an attribute of an info type, and the value of that attribute. */
    public record FdoValue(String pid, String infoType, String value, String valueName) {
    }

    /**
     * An info type as the explorer lists it. {@code kind} is {@code property} for a mapping target such as
     * {@code schema:dateCreated} and {@code info-type} for a type FDOs are written with.
     *
     * @param fdoCount number of FDOs with an attribute of the type itself, not of a type it subsumes
     * @param distinctValues number of different values the type takes
     * @param mappings number of mappings the type takes part in
     * @param subsumes number of types it subsumes, equivalent ones included
     * @param subsumedBy number of types subsuming it, equivalent ones included
     */
    public record InfoTypeSummary(
            String pid,
            String name,
            String description,
            List<String> altNames,
            String kind,
            long fdoCount,
            long distinctValues,
            long mappings,
            long subsumes,
            long subsumedBy) {

        public InfoTypeSummary {
            altNames = altNames == null ? List.of() : List.copyOf(altNames);
        }

        public InfoTypeSummary withUsage(long fdoCount, long distinctValues) {
            return new InfoTypeSummary(pid, name, description, altNames, kind, fdoCount, distinctValues, mappings,
                    subsumes, subsumedBy);
        }
    }

    /** A node of an info type neighbourhood, {@code weight} being the number of FDOs using the type. */
    public record GraphNode(String id, String label, String kind, long weight) {
    }

    /** A mapping between two info types, from subject to object. */
    public record GraphEdge(String source, String target, String predicate) {
    }

    /** The info types reachable from one by mappings, and the mappings between them. */
    public record Neighborhood(String center, boolean truncated, List<GraphNode> nodes, List<GraphEdge> edges) {
    }

    /** One attribute of an FDO; {@code fdo} tells if the value is another FDO, so it can be followed. */
    public record FdoAttribute(String infoType, String infoTypeName, String value, String valueName, boolean fdo) {
    }

    /**
     * An FDO with all its attributes and a title picked from them.
     *
     * @param referencedBy number of FDOs with an attribute pointing at this one, counted up to a cap, so the number
     *                     is a lower bound if it reaches the cap. An FDO that references others or is referenced has
     *                     a graph of links.
     */
    public record FdoSummary(String pid, String title, List<FdoAttribute> attributes, long referencedBy) {
    }

    /** A value of an info type, and how many of the FDOs of a {@link Facets} sample carry it. */
    public record FacetValue(String value, String name, long count) {
    }

    /**
     * One info type to narrow a result down by.
     *
     * @param fdoCount number of FDOs of the sample that have an attribute of the type
     * @param more number of further values of the type that are not listed
     * @param values the most common values, most common first
     */
    public record Facet(String infoType, String infoTypeName, long fdoCount, long more, List<FacetValue> values) {
    }

    /**
     * The values FDOs of a result have, for the info types that take few different values.
     *
     * @param sample number of FDOs the counts are made of
     * @param complete false if the result is bigger than the sample, so the counts are of its first FDOs only
     */
    public record Facets(long sample, boolean complete, List<Facet> facets) {
    }

    /**
     * A person (ORCiD) or organization (ROR) that appears as value.
     *
     * @param kind {@code person}, {@code organization} or {@code other}
     * @param fdoCount number of FDOs that carry the value itself; in an {@link EntityDetail}, also the FDOs of the
     *                 people affiliated with an organization or an organization below it. Null where not counted.
     * @param memberCount for an organization in an {@link EntityDetail}, the number of people affiliated with it or
     *                    an organization below it; null for others
     */
    public record Entity(
            String id, String kind, String name, List<String> altNames, String description, Long fdoCount,
            Long memberCount) {

        public Entity {
            altNames = altNames == null ? List.of() : List.copyOf(altNames);
        }
    }

    /** The info type an entity appears under, e.g., {@code contact}, and in how many FDOs. */
    public record Role(String infoType, String infoTypeName, long fdoCount) {
    }

    /**
     * An entity with the entities it is linked to. {@code members} are the people directly affiliated and
     * {@code children} the organizations directly below; both are capped, {@code childCount} is not. The
     * entity's {@code fdoCount} is complete here, so an organization counts the FDOs of all its people.
     */
    public record EntityDetail(
            Entity entity,
            List<Role> roles,
            List<Entity> affiliations,
            List<Entity> parents,
            List<Entity> members,
            List<Entity> children,
            long childCount) {
    }

    public record RelationshipCount(String type, long count) {
    }

    /** A used info type in the statistics, with whether it is mapped to any other. */
    public record InfoTypeUsage(String pid, String name, long fdoCount, boolean mapped) {
    }

    /**
     * What the graph holds, for the start screen.
     *
     * @param fdos number of FDOs
     * @param infoTypes number of info types FDOs are written with
     * @param mappedInfoTypes how many of them take part in a mapping
     * @param typeUses number of FDOs per info type, added up over all info types
     * @param mappedTypeUses the part of {@code typeUses} that falls on mapped info types
     * @param properties number of mapping targets such as schema.org properties
     * @param attributes number of different attributes, shared between FDOs
     * @param attributeLinks number of attributes over all FDOs, so an attribute shared by two FDOs counts twice
     * @param values number of values that are not FDOs
     * @param mappings number of mappings
     * @param people number of ORCiDs
     * @param organizations number of organizations
     * @param fdoReferences number of references from an FDO to another FDO
     * @param mappingClusters number of groups of two or more info types that are connected by mappings
     * @param largestCluster number of info types in the largest of those groups
     * @param relationships the relationships of the graph by type
     * @param topInfoTypes the most used info types
     * @param topPeople the people with the most FDOs
     * @param topOrganizations the organizations with the most affiliated people
     * @param computedAt when this was counted, as the counting is cached
     */
    public record Overview(
            long fdos,
            long infoTypes,
            long mappedInfoTypes,
            long typeUses,
            long mappedTypeUses,
            long properties,
            long attributes,
            long attributeLinks,
            long values,
            long mappings,
            long people,
            long organizations,
            long fdoReferences,
            long mappingClusters,
            long largestCluster,
            List<RelationshipCount> relationships,
            List<InfoTypeUsage> topInfoTypes,
            List<Entity> topPeople,
            List<Entity> topOrganizations,
            String computedAt) {
    }
}
