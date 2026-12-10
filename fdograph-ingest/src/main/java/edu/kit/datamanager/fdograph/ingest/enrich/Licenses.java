package edu.kit.datamanager.fdograph.ingest.enrich;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import edu.kit.datamanager.fdograph.core.model.Props;
import edu.kit.datamanager.fdograph.ingest.http.HttpFetcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Names and descriptions of licenses given as SPDX, Creative Commons or CDLA URLs. SPDX has an API for all
 * of them, so the Creative Commons and CDLA URLs are mapped to their SPDX identifier and resolved there. Where
 * SPDX does not know the license (or an identifier cannot be derived), the name and description come from
 * the URL alone.
 */
@Component
public class Licenses implements ValueEnricher {

    private static final int NOT_FOUND = 404;
    private static final String API = "https://spdx.org/licenses/";

    private static final Pattern SPDX_URL = Pattern.compile(
            "^https?://(?:www\\.)?spdx\\.org/licenses/([A-Za-z0-9.+-]+?)(?:\\.json|\\.html|\\.txt)?/?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CREATIVE_COMMONS_URL = Pattern.compile(
            "^https?://(?:www\\.)?creativecommons\\.org/(?:licenses|publicdomain)/"
                    + "(by(?:-nc)?(?:-sa|-nd)?|zero|mark)/(\\d\\.\\d)(?:/([a-z]{2,3}))?"
                    + "(?:/(?:legalcode|deed)(?:\\.[a-z_-]+)?)?/?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CDLA_URL = Pattern.compile(
            "^https?://(?:www\\.)?cdla\\.(?:dev|io)/(permissive|sharing)-(\\d)-(\\d)/?$", Pattern.CASE_INSENSITIVE);

