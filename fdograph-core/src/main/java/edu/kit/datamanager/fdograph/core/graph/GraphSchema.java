package edu.kit.datamanager.fdograph.core.graph;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import org.neo4j.driver.SessionConfig;

/**
 * Two term namespaces, each with its own constraint and fulltext index: values are identified by
 * {@code raw_value}, info types by {@code pid}.
 *
 * <p>A term is a value or an info type, never both: an FDO is a {@code :Value} because another
 * FDO's attribute can point at it, a mapping target an {@code :InfoType} because it stands in for one.
 * {@code :FDO} and {@code :Property} only refine those two.
 */
@Component
public class GraphSchema {

    private static final Logger log = LoggerFactory.getLogger(GraphSchema.class);

    /**Fulltext index create statements*/
    static final List<String> STATEMENTS = List.of(
            "CREATE CONSTRAINT value_term IF NOT EXISTS FOR (v:Value) REQUIRE v.raw_value IS UNIQUE",
            "CREATE CONSTRAINT info_type_term IF NOT EXISTS FOR (t:InfoType) REQUIRE t.pid IS UNIQUE",
            "CREATE CONSTRAINT attribute_key IF NOT EXISTS FOR (a:Attribute) REQUIRE a.hash IS UNIQUE",
            "CREATE FULLTEXT INDEX value_text IF NOT EXISTS FOR (v:Value) ON EACH [v.name, v.alt_names, v.description]",
            "CREATE FULLTEXT INDEX info_type_text IF NOT EXISTS FOR (t:InfoType) ON EACH [t.name, t.alt_names, t.description]");

    private final Neo4jGraph graph;

    public GraphSchema(Neo4jGraph graph) {
        this.graph = graph;
    }

    /**
     * Apply all statements from constraints and index creation list to the graph schema.
     */
    public void createIndices() {
        STATEMENTS.forEach(graph::schema);
    }

    /**
     * Blocks until the indexes are populated, so that a search straight after a write finds it.
     */
    public void awaitIndexes() {
        graph.schema("CALL db.awaitIndexes()");
    }

    /**
     * Replaces the whole database. {@code CREATE OR REPLACE DATABASE} is an Enterprise feature,
     * so this fails with a clear message on the Community edition.
     */
    public void clearDatabase() {
        log.info("Clearing database {}", graph.database());
        try (var session = graph.driver().session(SessionConfig.forDatabase("system"))) {
            session.run("CREATE OR REPLACE DATABASE $name WAIT", java.util.Map.of("name", graph.database()))
                    .consume();
        } catch (org.neo4j.driver.exceptions.Neo4jException e) {
            throw new IllegalStateException(
                    "Could not replace database '%s': CREATE OR REPLACE DATABASE needs Neo4j Enterprise (%s)"
                            .formatted(graph.database(), e.getMessage()), e);
        }
    }
}
