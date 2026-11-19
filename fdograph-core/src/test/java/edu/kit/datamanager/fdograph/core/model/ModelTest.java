package edu.kit.datamanager.fdograph.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.graph.GraphWriter;
import org.junit.jupiter.api.Test;

class ModelTest {

    @Test
    void anAttributeKeyJoinsInfoTypeAndValueWithANewline() {
        assertThat(new Attr("21.T1/name", "Foo").key()).isEqualTo("21.T1/name\nFoo");
    }

    @Test
    void propsMapOnlyHoldsTheFieldsThatAreSet() {
        assertThat(Props.EMPTY.toMap()).isEmpty();
        assertThat(Props.of("n", List.of("a"), "d").toMap())
                .containsExactly(Map.entry("name", "n"), Map.entry("alt_names", List.of("a")), Map.entry("description", "d"));
        assertThat(Props.ofDescription("d").toMap()).containsOnlyKeys("description");
    }

    @Test
    void aValueOfALiteralInfoTypeSpeaksForItself() {
        assertThat(GraphWriter.literalProps(Props.ofName("licenseName"), "MIT")).isEqualTo(Props.ofName("MIT"));
        assertThat(GraphWriter.literalProps(Props.ofName("resourceType"), "Dataset")).isEqualTo(Props.ofName("Dataset"));
        assertThat(GraphWriter.literalProps(Props.ofName("Description"), "Some text")).isEqualTo(Props.ofDescription("Some text"));
        assertThat(GraphWriter.literalProps(Props.ofName("contact"), "x")).isEqualTo(Props.EMPTY);
        assertThat(GraphWriter.literalProps(Props.EMPTY, "x")).isEqualTo(Props.EMPTY);
    }

    @Test
    void curiesAreSplitOnTheFirstColon() {
        var curie = Curie.parse("HDL:21.T1/a:b", Map.of("hdl", "https://hdl.handle.net/"));

        assertThat(curie.prefix()).isEqualTo("hdl");
        assertThat(curie.name()).isEqualTo("21.T1/a:b");
        assertThat(curie.curie()).isEqualTo("HDL:21.T1/a:b");
        assertThat(curie.isHandle()).isTrue();
        assertThatThrownBy(() -> Curie.parse("nocolon", Map.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void distinctAttributesAreKeyedAndLiteralsNamed() {
        var records = Map.of("fdo", List.of(
                new Attr("t/type", "Dataset"), new Attr("t/type", "Dataset"), new Attr("t/other", "x")));
        var enrichment = new Enrichment(
                Map.of("t/type", Props.ofName("resourceType"), "t/other", Props.ofName("other")),
                Map.of("Dataset", Props.EMPTY, "x", Props.EMPTY));

        var attributes = GraphWriter.collectAttributeNodes(List.of("fdo"), records, enrichment);
        var infoTypes = GraphWriter.collectInfoTypeNodes(List.of("fdo"), records, enrichment);

        assertThat(attributes).hasSize(2);
        assertThat(attributes.getFirst()).containsEntry("attribute", "t/type\nDataset")
                .containsEntry("enriched_value", Map.of("name", "Dataset"));
        assertThat(attributes.get(1)).containsEntry("enriched_value", Map.of());
        assertThat(infoTypes).extracting(row -> row.get("info_type")).containsExactly("t/type", "t/other");
    }
}