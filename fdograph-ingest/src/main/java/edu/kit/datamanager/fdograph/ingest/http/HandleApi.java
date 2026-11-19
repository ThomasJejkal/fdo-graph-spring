package edu.kit.datamanager.fdograph.ingest.http;

import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import edu.kit.datamanager.fdograph.core.model.Attr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.sqlite.date.DateFormatUtils;

/** What the two stores that are no enricher's fetch: handle records and DTR type definitions. */
@Component
public class HandleApi {

    private static final Logger log = LoggerFactory.getLogger(HandleApi.class);

    private final HttpFetcher http;
    private final String baseUrl;

    @Autowired
    public HandleApi(HttpFetcher http) {
        this(http, "https://hdl.handle.net/");
    }

    HandleApi(HttpFetcher http, String baseUrl) {
        this.http = http;
        this.baseUrl = baseUrl;
    }

    /** Fetch a single FDO record from handle.net
     *  As a result, a list of Attr will be returned for further processing.
     *
     * @param pid The PID of the FDO.
     *
     * @return The list of contained attributes.
     */
    @SuppressWarnings("unchecked")
    public List<Attr> fetchRecord(String pid) {
        var record = http.getJson(baseUrl + "api/handles/" + pid, Map.of());
        var attributes = new ArrayList<Attr>();
        //Iterate through all record values
        for (Object entry : (List<Object>) record.get("values")) {
            var attr = (Map<String, Object>) entry;
            //Obtain type and check for special type
            String infoType = (String) attr.get("type");
            //TODO: Use URL as landing page attribute?
            if (infoType.equals("URL") || infoType.startsWith("HS_")) {
                continue;
            }

            //process data property, i.e., attribute payload
            var data = (Map<String, Object>) attr.get("data");
            if (data == null || !"string".equals(data.get("format"))) {
                throw new IllegalStateException("Unexpected format %s for %s".formatted(
                        data == null ? null : data.get("format"), infoType));
            }
            attributes.add(new Attr(infoType, (String) data.get("value")));
        }
        return attributes;
    }

    /** Fetch a single info type using the Data Type Registry.
     *
     * @param typePid The PID of the type definition.
     *
     * @return A map of parsed attributes of the type definition.
     */
    public Map<String, Object> fetchInfoType(String typePid) {
        var response = http.get(baseUrl + typePid + "?locatt=view:json", Map.of());
        if (response.status() == 400 || response.status() == 404) {
            log.warn("Unregistered information type {}", typePid);
            return Map.of();
        }
        if (response.isError()) {
            throw new HttpFetcher.HttpFetchException(baseUrl + typePid, response);
        }
        return parseNested(http.parseObject(response.body()));
    }

    /** Parses strings holding JSON objects, e.g. the validationSchema, wherever they are. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseNested(Map<String, Object> object) {
        object.replaceAll((key, value) -> parseNestedValue(value));
        return object;
    }

    @SuppressWarnings("unchecked")
    private Object parseNestedValue(Object value) {
        if (value instanceof String text && text.startsWith("{")) {
            try {
                return parseNested(http.parseObject(text));
            } catch (RuntimeException notJson) {
                return value;
            }
        }
        if (value instanceof Map<?, ?> map) {
            return parseNested((Map<String, Object>) map);
        }
        if (value instanceof List<?> list) {
            return list.stream().map(this::parseNestedValue).toList();
        }
        return value;
    }
}