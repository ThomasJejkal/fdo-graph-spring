package edu.kit.datamanager.fdograph.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class IngestPropertiesTest {

    private static IngestProperties bind(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("fdograph.ingest", IngestProperties.class);
    }

    @Test
    void theLinkDepthFallsBackToThreeIfNotProvided() {
        assertThat(bind(Map.of()).maxLinkDepth()).isEqualTo(3);
        assertThat(bind(Map.of("fdograph.ingest.data-dir", "somewhere")).maxLinkDepth()).isEqualTo(3);
    }

    @Test
    void theLinkDepthIsTakenFromTheProperty() {
        assertThat(bind(Map.of("fdograph.ingest.max-link-depth", "5")).maxLinkDepth()).isEqualTo(5);
        assertThat(bind(Map.of("fdograph.ingest.max-link-depth", "0")).maxLinkDepth()).isZero();
    }

    @Test
    void aNegativeLinkDepthFollowsNoLinks() {
        assertThat(bind(Map.of("fdograph.ingest.max-link-depth", "-2")).maxLinkDepth()).isZero();
    }
}
