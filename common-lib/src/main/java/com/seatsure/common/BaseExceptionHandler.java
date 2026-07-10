package com.seatsure.common;

import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;

public abstract class BaseExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException error) {
        return err(400, "VALIDATION_ERROR",
                error.getBindingResult().getAllErrors().getFirst().getDefaultMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> invalidRequest(IllegalArgumentException error) {
        return err(400, "INVALID_REQUEST", error.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> responseStatus(ResponseStatusException error) {
        return err(error.getStatusCode().value(), "REQUEST_REJECTED", error.getReason());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> generic(Exception error) {
        return err(500, "INTERNAL_ERROR", "An unexpected error occurred");
    }

    protected ResponseEntity<ApiError> err(int status, String code, String message) {
        return ResponseEntity.status(status)
                .body(new ApiError(Instant.now(), status, code, message, MDC.get("traceId")));
    }
}
