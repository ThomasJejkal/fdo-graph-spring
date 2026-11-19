package edu.kit.datamanager.fdograph.testing;

import edu.kit.datamanager.fdograph.core.graph.GraphSchema;
import edu.kit.datamanager.fdograph.core.graph.GraphWriter;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.neo4j.Neo4jContainer;

/**
 * A throwaway Neo4j with the fixture graph in it. Import it into a test and the connection
 * settings follow the container; tests with the same setup share one container and one graph.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FixtureGraphConfiguration {

    public static final String NEO4J_IMAGE = "neo4j:5.26";

    @Bean
    @ServiceConnection
    Neo4jContainer neo4j() {
        return new Neo4jContainer(NEO4J_IMAGE);
    }

    @Bean
    FixtureGraph fixtureGraph(GraphSchema schema, GraphWriter writer) {
        return new FixtureGraph(schema, writer);
    }
}