    private static final Pattern CREATIVE_COMMONS_ID = Pattern.compile(
            "^CC-(BY(?:-NC)?(?:-SA|-ND)?)-(\\d\\.\\d)(?:-([A-Z]+))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CC0_ID = Pattern.compile("^CC0-(\\d\\.\\d)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CDLA_ID = Pattern.compile(
            "^CDLA-(Permissive|Sharing)-(\\d\\.\\d)$", Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> CC_TITLES = Map.of(
            "BY", "Attribution",
            "BY-SA", "Attribution-ShareAlike",
            "BY-NC", "Attribution-NonCommercial",
            "BY-NC-SA", "Attribution-NonCommercial-ShareAlike",
            "BY-ND", "Attribution-NoDerivs",
            "BY-NC-ND", "Attribution-NonCommercial-NoDerivs");

    private static final Map<String, String> CC_TERMS = Map.of(
            "BY", "Others may share and adapt the work, also commercially, if the creator is credited.",
            "BY-SA", "Others may share and adapt the work, also commercially, if the creator is credited and "
                    + "adaptations are shared under the same license.",
            "BY-NC", "Others may share and adapt the work for non-commercial purposes only, if the creator is credited.",
            "BY-NC-SA", "Others may share and adapt the work for non-commercial purposes only, if the creator is "
                    + "credited and adaptations are shared under the same license.",
            "BY-ND", "Others may share the unchanged work, also commercially, if the creator is credited.",
            "BY-NC-ND", "Others may share the unchanged work for non-commercial purposes only, if the creator is credited.");

    private static final String CC0_TERMS = "The creator waives all rights to the work as far as legally possible, "
            + "which dedicates it to the public domain.";
    private static final String PDM_TERMS = "Marks a work that is free of known copyright restrictions, i.e. "
            + "that is in the public domain.";
    private static final Map<String, String> CDLA_TERMS = Map.of(
            "PERMISSIVE", "Permits use, modification and sharing of the data with few conditions; "
                    + "there are no restrictions on the results of using the data.",
            "SHARING", "Permits use, modification and sharing of the data, if the data is shared under the same "
                    + "agreement; there are no restrictions on the results of using the data.");

    /** What the URL tells about a license, without any API: its SPDX identifier if it has one. */
    private record Known(String id, String name, String terms, List<String> altNames) {
    }

    private final HttpFetcher http;
    private final String api;

    @Autowired
    public Licenses(HttpFetcher http) {
        this(http, API);
    }

    public Licenses(HttpFetcher http, String api) {
        this.http = http;
        this.api = api;
    }

    @Override
    public int threads() {
        return 2;
    }

    /** The SPDX license list is released about quarterly, and a license text never changes. */
    @Override
    public Duration ttl() {
        return Duration.ofDays(30);
    }

    @Override
    public boolean matches(String term) {
        return known(term) != null;
    }

    /**
     * The entry has the same keys wherever it came from: {@code source} ({@code spdx} or {@code url}),
     * {@code licenseId} if there is one, {@code name}, {@code description} and {@code altNames}.
     */
    @Override
    public Map<String, Object> fetch(String term) {
        var known = known(term);
        if (known == null) {
            return Map.of();
        }
        var spdx = known.id() == null ? Map.<String, Object>of() : fetchSpdx(known.id());
        var entry = new LinkedHashMap<String, Object>();
        entry.put("source", spdx.isEmpty() ? "url" : "spdx");
        entry.put("licenseId", spdx.isEmpty() ? known.id() : spdx.get("licenseId"));
        entry.put("name", spdx.isEmpty() ? (known.name() == null ? known.id() : known.name()) : spdx.get("name"));
        entry.put("description", describe(known, spdx));
        entry.put("altNames", known.altNames());
        return entry;
    }

    @Override
    public Props enrich(String term, Map<String, Object> entry) {
        if (entry == null || (entry.get("name") == null && entry.get("description") == null)) {
            return Props.EMPTY;
        }
        var altNames = new ArrayList<String>();
        altNames.add((String) entry.get("licenseId"));
        altNames.addAll(OBOOntologyTerms.asStrings(entry.get("altNames")));
        return Props.of((String) entry.get("name"), altNames, (String) entry.get("description"));
    }

    private Map<String, Object> fetchSpdx(String id) {
        try {
            return http.getJson(api + id + ".json", Map.of("Accept", "application/json"));
        } catch (HttpFetcher.HttpFetchException e) {
            if (e.status() == NOT_FOUND) { // an identifier SPDX does not list
                return Map.of();
            }
            throw e;
        }
    }

    /** The terms in a sentence, if known, then what SPDX says about the license. */
    private static String describe(Known known, Map<String, Object> spdx) {
        var parts = new ArrayList<String>();
        if (known.terms() != null) {
            parts.add(known.terms());
        }
        if (!spdx.isEmpty()) {
            parts.add("SPDX license %s.".formatted(spdx.get("licenseId")));
            if (Boolean.TRUE.equals(spdx.get("isOsiApproved"))) {
                parts.add("OSI approved.");
            }
            if (Boolean.TRUE.equals(spdx.get("isFsfLibre"))) {
                parts.add("FSF free/libre.");
            }
            if (Boolean.TRUE.equals(spdx.get("isDeprecatedLicenseId"))) {
                parts.add("Deprecated SPDX identifier.");
            }
            if (spdx.get("licenseComments") instanceof String comments && !comments.isBlank()) {
                parts.add(comments.strip());
            }
        }
        return parts.isEmpty() ? null : String.join(" ", parts);
    }

    private static Known known(String term) {
        if (term == null) {
            return null;
        }
        Matcher spdx = SPDX_URL.matcher(term);
        if (spdx.matches()) {
            return forId(spdx.group(1));
        }
        Matcher cc = CREATIVE_COMMONS_URL.matcher(term);
        if (cc.matches()) {
            return fromCreativeCommons(cc.group(1).toUpperCase(), cc.group(2), cc.group(3));
        }
        Matcher cdla = CDLA_URL.matcher(term);
        if (cdla.matches()) {
            return forId("CDLA-%s-%s.%s".formatted(cdla.group(1), cdla.group(2), cdla.group(3)));
        }
        return null;
    }

    private static Known fromCreativeCommons(String code, String version, String jurisdiction) {
        return switch (code) {
            case "ZERO" -> forId("CC0-" + version);
            case "MARK" -> new Known(null, "Creative Commons Public Domain Mark " + version, PDM_TERMS,
                    List.of("CC PDM " + version));
            default -> forId("CC-%s-%s%s".formatted(code, version,
                    jurisdiction == null ? "" : "-" + jurisdiction.toUpperCase()));
        };
    }

    /** What an SPDX identifier tells on its own; the name is left to SPDX for all but the families known here. */
    private static Known forId(String id) {
        Matcher cc = CREATIVE_COMMONS_ID.matcher(id);
        if (cc.matches()) {
            String code = cc.group(1).toUpperCase();
            String version = cc.group(2);
            String jurisdiction = cc.group(3) == null
                    ? (version.equals("4.0") ? "International" : "Unported")
                    : cc.group(3).toUpperCase();
            return new Known(id.toUpperCase(),
                    "Creative Commons %s %s %s".formatted(CC_TITLES.get(code), version, jurisdiction),
                    CC_TERMS.get(code), List.of("CC %s %s".formatted(code, version)));
        }
        Matcher cc0 = CC0_ID.matcher(id);
        if (cc0.matches()) {
            return new Known("CC0-" + cc0.group(1), "Creative Commons Zero v%s Universal".formatted(cc0.group(1)),
                    CC0_TERMS, List.of("CC0 " + cc0.group(1)));
        }
        Matcher cdla = CDLA_ID.matcher(id);
        if (cdla.matches()) {
            String kind = cdla.group(1).substring(0, 1).toUpperCase() + cdla.group(1).substring(1).toLowerCase();
            return new Known("CDLA-%s-%s".formatted(kind, cdla.group(2)),
                    "Community Data License Agreement %s %s".formatted(kind, cdla.group(2)),
                    CDLA_TERMS.get(kind.toUpperCase()), List.of());
        }
        return new Known(id, null, null, List.of());
    }
}
