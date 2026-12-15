package ug.go.nira.cancellation.common;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

/** Uniform RFC 7807 problem responses. Internal details are logged, never returned. */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> api(ApiException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        p.setTitle(e.code());
        p.setProperty("code", e.code());
        if (!e.details().isEmpty()) p.setProperty("details", e.details());
        return ResponseEntity.status(e.status()).body(p);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class})
    ResponseEntity<ProblemDetail> validation(Exception e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
        p.setProperty("code", "VALIDATION");
        if (e instanceof MethodArgumentNotValidException m)
            p.setProperty("details", m.getBindingResult().getFieldErrors().stream().map(f -> f.getField() + ": " + f.getDefaultMessage()).toList());
        return ResponseEntity.badRequest().body(p);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrity(DataIntegrityViolationException e) {
        // First line only: the DETAIL line of a PostgreSQL unique violation contains the NIN/AIN value.
        log.warn("Data integrity violation: {}", String.valueOf(e.getMostSpecificCause().getMessage()).lines().findFirst().orElse(""));
        String m = String.valueOf(e.getMostSpecificCause().getMessage());
        String code = m.contains("uq_cs_case_open_id") ? "ALREADY_OPEN" : "CONFLICT";
        String msg = "ALREADY_OPEN".equals(code) ? "An open case already exists for this NIN/AIN" : "The request conflicts with existing data";
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, msg);
        p.setProperty("code", code);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(p);
    }

    @ExceptionHandler({org.springframework.orm.ObjectOptimisticLockingFailureException.class, jakarta.persistence.OptimisticLockException.class})
    ResponseEntity<ProblemDetail> stale(Exception e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The case was changed concurrently; reload and retry");
        p.setProperty("code", "STALE_VERSION");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(p);
    }

    /** Framework errors that already know their status (405, 415, 400 for bad input, 404 for no handler) keep it. */
    @ExceptionHandler(org.springframework.web.ErrorResponseException.class)
    ResponseEntity<ProblemDetail> framework(org.springframework.web.ErrorResponseException e) {
        ProblemDetail p = ProblemDetail.forStatus(e.getStatusCode());
        p.setProperty("code", "REQUEST_REJECTED");
        return ResponseEntity.status(e.getStatusCode()).body(p);
    }

    @ExceptionHandler({org.springframework.web.HttpRequestMethodNotSupportedException.class, org.springframework.web.HttpMediaTypeNotSupportedException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class, org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.servlet.resource.NoResourceFoundException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    ResponseEntity<ProblemDetail> request(Exception e) {
        HttpStatus st = e instanceof org.springframework.web.HttpRequestMethodNotSupportedException ? HttpStatus.METHOD_NOT_ALLOWED
                : e instanceof org.springframework.web.HttpMediaTypeNotSupportedException ? HttpStatus.UNSUPPORTED_MEDIA_TYPE
                : e instanceof org.springframework.web.servlet.resource.NoResourceFoundException ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        ProblemDetail p = ProblemDetail.forStatusAndDetail(st, "The request could not be processed");
        p.setProperty("code", "REQUEST_REJECTED");
        return ResponseEntity.status(st).body(p);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> other(Exception e) {
        log.error("Unhandled error", e);
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
        p.setProperty("code", "INTERNAL");
        return ResponseEntity.internalServerError().body(p);
    }
}
