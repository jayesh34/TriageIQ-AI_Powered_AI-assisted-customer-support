package com.triageiq.common;

import org.springframework.http.HttpStatus;

public class TriageException extends RuntimeException {
    private final HttpStatus status;
    private final String problemType;

    public TriageException(HttpStatus status, String message, String problemType) {
        super(message);
        this.status = status;
        this.problemType = problemType;
    }

    public HttpStatus status() {
        return status;
    }

    public String problemType() {
        return problemType;
    }
}
