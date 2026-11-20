package edu.kit.datamanager.fdograph.core.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * One attribute of a handle record: an info type and its value. The unique hash is build from the into_type and
 * the value, such that in case there is another node with the same combination, it is deduplicated in the graph.
 *
 */
public record Attr(String infoType, String value) {

    /**
     * The unique hash of the {@code :Attribute} node.
     *
     * @return String The unique hash.
     */
    public String hash() {
        return hash(infoType + "\n" + value);
    }

    public static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        }catch(NoSuchAlgorithmException e) {
            return value;
        }
    }
}
