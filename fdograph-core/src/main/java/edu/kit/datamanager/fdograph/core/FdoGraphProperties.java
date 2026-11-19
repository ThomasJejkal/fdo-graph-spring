package edu.kit.datamanager.fdograph.core;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the graph, under {@code fdograph.*}.
 *
 * @param neo4jDatabase the database to work on, next to the {@code spring.neo4j.*} connection
 * @param rdfNamespaces namespaces the RDF export binds on top of those the predicates carry,
 *                      for values that live in one, like ORCIDs; {@code orcid} by default
 */
@ConfigurationProperties("fdograph")
public record FdoGraphProperties(
        @DefaultValue("neo4j") String neo4jDatabase,
        Map<String, String> rdfNamespaces) {

    public FdoGraphProperties {
        if (rdfNamespaces == null || rdfNamespaces.isEmpty()) {
            rdfNamespaces = Map.of("orcid", "https://orcid.org/");
        }
    }
}
