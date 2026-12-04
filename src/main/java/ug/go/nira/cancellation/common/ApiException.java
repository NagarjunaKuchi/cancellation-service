package ug.go.nira.cancellation.common;

import java.util.List;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final List<String> details;

    public ApiException(HttpStatus status, String code, String message, List<String> details) {
        super(message);
        this.status = status; this.code = code; this.details = details == null ? List.of() : details;
    }
    public ApiException(HttpStatus status, String code, String message) { this(status, code, message, null); }

    public static ApiException notFound(String what) { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " not found"); }
    public static ApiException forbidden(String msg) { return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", msg); }
    public static ApiException conflict(String code, String msg) { return new ApiException(HttpStatus.CONFLICT, code, msg); }
    public static ApiException invalid(String code, String msg, List<String> details) { return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, msg, details); }
    public static ApiException invalid(String code, String msg) { return invalid(code, msg, null); }

    public HttpStatus status() { return status; }
    public String code() { return code; }
    public List<String> details() { return details; }
}
