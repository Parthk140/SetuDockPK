package com.docker.setudockpk.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.context.request.WebRequest;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    
    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleException(Exception ex, WebRequest request) {
        String errorMessage = ex.getMessage();
        if (errorMessage == null) {
            errorMessage = ex.getClass().getSimpleName() + " occurred";
        }
        
        // Suppress favicon.ico errors (browsers automatically request this)
        if (errorMessage != null && errorMessage.contains("favicon.ico")) {
            // Don't log favicon errors - they're just noise
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        
        log.error("Exception occurred: {}", errorMessage, ex);
        
        // Check if this is an SSE request
        String acceptHeader = request.getHeader("Accept");
        if (acceptHeader != null && acceptHeader.contains("text/event-stream")) {
            // For SSE requests, return a simple text response
            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.TEXT_PLAIN)
                    .body("Error: " + errorMessage);
        }
        
        // For regular requests, return JSON
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", errorMessage));
    }
}
