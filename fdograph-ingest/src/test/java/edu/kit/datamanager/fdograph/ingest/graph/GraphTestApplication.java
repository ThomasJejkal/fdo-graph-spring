package edu.kit.datamanager.fdograph.ingest.graph;

import edu.kit.datamanager.fdograph.core.FdoGraphCoreConfiguration;
import edu.kit.datamanager.fdograph.testing.FixtureGraphConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

/** The graph services over a throwaway Neo4j holding the fixture corpus; no ingest, no web. */
@TestConfiguration(proxyBeanMethods = false)
@EnableAutoConfiguration
@Import({FdoGraphCoreConfiguration.class, FixtureGraphConfiguration.class})
class GraphTestApplication {
}