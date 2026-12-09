
package com.fintech.platform.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.Map;

@RestControllerAdvice
public class FinancialExceptionHandler {

    private static final Logger log =
        LoggerFactory.getLogger(
            FinancialExceptionHandler.class
        );

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(
            ResourceNotFoundException ex) {

        return ResponseEntity.status(404)
            .body(Map.of(
                "code", "RESOURCE_NOT_FOUND",
                "message", ex.getMessage()
            ));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleIntegrity(
            DataIntegrityViolationException ex) {

        Throwable cause = ex.getMostSpecificCause();

        if (cause instanceof SQLException sql) {

            if ("23505".equals(sql.getSQLState())) {

                return ResponseEntity.status(409)
                    .body(Map.of(
                        "code", "DUPLICATE_RESOURCE",
                        "message", "Resource already exists"
                    ));
            }

            if ("23503".equals(sql.getSQLState())) {

                return ResponseEntity.status(409)
                    .body(Map.of(
                        "code", "REFERENCE_CONFLICT",
                        "message", "Related resource conflict"
                    ));
            }
        }

        log.error(
            "Unexpected integrity failure type={}",
            ex.getClass().getSimpleName()
        );

        return ResponseEntity.status(500)
            .body(Map.of(
                "code", "INTERNAL_ERROR",
                "message", "Unexpected server error"
            ));
    }
}
