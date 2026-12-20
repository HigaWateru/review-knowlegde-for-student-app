package com.eduplatform.backend.common.web;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
        boolean success,
        String errorCode,
        String message,
        List<String> details,
        Instant timestamp
) {
    public static ErrorResponse of(String errorCode, String message, List<String> details) {
        return new ErrorResponse(false, errorCode, message, details, Instant.now());
    }
}
