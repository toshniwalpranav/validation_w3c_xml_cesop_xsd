package com.example.cesop.controller;

import java.util.Map;
import com.example.cesop.service.XmlCheckException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ErrorHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(XmlCheckException.class)
    public ResponseEntity<Map<String, Object>> xmlCheckFailed(XmlCheckException ex) {
        return ResponseEntity.unprocessableEntity()
                .body(Map.of("error", ex.getMessage() + " " + String.join(" | ", ex.getProblems()),
                             "problems", ex.getProblems()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> serverError(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", ex.getMessage() == null ? "Unexpected server error" : ex.getMessage()));
    }
}
