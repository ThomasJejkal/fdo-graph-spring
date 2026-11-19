package edu.kit.datamanager.fdograph.ingest;

import edu.kit.datamanager.fdograph.core.FdoGraphCoreConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;

/** The ingest CLI: {@code clear}, {@code fdos} and {@code mappings} targets, no web server. */
@SpringBootApplication
@Import(FdoGraphCoreConfiguration.class)
@EnableConfigurationProperties(IngestProperties.class)
public class FdoGraphIngestApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(FdoGraphIngestApplication.class, args)));
    }
}