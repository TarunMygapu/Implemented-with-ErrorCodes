package com.application.exception;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @Autowired
    private ErrorMessageProvider errorMessageProvider;

    private ResponseEntity<String> text(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(MediaType.TEXT_PLAIN)
                .body(message);
    }

    // 404 - Not found
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<String> handleNotFound(ResourceNotFoundException ex) {
        String code = ErrorCode.NOT_FOUND.value(); // APP-00003
        String msg  = code + ": " + errorMessageProvider.getMessage(code);
        return text(HttpStatus.NOT_FOUND, msg);
    }

    // 400 - Binding/validation errors
    @ExceptionHandler(BindException.class)
    public ResponseEntity<String> handleBind(BindException ex) {
        String code = ErrorCode.VALIDATION_FAILED.value(); // e.g., APP-00004
        String fallback = errorMessageProvider.getMessage(code); // "Validation failed."
        String firstErr = ex.getAllErrors().isEmpty()
                ? fallback
                : ex.getAllErrors().get(0).getDefaultMessage();
        String msg = code + ": " + firstErr;
        return text(HttpStatus.BAD_REQUEST, msg);
    }

    // 400 - Malformed JSON / unreadable body
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleNotReadable(HttpMessageNotReadableException ex) {
        String code = ErrorCode.INVALID_FORMAT.value(); // APP-10005
        String msg  = code + ": " + errorMessageProvider.getMessage(code);
        return text(HttpStatus.BAD_REQUEST, msg);
    }

    // 400 - Type mismatch / number format
    @ExceptionHandler({ MethodArgumentTypeMismatchException.class, TypeMismatchException.class, NumberFormatException.class })
    public ResponseEntity<String> handleTypeMismatch(Exception ex) {
        String code = ErrorCode.INVALID_FORMAT.value(); // APP-10005
        String msg  = code + ": " + errorMessageProvider.getMessage(code);
        return text(HttpStatus.BAD_REQUEST, msg);
    }

    // 400 - DB integrity issues (NOT NULL / unique / FK)
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrity(DataIntegrityViolationException ex) {
        // provider already formats as "APP-xxxx: message"
        String msg = errorMessageProvider.getMessageForSqlOrConstraint(ex);
        return text(HttpStatus.BAD_REQUEST, msg);
    }

    // 400 - Hibernate constraint (db-level)
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<String> handleConstraint(ConstraintViolationException ex) {
        String msg = errorMessageProvider.getMessageForSqlOrConstraint(ex);
        return text(HttpStatus.BAD_REQUEST, msg);
    }

    // 4xx/5xx from ResponseStatusException
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<String> handleRse(ResponseStatusException ex) {
        HttpStatus http = HttpStatus.valueOf(ex.getStatusCode().value());
        // map status -> your APP code (extend as needed)
        String code = switch (http) {
            case NOT_FOUND   -> ErrorCode.NOT_FOUND.value();    // APP-00003
            case BAD_REQUEST -> ErrorCode.BAD_REQUEST.value();  // APP-00002
            default          -> ErrorCode.INTERNAL_ERROR.value(); // APP-00001 (fallback)
        };
        // use HTTP-based message or your code message; here: keep http-derived text for generic statuses
        String baseMsg = errorMessageProvider.getMessage(http);
        String msg     = code + ": " + baseMsg;
        return text(http, msg);
    }

    // 404 - No handler (unmapped route)
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<String> handleNoHandler(NoHandlerFoundException ex) {
        String code = ErrorCode.NOT_FOUND.value();
        String msg  = code + ": " + errorMessageProvider.getMessage(HttpStatus.NOT_FOUND);
        return text(HttpStatus.NOT_FOUND, msg);
    }

    // 400 - Runtime fallback (uses provider inference)
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<String> handleRuntime(RuntimeException ex) {
        // Prefer returning BAD_REQUEST with appropriate message rather than falling back to INTERNAL_ERROR text
        String built = errorMessageProvider.getMessage(ex); // might be "APP-00001: ..." if not inferred
        if (built.startsWith(ErrorCode.INTERNAL_ERROR.value())) {
            String code = ErrorCode.BAD_REQUEST.value();
            String msg  = code + ": " + errorMessageProvider.getMessage(code);
            return text(HttpStatus.BAD_REQUEST, msg);
        }
        if (built.startsWith("APP-")) {
            return text(HttpStatus.BAD_REQUEST, built);
        }
        String code = ErrorCode.BAD_REQUEST.value();
        String msg  = code + ": " + errorMessageProvider.getMessage(code);
        return text(HttpStatus.BAD_REQUEST, msg);
    }

    // 500 - Catch-all
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleAny(Exception ex) {
        String code = ErrorCode.INTERNAL_ERROR.value(); // APP-00001
        String msg  = code + ": " + errorMessageProvider.getMessage(code);
        return text(HttpStatus.INTERNAL_SERVER_ERROR, msg);
    }
}
