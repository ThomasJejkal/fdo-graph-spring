package edu.kit.datamanager.fdograph.core.graph;

import java.util.List;
import java.util.Map;

import org.neo4j.driver.Driver;
import org.neo4j.driver.SessionConfig;
import org.neo4j.driver.summary.ResultSummary;
import edu.kit.datamanager.fdograph.core.FdoGraphProperties;
import org.springframework.stereotype.Component;

/**
 * Runs raw Cypher against the configured database. The queries are hand-tuned over a generic
 * label graph, so they stay plain strings rather than repositories or entities.
 */
@Component
public class Neo4jGraph {

    private final Driver driver;
    private final String database;

    public Neo4jGraph(Driver driver, FdoGraphProperties properties) {
        this.driver = driver;
        this.database = properties.neo4jDatabase();
    }

    public Driver driver() {
        return driver;
    }

    public String database() {
        return database;
    }

    /**
     * Runs a read query and returns every record as a plain map.
     */
    public List<Map<String, Object>> query(String cypher, Map<String, Object> parameters) {
        try (var session = driver.session(SessionConfig.forDatabase(database))) {
            return session.executeRead(tx -> tx.run(cypher, parameters).list(record -> record.asMap()));
        }
    }

    public List<Map<String, Object>> query(String cypher) {
        return query(cypher, Map.of());
    }

    /**
     * Runs a write statement in a managed write transaction, which is retried on transient errors.
     */
    public ResultSummary write(String cypher, Map<String, Object> parameters) {
        try (var session = driver.session(SessionConfig.forDatabase(database))) {
            return session.executeWrite(tx -> tx.run(cypher, parameters).consume());
        }
    }

    public ResultSummary write(String cypher) {
        return write(cypher, Map.of());
    }

    /**
     * Runs a schema statement, which Neo4j does not allow in a transaction that writes data.
     */
    public void schema(String cypher) {
        try (var session = driver.session(SessionConfig.forDatabase(database))) {
            session.run(cypher).consume();
        }
    }
}

