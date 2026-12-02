package edu.kit.datamanager.fdograph.core.model;

/**
 * People and organizations are not nodes of their own, but values, told apart by the namespace of their identifier.
 * A person is linked to its organizations by {@code AFFILIATED_WITH} and an organization to the one it is part of by
 * {@code HAS_PARENT}, as the ingest writes them.
 */
public final class Entities {

    public static final String PERSON = "person";
    public static final String ORGANIZATION = "organization";
    public static final String OTHER = "other";

    public static final String ORCID = "https://orcid.org/";
    public static final String ROR = "https://ror.org/";

    private Entities() {
    }

    public static String kind(String id) {
        if (id != null && id.startsWith(ORCID)) {
            return PERSON;
        }
        if (id != null && id.startsWith(ROR)) {
            return ORGANIZATION;
        }
        return OTHER;
    }
}
