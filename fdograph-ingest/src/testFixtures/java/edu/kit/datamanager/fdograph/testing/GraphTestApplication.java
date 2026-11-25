package edu.kit.datamanager.fdograph.testing;

import edu.kit.datamanager.fdograph.core.FdoGraphCoreConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * The graph services over a throwaway Neo4j holding the fixture corpus; no ingest, no web.
 *
 * <p>Deliberately a plain {@code @Configuration} and deliberately outside the ingest application's package: with
 * only {@code @TestConfiguration} classes given, Spring Boot also adds the application class it finds, which
 * would start the ingest runner. Inside that package, on the other hand, the application's component scan would
 * pick this up in every other test.
 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@Import({FdoGraphCoreConfiguration.class, FixtureGraphConfiguration.class})
public class GraphTestApplication {
}
