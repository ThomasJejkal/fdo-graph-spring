package edu.kit.datamanager.fdograph.core;

import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the graph, under {@code fdograph.*}.
 *
 * @param neo4jDatabase the database to work on, next to the {@code spring.neo4j.*} connection
 * @param rdfNamespaces namespaces the RDF export binds on top of those the predicates carry,
 *                      for values that live in one, like ORCIDs; {@code orcid} by default
 * @param statisticsTtl how long the whole-graph statistics are reused before they are counted again, as they scan
 *                      the graph; zero counts on every request
 */
@ConfigurationProperties("fdograph")
public record FdoGraphProperties(
        @DefaultValue("neo4j") String neo4jDatabase,
        Map<String, String> rdfNamespaces,
        @DefaultValue("5m") Duration statisticsTtl) {

    public FdoGraphProperties {
        if (rdfNamespaces == null || rdfNamespaces.isEmpty()) {
            rdfNamespaces = Map.of("orcid", "https://orcid.org/");
        }
        if (statisticsTtl == null || statisticsTtl.isNegative()) {
            statisticsTtl = Duration.ofMinutes(5);
        }
    }
}
