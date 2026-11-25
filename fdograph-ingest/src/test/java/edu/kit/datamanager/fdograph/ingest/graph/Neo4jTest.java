package edu.kit.datamanager.fdograph.ingest.graph;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import edu.kit.datamanager.fdograph.testing.GraphTestApplication;
import edu.kit.datamanager.fdograph.testing.RequiresDocker;
import org.springframework.boot.test.context.SpringBootTest;

/** Every test class with this shares one context, so one container and one fixture graph. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@RequiresDocker
@SpringBootTest(classes = GraphTestApplication.class)
@interface Neo4jTest {
}