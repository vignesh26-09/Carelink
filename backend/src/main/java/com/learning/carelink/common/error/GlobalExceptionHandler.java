package com.learning.carelink.common.error;

import java.net.URI;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ProblemDetail uploadTooLarge() { return error(413,"UPLOAD_TOO_LARGE","The file must be 5 MB or smaller."); }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ProblemDetail responseStatus(org.springframework.web.server.ResponseStatusException ex) {
        var problem=error(ex.getStatusCode().value(),"REQUEST_REJECTED",ex.getReason());
        if(ex instanceof RetryAfterException retry) problem.setProperty("retryAfterSeconds",retry.retryAfterSeconds());
        return problem;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail notFound(ResourceNotFoundException ex) { return error(404,"NOT_FOUND",ex.getMessage()); }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail authentication() { return error(401,"AUTHENTICATION_FAILED","Email or password is incorrect."); }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail forbidden() { return error(403,"ACCESS_DENIED","Your account cannot perform this action."); }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validation(MethodArgumentNotValidException ex) {
        var fields = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldError(e.getField(),e.getDefaultMessage())).toList();
        String message = fields.stream().map(e -> e.field()+": "+e.message()).collect(java.util.stream.Collectors.joining("; "));
        var problem = error(400,"VALIDATION_FAILED",message);
        problem.setProperty("fieldErrors",fields);
        return problem;
    }
    private record FieldError(String field,String message) {}

    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
    public ProblemDetail conflict() { return error(409,"CONFLICT","This record changed or conflicts with existing appointment history."); }

    @ExceptionHandler(AppointmentLimitExceededException.class)
    public ProblemDetail appointmentLimit(AppointmentLimitExceededException ex) { return error(400,"PENDING_LIMIT_REACHED",ex.getMessage()); }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail badRequest(IllegalArgumentException ex) { return error(400,"INVALID_REQUEST",ex.getMessage()); }

    @ExceptionHandler({org.springframework.web.bind.MissingServletRequestParameterException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
        org.springframework.http.converter.HttpMessageNotReadableException.class})
    public ProblemDetail malformedRequest() { return error(400,"INVALID_REQUEST","Check the request fields and try again."); }

    @ExceptionHandler(RuntimeException.class)
    public ProblemDetail unexpected(RuntimeException ex) {
        var problem = error(500,"INTERNAL_ERROR","Something went wrong. Please try again.");
        log.error("Unexpected request failure, traceId={}, exception={}", problem.getProperties().get("traceId"),ex.getClass().getSimpleName());
        return problem;
    }

    private ProblemDetail error(int status,String code,String message) {
        String detail = message == null ? HttpStatus.valueOf(status).getReasonPhrase() : message;
        var problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status),detail);
        problem.setType(URI.create("urn:carelink:problem:"+code.toLowerCase(java.util.Locale.ROOT)));
        problem.setProperty("code",code);
        String trace=org.slf4j.MDC.get("traceId");
        problem.setProperty("traceId",trace==null?UUID.randomUUID().toString():trace);
        // Existing clients read the error property.
        problem.setProperty("error",detail);
        return problem;
    }
}
