package edu.kit.datamanager.fdograph.ingest.graph;

import static edu.kit.datamanager.fdograph.testing.Fixtures.NAME;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_METHOD;
import static edu.kit.datamanager.fdograph.testing.Fixtures.NMR_TERM;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Comparator;

import edu.kit.datamanager.fdograph.core.model.Results.MappingRow;
import edu.kit.datamanager.fdograph.core.model.Results.ValueRow;
import edu.kit.datamanager.fdograph.core.query.InfoTypeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Neo4jTest
class InfoTypeServiceIT {

    private static final String DATE_CREATED = "21.T11148/29f92bd203dd3eaa5a1f";
    private static final String DATE_CREATED_RFC = "21.T11148/aafd5fb4c7222e2d950a";
    private static final String SCHEMA_DATE_CREATED = "schema:dateCreated";
    private static final String HAS_METADATA = "21.T11148/d0773859091aeb451528";
    private static final String HDO_HAS_METADATA = "hdo:HDO_00006069";
    private static final String EA_TERM = "http://purl.obolibrary.org/obo/CHMO_0001075";
    private static final String CURATION = "semapv:ManualMappingCuration";
    private static final String AUTHOR = "https://orcid.org/0000-0002-2818-5890";
    private static final String AUTHOR_NAME = "Said Fathalla";

    @Autowired
    InfoTypeService service;

    @Test
    void mappingsUnmapped() {
        assertThat(service.inspectMappings(NAME)).isEmpty();
    }

    @Test
    void mappingsBySubject() {
        assertThat(service.inspectMappings(HAS_METADATA)).containsExactly(new MappingRow(
                HAS_METADATA, "hasMetadata", "skos:exactMatch", HDO_HAS_METADATA,
                // a curie end is a :Predicate, which carries no name of its own
                null,
                CURATION, "2025-01-31", AUTHOR, AUTHOR_NAME));
    }

    @Test
    void mappingsByObject() {
        // both dates map onto schema:dateCreated, and stay subjects of their mapping
        var rows = service.inspectMappings(SCHEMA_DATE_CREATED).stream()
                .sorted(Comparator.comparing(MappingRow::subjectId)).toList();

        assertThat(rows).extracting(MappingRow::subjectId, MappingRow::subjectLabel, MappingRow::objectId)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(DATE_CREATED, "dateCreated", SCHEMA_DATE_CREATED),
                        org.assertj.core.groups.Tuple.tuple(DATE_CREATED_RFC, "dateCreatedRfc3339", SCHEMA_DATE_CREATED));
    }

    @Test
    void valuesUnknown() {
        assertThat(service.inspectValues("nosuchtype", 0, 25)).isEmpty();
    }

    @Test
    void values() {
        var rows = service.inspectValues(NMR_METHOD, 0,25).stream().sorted(Comparator.comparing(ValueRow::value)).toList();

        assertThat(rows).containsExactly(
                new ValueRow(NMR_TERM, "13C nuclear magnetic resonance spectroscopy", 1),
                new ValueRow(EA_TERM, "elemental analysis", 1));
    }

    @Test
    void valuesByPredicate() {
        // inspection is about the one type, so a predicate that only subsumes others holds nothing
        assertThat(service.inspectValues(SCHEMA_DATE_CREATED, 0,25)).isEmpty();
        assertThat(service.inspectValues(DATE_CREATED_RFC, 0,25)).extracting(ValueRow::value).containsExactlyInAnyOrder(
                "2015-05-11T00:00:00", "2023-09-18T00:00:00", "2024-12-03T00:00:00");
    }
}