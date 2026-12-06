package edu.kit.datamanager.fdograph.ingest.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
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
        }, 4, null);
        var second = gatherer.gather("Things", List.of("b", "c"), term -> {
            fetches.incrementAndGet();
            return Map.of("term", term, "tags", List.of(1, 2));
        }, 4, null);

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
        }, 1, null)).isInstanceOf(IllegalStateException.class).hasMessageContaining("boom");

        var fetches = new AtomicInteger();
        gatherer.gather("Things", List.of("ok", "bad"), term -> {
            fetches.incrementAndGet();
            return Map.of("term", term);
        }, 1, null);
        assertThat(fetches).hasValue(1);
    }

    private static void age(Path file, String term, String modifier) throws Exception {
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
                var statement = connection.prepareStatement(
                        "UPDATE store SET created_at = datetime('now', ?) WHERE term = ?")) {
            statement.setString(1, modifier);
            statement.setString(2, term);
            statement.executeUpdate();
        }
    }

    @Test
    void anEntryOlderThanTheTtlIsNotLoaded(@TempDir Path dir) throws Exception {
        var file = dir.resolve("store.sqlite");
        try (var store = new JsonStore(file, Duration.ofHours(2))) {
            store.put("fresh", "1");
            store.put("old", "2");
        }
        age(file, "old", "-3 hours");
        age(file, "fresh", "-1 hours");

        try (var store = new JsonStore(file, Duration.ofHours(2))) {
            assertThat(store.load(List.of("fresh", "old"))).containsOnlyKeys("fresh");
        }
    }

    @Test
    void theTtlIsAppliedWhenReadingSoALongerOneRevivesStoredEntries(@TempDir Path dir) throws Exception {
        var file = dir.resolve("store.sqlite");
        try (var store = new JsonStore(file, Duration.ofHours(1))) {
            store.put("a", "1");
        }
        age(file, "a", "-5 days");

        try (var store = new JsonStore(file, Duration.ofHours(1))) {
            assertThat(store.load(List.of("a"))).isEmpty();
        }
        try (var store = new JsonStore(file, Duration.ofDays(30))) {
            assertThat(store.load(List.of("a"))).containsKey("a");
        }
    }

    @Test
    void refetchingAnExpiredEntryRestartsItsLifetime(@TempDir Path dir) throws Exception {
        var file = dir.resolve("store.sqlite");
        try (var store = new JsonStore(file, Duration.ofHours(2))) {
            store.put("a", "old");
        }
        age(file, "a", "-3 hours");
        try (var store = new JsonStore(file, Duration.ofHours(2))) {
            assertThat(store.load(List.of("a"))).isEmpty();
            store.put("a", "new");
            assertThat(store.load(List.of("a"))).containsEntry("a", "new");
        }
    }

    @Test
    void aMissingOrNonPositiveTtlIsTheDefaultOf24Hours() {
        assertThat(JsonStore.DEFAULT_TTL).isEqualTo(Duration.ofHours(24));
        assertThat(JsonStore.lifetime(null)).isEqualTo(Duration.ofHours(24));
        assertThat(JsonStore.lifetime(Duration.ZERO)).isEqualTo(Duration.ofHours(24));
        assertThat(JsonStore.lifetime(Duration.ofMinutes(-5))).isEqualTo(Duration.ofHours(24));
        assertThat(JsonStore.lifetime(Duration.ofMillis(10))).isEqualTo(Duration.ofHours(24));
        assertThat(JsonStore.lifetime(Duration.ofDays(90))).isEqualTo(Duration.ofDays(90));
    }

    @Test
    void gathererFetchesAnExpiredEntryAgainButKeepsAFreshOne(@TempDir Path dir) throws Exception {
        var gatherer = new Gatherer(new IngestProperties(dir, dir, 3), JsonMapper.builder().build());
        var fetches = new java.util.concurrent.CopyOnWriteArrayList<String>();
        java.util.function.Function<String, Object> fetch = term -> {
            fetches.add(term);
            return Map.of("term", term);
        };
        gatherer.gather("Things", List.of("a", "b"), fetch, 1, Duration.ofDays(7));
        age(dir.resolve("Things.sqlite"), "a", "-8 days");
        age(dir.resolve("Things.sqlite"), "b", "-6 days");
        fetches.clear();

        gatherer.gather("Things", List.of("a", "b"), fetch, 1, Duration.ofDays(7));

        assertThat(fetches).containsExactly("a");
    }

    @Test
    void gathererUsesTheTtlItIsGivenPerCall(@TempDir Path dir) throws Exception {
        var gatherer = new Gatherer(new IngestProperties(dir, dir, 3), JsonMapper.builder().build());
        var fetches = new AtomicInteger();
        java.util.function.Function<String, Object> fetch = term -> {
            fetches.incrementAndGet();
            return Map.of("term", term);
        };
        gatherer.gather("Things", List.of("a"), fetch, 1, Duration.ofDays(90));
        age(dir.resolve("Things.sqlite"), "a", "-10 days");

        gatherer.gather("Things", List.of("a"), fetch, 1, Duration.ofDays(90));
        assertThat(fetches).hasValue(1);

        gatherer.gather("Things", List.of("a"), fetch, 1, Duration.ofDays(1));
        assertThat(fetches).hasValue(2);
    }
}