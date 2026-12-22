package ma.youcode.affiliatlink.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

import tools.jackson.databind.exc.MismatchedInputException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ProblemDetail> handleForbidden(
            ForbiddenOperationException exception,
            HttpServletRequest request) {

        return response(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        logPostbackInputRefusal(request, "validation_error");

        List<FieldViolation> errors =
                ex.getBindingResult().getAllErrors().stream()
                        .map(error -> new FieldViolation(
                                error instanceof FieldError field
                                        ? field.getField()
                                        : "request",
                                error.getDefaultMessage() == null
                                        ? "Invalid value"
                                        : error.getDefaultMessage()))
                        .toList();

        return validation(errors, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintValidation(
            ConstraintViolationException ex,
            HttpServletRequest request) {

        List<FieldViolation> errors =
                ex.getConstraintViolations().stream()
                        .map(error -> {
                            String field = "request";

                            for (var node : error.getPropertyPath()) {
                                if (node.getName() != null) {
                                    field = node.getName();
                                }
                            }

                            return new FieldViolation(
                                    field, error.getMessage());
                        })
                        .toList();

        return validation(errors, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ProblemDetail> handleMethodValidation(
            HandlerMethodValidationException ex,
            HttpServletRequest request) {

        if (ex.isForReturnValue()) {
            return unexpected(ex, request);
        }

        List<FieldViolation> errors =
                ex.getParameterValidationResults().stream()
                        .flatMap(result ->
                                result.getResolvableErrors().stream()
                                        .map(error -> new FieldViolation(
                                                result.getMethodParameter()
                                                        .getParameterName() == null
                                                        ? "request"
                                                        : result.getMethodParameter()
                                                        .getParameterName(),
                                                error.getDefaultMessage() == null
                                                        ? "Invalid value"
                                                        : error.getDefaultMessage())))
                        .toList();

        return validation(errors, request);
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ProblemDetail> handleInvalidRequest(
            InvalidRequestException ex,
            HttpServletRequest request) {

        return validation(
                List.of(new FieldViolation(
                        ex.getField(), ex.getMessage())),
                request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleMalformedJson(
            HttpMessageNotReadableException ex,
            HttpServletRequest request) {

        logPostbackInputRefusal(request, "invalid_json");

        for (Throwable cause = ex;
             cause != null;
             cause = cause.getCause()) {

            if (cause instanceof MismatchedInputException mismatch
                    && !mismatch.getPath().isEmpty()) {

                String field = mismatch.getPath().stream()
                        .map(reference -> reference.getPropertyName())
                        .filter(java.util.Objects::nonNull)
                        .collect(Collectors.joining("."));

                Class<?> type = mismatch.getTargetType();

                String message =
                        type != null && type.isEnum()
                                ? "Allowed values: "
                                + Arrays.toString(type.getEnumConstants())
                                : type == java.time.LocalDate.class
                                ? "Expected a valid date in yyyy-MM-dd format"
                                : type != null
                                && (Number.class.isAssignableFrom(type)
                                || type.isPrimitive())
                                ? "Expected a numeric value"
                                : "Invalid value or structure for this field";

                return validation(
                        List.of(new FieldViolation(
                                field.isEmpty() ? "request" : field,
                                message)),
                        request);
            }
        }

        return response(
                HttpStatus.BAD_REQUEST,
                "INVALID_JSON",
                "A valid JSON body is required. Check field types, "
                        + "date format (yyyy-MM-dd) and enum values.",
                request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {

        Class<?> type = ex.getRequiredType();

        String message =
                type != null && type.isEnum()
                        ? "Allowed values: "
                        + Arrays.toString(type.getEnumConstants())
                        : "Expected "
                        + (type == null
                        ? "a valid value"
                        : type == Long.class
                        || type == Integer.class
                        || type == long.class
                        || type == int.class
                        ? "a whole number"
                        : type.getSimpleName());

        return validation(
                List.of(new FieldViolation(ex.getName(), message)),
                request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ProblemDetail> handleMissingParameter(
            MissingServletRequestParameterException ex,
            HttpServletRequest request) {

        return validation(
                List.of(new FieldViolation(
                        ex.getParameterName(),
                        "This query parameter is required")),
                request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(
            ResourceNotFoundException ex,
            HttpServletRequest request) {

        return response(
                HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND",
                ex.getMessage(),
                request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ProblemDetail> handleBusinessRule(
            BusinessRuleException ex,
            HttpServletRequest request) {

        String code =
                ex instanceof DuplicateEmailException
                        ? "EMAIL_ALREADY_EXISTS"
                        : ex instanceof InvalidStatusTransitionException
                        ? "INVALID_STATUS_TRANSITION"
                        : "BUSINESS_RULE_VIOLATION";

        return response(
                HttpStatus.CONFLICT,
                code,
                ex.getMessage(),
                request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataConflict(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {

        String sqlState = null;
        String constraint = "";

        for (Throwable cause = ex;
             cause != null;
             cause = cause.getCause()) {

            if (cause instanceof SQLException sql) {
                sqlState = sql.getSQLState();
            }

            if (cause instanceof
                    org.hibernate.exception.ConstraintViolationException violation
                    && violation.getConstraintName() != null) {

                constraint = violation.getConstraintName()
                        .toLowerCase(Locale.ROOT);
            }
        }

        if ("23505".equals(sqlState)) {

            if (constraint.contains("email")) {
                return response(
                        HttpStatus.CONFLICT,
                        "EMAIL_ALREADY_EXISTS",
                        "An account already uses this email address",
                        request);
            }

            return response(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_RESOURCE",
                    "This record already exists",
                    request);
        }

        if ("23503".equals(sqlState)) {
            return response(
                    HttpStatus.CONFLICT,
                    "REFERENCE_CONFLICT",
                    "A related record is missing or is still in use. "
                            + "Refresh the data and try again.",
                    request);
        }

        log.warn("A database constraint prevented an operation");

        return response(
                HttpStatus.CONFLICT,
                "DATA_CONFLICT",
                "The operation conflicts with stored data or a business rule. "
                        + "Check the dates, amounts and references.",
                request);
    }

    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            PessimisticLockingFailureException.class
    })
    public ResponseEntity<ProblemDetail> handleConcurrentUpdate(
            RuntimeException ex,
            HttpServletRequest request) {

        return response(
                HttpStatus.CONFLICT,
                "CONCURRENT_UPDATE",
                "Another request modified this resource. "
                        + "Refresh it and try again.",
                request);
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ProblemDetail> handleUnavailableDatabase(
            DataAccessResourceFailureException ex,
            HttpServletRequest request) {

        return response(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_UNAVAILABLE",
                "The database is temporarily unavailable. "
                        + "Please try again later.",
                request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleOtherErrors(
            Exception ex,
            HttpServletRequest request) {

        if (ex instanceof ErrorResponse error
                && !error.getStatusCode().is5xxServerError()) {

            HttpStatus status =
                    HttpStatus.resolve(error.getStatusCode().value());

            if (status != null) {

                String code = switch (status) {
                    case NOT_FOUND -> "RESOURCE_NOT_FOUND";
                    case METHOD_NOT_ALLOWED -> "METHOD_NOT_ALLOWED";
                    case UNSUPPORTED_MEDIA_TYPE -> "UNSUPPORTED_MEDIA_TYPE";
                    case NOT_ACCEPTABLE -> "NOT_ACCEPTABLE";
                    default -> "INVALID_REQUEST";
                };

                String detail = switch (status) {
                    case NOT_FOUND ->
                            "The requested endpoint or resource does not exist";

                    case METHOD_NOT_ALLOWED ->
                            "This HTTP method is not supported for this endpoint. "
                                    + "Check the Allow header.";

                    case UNSUPPORTED_MEDIA_TYPE ->
                            "Unsupported request Content-Type. "
                                    + "JSON endpoints require application/json.";

                    case NOT_ACCEPTABLE ->
                            "The requested response format is not supported. "
                                    + "Use application/json or application/problem+json.";

                    default ->
                            "The request could not be processed. "
                                    + "Check the endpoint, parameters and body.";
                };

                return ResponseEntity.status(status)
                        .headers(error.getHeaders())
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body(problem(status, code, detail, request));
            }
        }

        return unexpected(ex, request);
    }

    private ResponseEntity<ProblemDetail> validation(
            List<FieldViolation> errors,
            HttpServletRequest request) {

        ProblemDetail body = problem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Correct the fields listed in errors and try again.",
                request);

        body.setProperty(
                "errors",
                errors.stream()
                        .distinct()
                        .sorted(
                                Comparator.comparing(FieldViolation::field)
                                        .thenComparing(FieldViolation::message))
                        .toList());

        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    private ResponseEntity<ProblemDetail> unexpected(
            Exception ex,
            HttpServletRequest request) {

        String errorId = UUID.randomUUID().toString();

        log.error(
                "Unexpected failure [{}]: {} at {}",
                errorId,
                ex.getClass().getSimpleName(),
                ex.getStackTrace().length == 0
                        ? "unknown location"
                        : ex.getStackTrace()[0]);

        ProblemDetail body = problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "An unexpected error occurred. Please try again "
                        + "or contact support with the errorId.",
                request);

        body.setProperty("errorId", errorId);

        return ResponseEntity.internalServerError()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    private ResponseEntity<ProblemDetail> response(
            HttpStatus status,
            String code,
            String detail,
            HttpServletRequest request) {

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem(status, code, detail, request));
    }

    private ProblemDetail problem(
            HttpStatus status,
            String code,
            String detail,
            HttpServletRequest request) {

        ProblemDetail body =
                ProblemDetail.forStatusAndDetail(status, detail);

        body.setType(URI.create(
                "urn:affiliatlink:error:"
                        + code.toLowerCase(Locale.ROOT).replace('_', '-')));

        body.setInstance(URI.create(request.getRequestURI()));

        body.setProperty("code", code);

        return body;
    }

    private void logPostbackInputRefusal(
            HttpServletRequest request, String reason) {

        if ("POST".equals(request.getMethod())
                && request.getRequestURI().equals(
                request.getContextPath() + "/api/v1/postbacks")) {

            log.atWarn()
                    .addKeyValue("event", "affiliate.postback")
                    .addKeyValue("result", "refused")
                    .addKeyValue("reason", reason)
                    .log("Postback input rejected");
        }
    }
}