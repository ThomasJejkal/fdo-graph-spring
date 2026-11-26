package edu.kit.datamanager.fdograph.ingest.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Link;
import edu.kit.datamanager.fdograph.testing.Fixtures;
import org.junit.jupiter.api.Test;

class ScalerTest {

    private final Stores stores = Fixtures.stores();
    private final List<String> pids = List.copyOf(stores.records().keySet());

    @Test
    void scaleOneIsTheCorpusItself() {
        var enrichment = Enriching.enrichFdos(pids, stores);

        var scaled = Scaler.scaleFdos(pids, stores.records(), enrichment, 1);

        assertThat(scaled.pids()).isEqualTo(pids);
        assertThat(scaled.records()).isEqualTo(stores.records());
        assertThat(scaled.enrichment().infoTypes()).isEqualTo(enrichment.infoTypes());
    }

    @Test
    void scaleNMakesNIslandsOfNCopies() {
        var enrichment = Enriching.enrichFdos(pids, stores);

        var scaled = Scaler.scaleFdos(pids, stores.records(), enrichment, 3);

        assertThat(scaled.pids()).hasSize(pids.size() * 3 * 3).doesNotHaveDuplicates();
        assertThat(scaled.pids()).contains(
                pids.getFirst(), pids.getFirst() + "~c1", pids.getFirst() + "~i1", pids.getFirst() + "~i2~c2");
        assertThat(scaled.enrichment().infoTypes()).hasSize(enrichment.infoTypes().size() * 3);
    }

    @Test
    void copiesShareTheirIslandsAttributes() {
        var enrichment = Enriching.enrichFdos(pids, stores);

        var scaled = Scaler.scaleFdos(pids, stores.records(), enrichment, 2);

        var pid = pids.getFirst();
        assertThat(scaled.records().get(pid + "~i1")).isEqualTo(scaled.records().get(pid + "~i1~c1"));
        assertThat(scaled.records().get(pid + "~i1")).allSatisfy(attr -> {
            assertThat(attr.infoType()).endsWith("~i1");
            assertThat(attr.value()).endsWith("~i1");
        });
    }

    @Test
    void tagsEveryWordOfAnIslandsSearchableText() {
        assertThat(Scaler.tag("elemental analysis", 0)).isEqualTo("elemental analysis");
        assertThat(Scaler.tag("elemental analysis", 2)).isEqualTo("elementalzz2 analysiszz2");
        // Unicode-aware \w, as in Python
        assertThat(Scaler.tag("größe 13C", 1)).isEqualTo("größezz1 13Czz1");
    }

    @Test
    void literalsAreNamedAfterTheirTermBeforeScaling() {
        var enrichment = Enriching.enrichFdos(pids, stores);

        var scaled = Scaler.scaleFdos(pids, stores.records(), enrichment, 2);

        // `Dataset` is a resourceType, so it names itself, and its island copy is tagged
        assertThat(scaled.enrichment().value("Dataset").name()).isEqualTo("Dataset");
        assertThat(scaled.enrichment().value("Dataset~i1").name()).isEqualTo("Datasetzz1");
    }

    @Test
    void everyIslandGetsItsOwnCopyOfTheLinks() {
        var enrichment = Enriching.enrichFdos(pids, stores);
        assertThat(enrichment.links(Fixtures.ORCID_AT_RWTH)).isNotEmpty();

        var scaled = Scaler.scaleFdos(pids, stores.records(), enrichment, 2);

        var links = scaled.enrichment().links();
        assertThat(links).hasSize(enrichment.links().size() * 2);
        assertThat(links.get(Fixtures.ORCID_AT_RWTH)).isEqualTo(enrichment.links(Fixtures.ORCID_AT_RWTH));
        // the copy of the ORCiD links to the copy of the organization, not to the original
        assertThat(links.get(Fixtures.ORCID_AT_RWTH + "~i1"))
                .containsExactly(new Link("AFFILIATED_WITH", Fixtures.RWTH + "~i1"));
        assertThat(scaled.enrichment().values()).containsKey(Fixtures.RWTH + "~i1");
    }

    @Test
    void mappingAuthorsAreScaledWithTheirLinks() {
        var mappings = Fixtures.mappings();
        var enrichment = Enriching.enrichMappings(mappings, stores);

        var scaled = Scaler.scaleMappings(mappings, enrichment, 2);

        assertThat(scaled.enrichment().links(Fixtures.AWI_AUTHOR + "~i1"))
                .containsExactly(new Link("AFFILIATED_WITH", Fixtures.AWI + "~i1"));
        assertThat(scaled.enrichment().links(Fixtures.AWI + "~i1"))
                .containsExactly(new Link("HAS_PARENT", Fixtures.HELMHOLTZ + "~i1"));
    }

    @Test
    void scalesMappingsAlongTheIslandAxisOnly() {
        var mappings = Fixtures.mappings();
        var enrichment = Enriching.enrichMappings(mappings, stores);

        var scaled = Scaler.scaleMappings(mappings, enrichment, 2);

        assertThat(scaled.mappings()).hasSize(mappings.size() * 2);
        var island = scaled.mappings().get(mappings.size());
        assertThat(island.subject().name()).endsWith("~i1");
        assertThat(island.object().curie()).endsWith("~i1");
        assertThat(island.object().prefix()).isEqualTo(mappings.getFirst().object().prefix());
        assertThat(island.author()).endsWith("~i1");
        assertThat(scaled.enrichment().value(island.author()).name()).isNotNull().contains("zz1");
    }
}