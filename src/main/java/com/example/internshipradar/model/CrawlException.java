package com.example.internshipradar.model;

public class CrawlException extends RuntimeException {
    private final String errorCode; // HTTP_403 / TIMEOUT / PARSE_ERROR / EMPTY_BODY

    public CrawlException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
