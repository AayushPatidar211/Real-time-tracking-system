package com.transport.exception;

import com.transport.dto.response.ErrorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ErrorResponse.builder()
                .success(false)
                .message(ex.getMessage())
                .code(ex.getCode())
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        String firstMsg = fieldErrors.values().stream().findFirst().orElse("Validation failed");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ErrorResponse.builder()
                .success(false)
                .message(firstMsg)
                .code("VALIDATION_ERROR")
                .timestamp(Instant.now())
                .fieldErrors(fieldErrors)
                .build());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex) {
        String msg = ex.getMostSpecificCause().getMessage();
        String userMessage = "Operation conflicts with existing data";
        String code = "DATA_CONFLICT";
        if (msg != null) {
            if (msg.contains("uq_active_trip_driver")) {
                userMessage = "You already have an active trip. Stop or interrupt it before starting a new trip.";
                code = "ACTIVE_TRIP_DRIVER_EXISTS";
            } else if (msg.contains("uq_active_trip_bus")) {
                userMessage = "This bus is already assigned to an active trip.";
                code = "ACTIVE_TRIP_BUS_EXISTS";
            } else if (msg.contains("uq_buses_registration_number")) {
                userMessage = "A bus with this registration number is already registered.";
                code = "DUPLICATE_BUS_REGISTRATION";
            } else if (msg.contains("uq_users_mobile_role")) {
                userMessage = "An account with this mobile number and role already exists.";
                code = "DUPLICATE_ACCOUNT";
            } else if (msg.contains("uq_users_google_sub_role")) {
                userMessage = "A Google account is already linked to this role.";
                code = "DUPLICATE_GOOGLE_ACCOUNT";
            } else if (msg.contains("uq_users_email_role")) {
                userMessage = "An account with this email address and role already exists.";
                code = "DUPLICATE_EMAIL_ACCOUNT";
            } else if (msg.contains("uq_active_passenger_tracking")) {
                userMessage = "You are already actively tracking this trip.";
                code = "ACTIVE_TRACKING_EXISTS";
            }
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse.builder()
                .success(false)
                .message(userMessage)
                .code(code)
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ErrorResponse.builder()
                .success(false)
                .message("You do not have permission to perform this action")
                .code("FORBIDDEN")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ErrorResponse.builder()
                .success(false)
                .message("Authentication required or invalid credentials")
                .code("UNAUTHORIZED")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class, IllegalArgumentException.class})
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ErrorResponse.builder()
                .success(false)
                .message(ex.getMessage() != null ? ex.getMessage() : "Malformed request")
                .code("BAD_REQUEST")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ErrorResponse.builder()
                .success(false)
                .message("An unexpected server error occurred. Please try again.")
                .code("INTERNAL_ERROR")
                .timestamp(Instant.now())
                .build());
    }
}
