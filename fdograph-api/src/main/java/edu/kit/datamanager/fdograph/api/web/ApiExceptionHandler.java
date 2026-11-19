package edu.kit.datamanager.fdograph.api.web;

import org.neo4j.driver.exceptions.ClientException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** A query the database rejects, such as a malformed Lucene search text, is the caller's. */
    @ExceptionHandler(ClientException.class)
    ProblemDetail clientError(ClientException e) {
        log.debug("Query rejected: {}", e.getMessage());
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problem.setTitle("The query was rejected by the database");
        return problem;
    }
}