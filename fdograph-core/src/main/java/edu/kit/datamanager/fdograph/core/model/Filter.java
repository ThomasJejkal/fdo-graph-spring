package edu.kit.datamanager.fdograph.core.model;

import java.util.List;

/**
 * A single filter entry which consits of an infotype and one or more values. An FDO satisfies a filter if it contains
 * an attribute of infotype and its value is in the provided list. If infotype is null, the value may be assigned
 * to any attribute to make the FDO match.
 *
 * <p>By default, a value matches if the stored value contains it, ignoring case. With {@code exact}, the stored value
 * has to equal it, which is what picking a value from a list means, and which the database answers from its index
 * instead of by looking at every value. A filter without {@code exact} is not exact, so requests written before it
 * existed keep working.
 *
 * <p>A filter with an info type and no values only asks for the FDO to have an attribute of that type, whatever its
 * value.
 */
public record Filter(String infoType, List<String> values, Boolean exact) {

    public Filter {
        values = values == null ? List.of() : values;
        exact = exact != null && exact;
    }

    public Filter(String infoType, List<String> values) {
        this(infoType, values, false);
    }

    /** True for a filter that names an info type but no value. */
    public boolean typeOnly() {
        return infoType != null && values.isEmpty();
    }
}
