package edu.kit.datamanager.fdograph.ingest;

import edu.kit.datamanager.fdograph.ingest.http.HandleApi;
import edu.kit.datamanager.fdograph.ingest.pipeline.IngestService;
import org.junit.jupiter.api.Test;
import org.neo4j.driver.Driver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "fdograph.ingest.runner=false")
class ApplicationContextTest {

    @MockitoBean
    Driver driver;

    @Autowired
    IngestService ingest;

    @Autowired
    HandleApi handleApi;

    @Test
    void contextWiresTheIngestBeans() {
        assertThat(ingest).isNotNull();
        assertThat(handleApi).isNotNull();
    }
}