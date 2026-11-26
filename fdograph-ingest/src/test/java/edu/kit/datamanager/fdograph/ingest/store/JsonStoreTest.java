package edu.kit.datamanager.fdograph.ingest.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import edu.kit.datamanager.fdograph.ingest.IngestProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class JsonStoreTest {

    @Test
    void keepsWhatItHoldsAcrossOpens(@TempDir Path dir) {
        var file = dir.resolve("nested").resolve("store.sqlite");
        try (var store = new JsonStore(file)) {
            store.put("a", "{\"x\":1}");
            store.put("b", "[]");
            store.put("a", "{\"x\":2}");
        }

        try (var store = new JsonStore(file)) {
            assertThat(store.load(List.of("a", "c"))).containsExactlyEntriesOf(Map.of("a", "{\"x\":2}"));
            assertThat(store.load(List.of("a", "b"))).hasSize(2);
        }
    }

    @Test
    void gathererFetchesOnlyWhatTheStoreLacks(@TempDir Path dir) {
        var gatherer = new Gatherer(new IngestProperties(dir, dir, 3), JsonMapper.builder().build());
        var fetches = new AtomicInteger();

        var first = gatherer.gather("Things", List.of("a", "b"), term -> {
            fetches.incrementAndGet();
            return Map.of("term", term, "tags", List.of(1, 2));
        }, 4);
        var second = gatherer.gather("Things", List.of("b", "c"), term -> {
            fetches.incrementAndGet();
            return Map.of("term", term, "tags", List.of(1, 2));
        }, 4);

        assertThat(fetches).hasValue(3);
        assertThat(first).containsOnlyKeys("a", "b");
        assertThat(second).containsOnlyKeys("b", "c");
        assertThat(second.get("c")).isEqualTo(Map.of("term", "c", "tags", List.of(1, 2)));
    }

    @Test
    void aFailedFetchKeepsWhatWasFetchedSoARerunResumes(@TempDir Path dir) {
        var gatherer = new Gatherer(new IngestProperties(dir, dir, 3), JsonMapper.builder().build());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> gatherer.gather("Things", List.of("ok", "bad"), term -> {
            if (term.equals("bad")) {
                throw new IllegalStateException("boom");
            }
            return Map.of("term", term);
        }, 1)).isInstanceOf(IllegalStateException.class).hasMessageContaining("boom");

        var fetches = new AtomicInteger();
        gatherer.gather("Things", List.of("ok", "bad"), term -> {
            fetches.incrementAndGet();
            return Map.of("term", term);
        }, 1);
        assertThat(fetches).hasValue(1);
    }
}