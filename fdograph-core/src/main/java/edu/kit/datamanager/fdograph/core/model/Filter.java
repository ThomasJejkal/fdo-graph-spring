package edu.kit.datamanager.fdograph.core.model;

import java.util.List;

/**
 * A single filter entry which consits of an infotype and one or more values. An FDO satisfies a filter if it contains
 * an attribute of infotype and its value is in the provided list. If infotype is null, the value may be assigned
 * to any attribute to make the FDO match.
 */
public record Filter(String infoType, List<String> values) {
}
