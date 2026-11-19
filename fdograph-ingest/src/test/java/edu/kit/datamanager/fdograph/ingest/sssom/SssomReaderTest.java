package edu.kit.datamanager.fdograph.ingest.sssom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import edu.kit.datamanager.fdograph.core.model.Mapping;
import edu.kit.datamanager.fdograph.testing.Fixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SssomReaderTest {

    private static final String HEADER = """
            #curie_map:
            #   hdl: https://hdl.handle.net/
            #   Schema: https://schema.org/
            #   orcid: https://orcid.org/
            #mapping_set_id: http://example.org/set
            """;
    private static final String COLUMNS =
            "subject_id\tsubject_label\tpredicate_id\tobject_id\tobject_label\tmapping_justification\tauthor_id\tmapping_date";
    private static final String AUTHOR = "https://orcid.org/0000-0002-2818-5890";

    private static List<Mapping> parse(String text) {
        return SssomReader.parse(text.lines().toList(), "test");
    }

    @Test
    void readsTheFixtureMappings() {
        var mappings = Fixtures.mappings();

        assertThat(mappings).hasSize(6);
        var first = mappings.getFirst();
        assertThat(first.subject().curie()).isEqualTo("hdl:21.T11148/29f92bd203dd3eaa5a1f");
        assertThat(first.subject().isHandle()).isTrue();
        assertThat(first.subject().name()).isEqualTo("21.T11148/29f92bd203dd3eaa5a1f");
        assertThat(first.subject().namespace()).isEqualTo("https://hdl.handle.net/");
        assertThat(first.predicate()).isEqualTo("skos:exactMatch");
        assertThat(first.object().prefix()).isEqualTo("schema");
        assertThat(first.object().namespace()).isEqualTo("https://schema.org/");
        assertThat(first.mappingJustification()).isEqualTo("semapv:ManualMappingCuration");
        assertThat(first.author()).isEqualTo(AUTHOR);
        assertThat(first.mappingDate()).isEqualTo("2025-01-31");
    }

    @Test
    void splitsCuriesOnTheFirstColonAndLowercasesThePrefix() {
        var mappings = parse(HEADER + COLUMNS + "\n"
                + "hdl:21.T1/a\tx\tskos:exactMatch\tSchema:date:Created\ty\tsemapv:Manual\t" + AUTHOR + "\t2025-01-31\n");

        var object = mappings.getFirst().object();
        assertThat(object.curie()).isEqualTo("Schema:date:Created");
        assertThat(object.prefix()).isEqualTo("schema");
        assertThat(object.name()).isEqualTo("date:Created");
        assertThat(object.namespace()).isEqualTo("https://schema.org/");
    }

    @Test
    void takesTheFirstOfSeveralAuthors() {
        var mappings = parse(HEADER + COLUMNS + "\n"
                + "hdl:21.T1/a\tx\tskos:exactMatch\tschema:b\ty\tsemapv:Manual\t" + AUTHOR + "|https://orcid.org/0000-0000-0000-0001\t2025-01-31\n");

        assertThat(mappings.getFirst().author()).isEqualTo(AUTHOR);
    }

    @Test
    void inheritsWhatTheMappingSetStatesOnce() {
        String text = HEADER + "#mapping_justification: semapv:ManualMappingCuration\n"
                + "#mapping_date: 2025-01-31\n#author_id:\n#  - " + AUTHOR + "\n"
                + "subject_id\tpredicate_id\tobject_id\n"
                + "hdl:21.T1/a\tskos:exactMatch\tschema:b\n";

        var mapping = parse(text).getFirst();

        assertThat(mapping.mappingJustification()).isEqualTo("semapv:ManualMappingCuration");
        assertThat(mapping.mappingDate()).isEqualTo("2025-01-31");
        assertThat(mapping.author()).isEqualTo(AUTHOR);
    }

    @Test
    void rejectsAnAuthorThatIsNoOrcid() {
        assertThatThrownBy(() -> parse(HEADER + COLUMNS + "\n"
                + "hdl:21.T1/a\tx\tskos:exactMatch\tschema:b\ty\tsemapv:Manual\thttps://example.org/me\t2025-01-31\n"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("row 1")
                .hasMessageContaining("ORCID");
    }

    @Test
    void rejectsAPrefixTheCurieMapLacks() {
        assertThatThrownBy(() -> parse(HEADER + COLUMNS + "\n"
                + "hdl:21.T1/a\tx\tskos:exactMatch\tnope:b\ty\tsemapv:Manual\t" + AUTHOR + "\t2025-01-31\n"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nope");
    }

    @Test
    void rejectsAMissingColumnAndAMissingCurieMap() {
        assertThatThrownBy(() -> parse(HEADER + "subject_id\tpredicate_id\n"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("object_id");
        assertThatThrownBy(() -> parse(COLUMNS + "\n"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("curie_map");
    }

    @Test
    void readsTheTsvFilesOfADirectoryInNameOrder(@TempDir Path dir) throws Exception {
        String row = "hdl:21.T1/a\tx\tskos:exactMatch\tschema:%s\ty\tsemapv:Manual\t" + AUTHOR + "\t2025-01-31\n";
        Files.writeString(dir.resolve("b.tsv"), HEADER + COLUMNS + "\n" + row.formatted("fromB"));
        Files.writeString(dir.resolve("a.tsv"), HEADER + COLUMNS + "\n" + row.formatted("fromA"));
        Files.writeString(dir.resolve("notes.md"), "not a mapping set");

        var mappings = SssomReader.readDirectory(dir);

        assertThat(mappings).extracting(m -> m.object().name()).containsExactly("fromA", "fromB");
    }

    @Test
    void readsTheRealMappingFilesOfTheProject() {
        Path mappings = Path.of("..", "..", "data", "mappings");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(mappings), "no ../../data/mappings");

        var read = SssomReader.readDirectory(mappings);

        assertThat(read).isNotEmpty();
        assertThat(read).allSatisfy(m -> assertThat(m.author()).startsWith("https://orcid.org/"));
    }
}