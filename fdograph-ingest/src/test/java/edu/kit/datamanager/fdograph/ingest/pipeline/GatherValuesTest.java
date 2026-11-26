package edu.kit.datamanager.fdograph.ingest.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.IngestProperties;
import edu.kit.datamanager.fdograph.ingest.enrich.ValueEnricher;
import edu.kit.datamanager.fdograph.ingest.store.Gatherer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

/** The rounds of gathering, with enrichers that link the values {@code n:0}, {@code n:1}, ... as told. */
class GatherValuesTest {

    /** Claims everything starting with {@code prefix}, and links each value as the graph says. */
    private static final class Chain implements ValueEnricher {

        final String name;
        final String prefix;
        final Map<String, List<String>> graph;
        final List<String> fetched = new CopyOnWriteArrayList<>();

        Chain(String name, String prefix, Map<String, List<String>> graph) {
            this.name = name;
            this.prefix = prefix;
            this.graph = graph;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean matches(String term) {
            return term.startsWith(prefix);
        }

        @Override
        public Map<String, Object> fetch(String term) {
            fetched.add(term);
            return Map.of("term", term, "targets", graph.getOrDefault(term, List.of()));
        }

        @Override
        public Props enrich(String term, Map<String, Object> entry) {
            return Props.ofName(term);
        }

        @Override
        @SuppressWarnings("unchecked")
        public List<Link> references(String term, Map<String, Object> entry) {
            var links = new ArrayList<Link>();
            for (String target : (List<String>) entry.get("targets")) {
                links.add(new Link("NEXT", target));
            }
            return links;
        }
    }

    @TempDir
    Path dir;

    private IngestService service(int maxLinkDepth, ValueEnricher... enrichers) {
        var properties = new IngestProperties(dir, dir, maxLinkDepth);
        var gatherer = new Gatherer(properties, JsonMapper.builder().build());
        return new IngestService(properties, gatherer, null, List.of(enrichers), null, null);
    }

    @Test
    void followsLinksFromEnricherToEnricherOverSeveralRounds() {
        var people = new Chain("People", "p:", Map.of("p:a", List.of("o:1")));
        var organizations = new Chain("Organizations", "o:", Map.of("o:1", List.of("o:2"), "o:2", List.of("o:3")));

        var gathered = service(3, people, organizations).gatherValues(Set.of("p:a"));

        assertThat(gathered).containsOnlyKeys("p:a", "o:1", "o:2", "o:3");
        assertThat(gathered.get("o:3").enricher()).isSameAs(organizations);
        assertThat(organizations.fetched).containsExactlyInAnyOrder("o:1", "o:2", "o:3");
    }

    @Test
    void stopsAtTheDepthLimit() {
        var chain = new Chain("Chain", "n:", Map.of(
                "n:0", List.of("n:1"), "n:1", List.of("n:2"), "n:2", List.of("n:3"), "n:3", List.of("n:4")));

        assertThat(service(0, chain).gatherValues(Set.of("n:0"))).containsOnlyKeys("n:0");
        assertThat(service(1, chain).gatherValues(Set.of("n:0"))).containsOnlyKeys("n:0", "n:1");
        assertThat(service(3, chain).gatherValues(Set.of("n:0"))).containsOnlyKeys("n:0", "n:1", "n:2", "n:3");
    }

    @Test
    void aCircleIsGatheredOnceAndEnds() {
        var chain = new Chain("Chain", "n:", Map.of(
                "n:0", List.of("n:1", "n:0"), "n:1", List.of("n:2"), "n:2", List.of("n:0", "n:1")));

        // the depth limit is far away, so only the circle can end it
        var gathered = service(100, chain).gatherValues(Set.of("n:0"));

        assertThat(gathered).containsOnlyKeys("n:0", "n:1", "n:2");
        assertThat(chain.fetched).containsExactlyInAnyOrder("n:0", "n:1", "n:2");
    }

    @Test
    void aTargetThatIsAlsoAStartingValueIsGatheredOnce() {
        var chain = new Chain("Chain", "n:", Map.of("n:0", List.of("n:1")));

        var gathered = service(3, chain).gatherValues(Set.of("n:0", "n:1"));

        assertThat(gathered).containsOnlyKeys("n:0", "n:1");
        assertThat(chain.fetched).containsExactlyInAnyOrder("n:0", "n:1");
    }

    @Test
    void targetsNobodyClaimsAreLeftOut() {
        var people = new Chain("People", "p:", Map.of("p:a", List.of("unknown:1", "p:b")));

        var gathered = service(3, people).gatherValues(Set.of("p:a"));

        assertThat(gathered).containsOnlyKeys("p:a", "p:b");
    }

    @Test
    void aSecondRunFetchesNothingThatIsCached() {
        var first = new Chain("Chain", "n:", Map.of("n:0", List.of("n:1"), "n:1", List.of("n:2")));
        service(3, first).gatherValues(Set.of("n:0"));
        var second = new Chain("Chain", "n:", Map.of());

        // the links come out of the cached entries, so the chain is followed without a fetch
        var gathered = service(3, second).gatherValues(Set.of("n:0"));

        assertThat(gathered).containsOnlyKeys("n:0", "n:1", "n:2");
        assertThat(second.fetched).isEmpty();
    }

    @Test
    void enrichersWithoutLinksGatherAsBefore() {
        var plain = new ValueEnricher() {
            @Override
            public boolean matches(String term) {
                return term.startsWith("n:");
            }

            @Override
            public Map<String, Object> fetch(String term) {
                return Map.of("term", term);
            }

            @Override
            public Props enrich(String term, Map<String, Object> entry) {
                return Props.EMPTY;
            }
        };

        var gathered = service(3, plain).gatherValues(Set.of("n:0", "n:1", "other"));

        assertThat(gathered).containsOnlyKeys("n:0", "n:1");
    }
}
