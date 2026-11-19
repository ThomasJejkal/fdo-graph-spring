package edu.kit.datamanager.fdograph.core.model;

import java.util.List;

/** The result shapes of the query services. */
public final class Results {

    private Results() {
    }

    /** One value of an FDO that matched a search, with the score of that value alone. */
    public record Match(String term, String name, double score) {
    }

    /** An FDO by the summed score of its matching values, the best match first. */
    public record FdoHit(String term, double score, List<Match> matches) {
    }

    /**An InfoType that matched the search including the matching score.*/
    public record InfoTypeHit(String term, String name, double score) {
    }

    /** One mapping an info type takes part in, as subject or as object. */
    public record MappingRow(
            String subjectId,
            String subjectLabel,
            String predicateId,
            String objectId,
            String objectLabel,
            String mappingJustification,
            String mappingDate,
            String authorId,
            String authorLabel) {
    }

    public record ValueRow(String term, String name, long occurrences) {
    }

    public record Triple(String subject, String predicate, String object) {
    }
}
