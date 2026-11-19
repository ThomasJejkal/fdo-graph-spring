package edu.kit.datamanager.fdograph.api.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class Limits {

    static final long MAX = 10_000;
    static final String DEFAULT = "25";

    private Limits() {
    }

    static long check(long limit) {
        if (limit < 1 || limit > MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and " + MAX);
        }
        return limit;
    }

    static String text(String text) {
        if (text == null || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q must not be blank");
        }
        return text;
    }
}