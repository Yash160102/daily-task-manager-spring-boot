package com.yash.dailytasks.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;

/** NotFound is used for missing rows AND for rows owned by another user:
 *  returning 404 (not 403) means a user cannot even tell whether another
 *  user's task/tracker exists by guessing its id. */
public class ApiExceptions {
    public static class NotFound extends RuntimeException {
        public NotFound(String message) { super(message); }
    }
    public static class BadRequest extends RuntimeException {
        public BadRequest(String message) { super(message); }
    }
    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }

    @RestControllerAdvice
    public static class Handler {
        @ExceptionHandler(NotFound.class)
        public ResponseEntity<Map<String, String>> notFound(NotFound e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
        @ExceptionHandler(BadRequest.class)
        public ResponseEntity<Map<String, String>> badRequest(BadRequest e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
        }
        @ExceptionHandler(Conflict.class)
        public ResponseEntity<Map<String, String>> conflict(Conflict e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        }
    }
}
