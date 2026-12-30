package com.empuci.school_mgt_system.common.exception;

import io.jsonwebtoken.JwtException;
import io.sentry.Sentry;
import io.sentry.protocol.SentryId;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.NoResultException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // Bridge for the many existing `throw new RuntimeException("... not found")` calls.
    // Replace them with ResourceNotFoundException / ConflictException over time, then delete these two patterns.
    private static final Pattern LOOKS_LIKE_NOT_FOUND = Pattern.compile("not found|does not exist|missing|not exist", Pattern.CASE_INSENSITIVE);
    private static final Pattern LOOKS_LIKE_CONFLICT = Pattern.compile("already (assigned|exists|active|used|linked)|duplicate", Pattern.CASE_INSENSITIVE);
    private static final String GENERIC_SERVER_MESSAGE =
            "An unexpected error occurred processing your transaction.";

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, Object>> handleBadCredentials(BadCredentialsException ex) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleAuthentication(AuthenticationException ex) {
        return build(HttpStatus.UNAUTHORIZED, "Authentication is required.", null);
    }

    @ExceptionHandler(JwtException.class)
    public ResponseEntity<Map<String, Object>> handleJwt(JwtException ex) {
        return build(HttpStatus.UNAUTHORIZED, "Your session is invalid or has expired.", null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return build(HttpStatus.FORBIDDEN, "You do not have permission to do this.", null);
    }

    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<Map<String, Object>> handleErrorResponse(ErrorResponseException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String detail = ex.getBody() != null ? ex.getBody().getDetail() : null;
        return build(status, safeDetail(status, detail), null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, "That HTTP method is not supported for this address.", null);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<Map<String, Object>> handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException ex) {
        return build(HttpStatus.NOT_ACCEPTABLE, "The requested response format is not supported.", null);
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoHandler(NoHandlerFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "That address does not exist.", null);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, Object>> handleMissingHeader(MissingRequestHeaderException ex) {
        return build(HttpStatus.BAD_REQUEST, "The required header '" + ex.getHeaderName() + "' is missing.", null);
    }

    @ExceptionHandler(ServletRequestBindingException.class)
    public ResponseEntity<Map<String, Object>> handleRequestBinding(ServletRequestBindingException ex) {
        return build(HttpStatus.BAD_REQUEST, "The request is missing something or is not in the right format.", null);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Map<String, Object>> handleMultipart(MultipartException ex) {
        return build(HttpStatus.BAD_REQUEST, "The multipart request could not be processed.", null);
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<Map<String, Object>> handleLockingFailure(Exception ex) {
        return build(HttpStatus.CONFLICT, "The data changed while you were working on it. Refresh and try again.", null);
    }

    @ExceptionHandler(AsyncRequestTimeoutException.class)
    public ResponseEntity<Map<String, Object>> handleAsyncTimeout(AsyncRequestTimeoutException ex) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "The request timed out while processing. Try again.", null);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return build(status, safeDetail(status, ex.getReason()), null);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler({EntityNotFoundException.class, NoResultException.class})
    public ResponseEntity<Map<String, Object>> handleEntityNotFound(RuntimeException ex) {
        return build(HttpStatus.NOT_FOUND, "That record does not exist.", null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResource(NoResourceFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "That address does not exist.", null);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(ConflictException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    @ExceptionHandler(PlanLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handlePlanLimit(PlanLimitExceededException ex) {
        return buildWithCode(HttpStatus.CONFLICT, ex.getMessage(), null, ex.code(), ex.resourceCode());
    }

    @ExceptionHandler(FeatureNotEntitledException.class)
    public ResponseEntity<Map<String, Object>> handleFeatureNotEntitled(FeatureNotEntitledException ex) {
        return buildWithCode(HttpStatus.FORBIDDEN, ex.getMessage(), null, ex.code(), ex.resourceCode());
    }

    @ExceptionHandler(SubscriptionInactiveException.class)
    public ResponseEntity<Map<String, Object>> handleSubscriptionInactive(SubscriptionInactiveException ex) {
        return buildWithCode(HttpStatus.FORBIDDEN, ex.getMessage(), null, ex.code(), null);
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    public ResponseEntity<Map<String, Object>> handleEmailNotVerified(EmailNotVerifiedException ex) {
        return buildWithCode(HttpStatus.FORBIDDEN, ex.getMessage(), null, ex.code(), null);
    }

    @ExceptionHandler(ReportCardFeeRestrictedException.class)
    public ResponseEntity<Map<String, Object>> handleReportCardFeeRestricted(ReportCardFeeRestrictedException ex) {
        ResponseEntity<Map<String, Object>> response =
                buildWithCode(HttpStatus.FORBIDDEN, ex.getMessage(), null, "REPORT_CARD_FEE_RESTRICTED", null);
        Map<String, Object> body = new LinkedHashMap<>(response.getBody());
        StudentFeeClearanceResponse decision = ex.getDecision();
        if (decision != null) {
            body.put("accessDecision", decision);
        }
        return new ResponseEntity<>(body, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException.class)
    public ResponseEntity<Map<String, Object>> handleScheduleValidation(
            com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException ex) {
        ResponseEntity<Map<String, Object>> response =
                build(HttpStatus.BAD_REQUEST, ex.getMessage(), ex.getFieldErrors());
        Map<String, Object> body = new LinkedHashMap<>(response.getBody());
        body.put("issues", ex.getIssues());
        return new ResponseEntity<>(body, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, "This conflicts with existing data. Refresh and try again.", null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationFailures(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String name = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
            fields.putIfAbsent(name, error.getDefaultMessage());
        });
        return build(HttpStatus.BAD_REQUEST, String.join(" ", fields.values()), fields);
    }

    /** Dynamic custom-field / form payload did not match the school's form definition. */
    @ExceptionHandler(CustomFieldValidationException.class)
    public ResponseEntity<Map<String, Object>> handleCustomFieldValidation(CustomFieldValidationException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.summary(), ex.getErrors());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex) {
        return build(HttpStatus.BAD_REQUEST, "Some of the information is not valid.", null);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<Map<String, Object>> handleBindException(BindException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String name = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
            fields.putIfAbsent(name, error.getDefaultMessage());
        });
        return build(HttpStatus.BAD_REQUEST, String.join(" ", fields.values()), fields);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, Object>> handleHandlerMethodValidation(HandlerMethodValidationException ex) {
        return build(HttpStatus.BAD_REQUEST, "Some of the information is not valid.", null);
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Map<String, Object>> handleMalformedRequest(Exception ex) {
        return build(HttpStatus.BAD_REQUEST, "The request is missing something or is not in the right format.", null);
    }
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
        return build(HttpStatus.CONTENT_TOO_LARGE, "That file is too large.", null);
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleBusinessRuleViolations(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleStateRuleViolations(IllegalStateException ex) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage(), null);
    }
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException ex) {
        String text = ex.getMessage() == null ? "" : ex.getMessage();
        if (LOOKS_LIKE_CONFLICT.matcher(text).find()) {
            return build(HttpStatus.CONFLICT, text, null);
        }
        if (LOOKS_LIKE_NOT_FOUND.matcher(text).find()) {
            return build(HttpStatus.NOT_FOUND, text, null);
        }
        return handleCatchAllFallback(ex);
    }
    @ExceptionHandler(RecaptchaVerificationException.class)
    public ResponseEntity<Map<String, Object>> handleRecaptcha(RecaptchaVerificationException ex) {
        String message = ex.getMessage() != null ? ex.getMessage() : "The reCAPTCHA check did not pass.";
        return build(HttpStatus.BAD_REQUEST, message, null);
    }
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex) {
        return build(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "The request Content-Type is not supported.",
                null
        );
    }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleCatchAllFallback(Exception ex) {
        log.error("Unhandled request failure", ex);
        try {
            SentryId sentryId = Sentry.captureException(ex);
            if (sentryId != null && !sentryId.equals(SentryId.EMPTY_ID)) {
                log.info("Sentry: captured unhandled exception, eventId={}", sentryId);
            } else {
                log.info("Sentry: captureException invoked (eventId empty/not sent or Sentry disabled)");
            }
        } catch (Throwable t) {
            log.warn("Sentry: capture failed", t);
        }
        return build(HttpStatus.INTERNAL_SERVER_ERROR, GENERIC_SERVER_MESSAGE, null);
    }

    private String safeDetail(HttpStatus status, String detail) {
        if (status.is5xxServerError()) {
            return GENERIC_SERVER_MESSAGE;
        }
        return detail != null ? detail : status.getReasonPhrase();
    }

    /** Adds stable machine-readable codes for plan entitlement failures. */
    private ResponseEntity<Map<String, Object>> buildWithCode(
            HttpStatus status, String message, Map<String, String> fieldErrors,
            String code, String resourceCode) {
        ResponseEntity<Map<String, Object>> response = build(status, message, fieldErrors);
        Map<String, Object> body = new LinkedHashMap<>(response.getBody());
        if (code != null && !code.isBlank()) {
            body.put("code", code);
        }
        if (resourceCode != null && !resourceCode.isBlank()) {
            body.put("resource", resourceCode);
        }
        return new ResponseEntity<>(body, status);
    }

    /** Same shape as before (timestamp, status, error, message), plus an optional "errors" map of field to message. */
    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String message, Map<String, String> fieldErrors) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.is5xxServerError() ? "RequestFailed" : status.getReasonPhrase());
        body.put("message", message);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            body.put("errors", fieldErrors);
        }
        return new ResponseEntity<>(body, status);
    }
}