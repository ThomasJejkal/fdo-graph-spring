package edu.kit.datamanager.fdograph.ingest.pipeline;

import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Attr;
import edu.kit.datamanager.fdograph.ingest.enrich.ValueEnricher;

/**
 * Everything one run gathered, each store under the name it was gathered from.
 *
 * @param records   the attributes of each FDO, in the order of the handle record
 * @param infoTypes the DTR entry of each info type; empty if it is unregistered
 * @param values    who gathered a value, and what
 */
public record Stores(
        Map<String, List<Attr>> records,
        Map<String, Map<String, Object>> infoTypes,
        Map<String, ValueEntry> values) {

    public record ValueEntry(ValueEnricher enricher, Map<String, Object> entry) {
    }
}