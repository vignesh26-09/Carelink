package com.learning.carelink.common.error;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class RetryAfterException extends ResponseStatusException {
    private final long retryAfterSeconds;
    public RetryAfterException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS,"Too many attempts. Please wait before trying again.");
        this.retryAfterSeconds=Math.max(1,retryAfterSeconds);
    }
    public long retryAfterSeconds() { return retryAfterSeconds; }
}
