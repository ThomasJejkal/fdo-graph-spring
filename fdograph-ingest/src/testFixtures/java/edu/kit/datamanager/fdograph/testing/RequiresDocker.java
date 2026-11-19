package edu.kit.datamanager.fdograph.testing;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.condition.EnabledIf;

/** Skips a test class when no Docker daemon is reachable, instead of failing it. */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@EnabledIf(value = "edu.kit.datamanager.fdograph.testing.RequiresDocker$Docker#available",
        disabledReason = "No Docker daemon is reachable, which the Neo4j Testcontainer needs")
public @interface RequiresDocker {

    final class Docker {

        private Docker() {
        }

        static boolean available() {
            try {
                return org.testcontainers.DockerClientFactory.instance().isDockerAvailable();
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }
    }
}