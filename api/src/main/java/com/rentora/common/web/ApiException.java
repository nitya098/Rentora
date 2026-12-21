package com.rentora.common.web;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/**
 * An expected failure with a message that is safe to show the user, e.g. "Invalid or expired code".
 * {@link GlobalExceptionHandler} turns it into a problem-detail response with the given status.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;
    private final Duration retryAfter;

    public ApiException(HttpStatus status, String title, String detail) {
        this(status, title, detail, null);
    }

    public ApiException(HttpStatus status, String title, String detail, Duration retryAfter) {
        super(detail);
        this.status = status;
        this.title = title;
        this.retryAfter = retryAfter;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    /** For 429 responses: how long the client should wait. May be {@code null}. */
    public Duration getRetryAfter() {
        return retryAfter;
    }
}
