package edu.kit.datamanager.fdograph.ingest.http;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;

import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryListener;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.retry.Retryable;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP: the requests, and the retries they get. A server error (5xx) or a failed connection (reset,
 * HTTP/2 GOAWAY, timeout) is tried again up to {@value #MAX_RETRIES} times, a few seconds apart, as the
 * APIs behind it are known to hiccup; any other status is the caller's to judge.
 */
@Component
public class HttpFetcher {

    private static final Logger log = LoggerFactory.getLogger(HttpFetcher.class);

    private static final int SERVER_ERROR = 500;
    private static final int MAX_RETRIES = 5;

    private final RestClient client;
    private final RetryTemplate retry;
    private final JsonMapper json;

    @Autowired
    public HttpFetcher(JsonMapper json) {
        this(json, Duration.ofSeconds(5));
    }

    public HttpFetcher(JsonMapper json, Duration retryDelay) {
        // HTTP/1.1 only: www.ebi.ac.uk keeps ending HTTP/2 connections with GOAWAY; keep-alive still pools per host
        var httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .executor(Executors.newVirtualThreadPerTaskExecutor())
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.client = RestClient.builder().requestFactory(factory).build();
        this.json = json;
        this.retry = new RetryTemplate(RetryPolicy.builder()
                .predicate(HttpFetcher::isTransient)
                .maxRetries(MAX_RETRIES)
                .delay(retryDelay)
                .build());
        this.retry.setRetryListener(new RetryListener() {
            @Override
            public void onRetryFailure(RetryPolicy policy, Retryable<?> retryable, Throwable throwable) {
                log.warn("{} failed ({}), trying again", retryable.getName(), throwable.getMessage());
            }
        });
    }

    public record Response(int status, String body) {

        public boolean isError() {
            return status >= 400;
        }
    }

    /** Raised for a failed request, with the response it failed on. */
    public static class HttpFetchException extends RuntimeException {

        private final transient Response response;

        public HttpFetchException(String url, Response response) {
            super("GET %s failed with status %d".formatted(url, response.status()));
            this.response = response;
        }

        public int status() {
            return response.status();
        }
    }

    private static class ServerErrorException extends RuntimeException {

        private final transient Response response;

        ServerErrorException(Response response) {
            super("Server error " + response.status());
            this.response = response;
        }
    }

    /** The response of a GET, the last one if the server kept failing. Never throws on a status. */
    public Response get(String url, Map<String, String> headers) {
        try {
            return retry.execute(new Retryable<Response>() {
                @Override
                public String getName() {
                    return "GET " + url;
                }

                @Override
                public Response execute() {
                    return fetch(url, headers);
                }
            });
        } catch (RetryException e) {
            if (e.getCause() instanceof ServerErrorException last) {
                return last.response;
            }
            throw new IllegalStateException(
                    "GET %s failed after %d attempts".formatted(url, MAX_RETRIES + 1), e.getCause());
        }
    }

    private Response fetch(String url, Map<String, String> headers) {
        Response response = client.get()
                .uri(URI.create(url))
                .headers(h -> headers.forEach(h::set))
                .exchange((request, result) ->
                        new Response(result.getStatusCode().value(), result.bodyTo(String.class)));
        if (response.status() >= SERVER_ERROR) {
            throw new ServerErrorException(response);
        }
        return response;
    }

    private static boolean isTransient(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ServerErrorException || t instanceof IOException) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }
    /** Like {@link #get} but a status of 400 or above raises {@link HttpFetchException}. */
    public Response getOk(String url, Map<String, String> headers) {
        Response response = get(url, headers);
        if (response.isError()) {
            throw new HttpFetchException(url, response);
        }
        return response;
    }

    public Map<String, Object> getJson(String url, Map<String, String> headers) {
        return parseObject(getOk(url, headers).body());
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> parseObject(String body) {
        return json.readValue(body, Map.class);
    }
}