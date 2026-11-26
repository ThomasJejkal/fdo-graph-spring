package edu.kit.datamanager.fdograph.core.model;

/**
 * A directed relationship from one value to another, declared by the enricher of the first, e.g., an ORCiD that is
 * affiliated with an organization. Written to the graph as a relationship of type {@code relation} between the two
 * {@code :Value} nodes.
 *
 * @param relation The relationship type, e.g., AFFILIATED_WITH. Passed to Neo4j as a parameter, never concatenated.
 * @param target   The raw value of the value linked to.
 */
public record Link(String relation, String target) {
}
