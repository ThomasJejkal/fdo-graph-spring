package edu.kit.datamanager.fdograph.core.model;

/**
 * One attribute of a handle record: an info type and its value.
 *
 * @TODO Check behaviour in case there are multiple entries with the same key-value-combination.
 */
public record Attr(String infoType, String value) {

    /**
     * The unique key of the {@code :Attribute} node.
     *
     * @return String The unique key.
     */
    public String key() {
        return infoType + "\n" + value;
    }
}
