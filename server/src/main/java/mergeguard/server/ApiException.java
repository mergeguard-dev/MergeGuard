package mergeguard.server;

import java.util.List;

import org.springframework.http.HttpStatus;

/** API 오류 응답 {error, message, details}. 코드 목록은 API.md. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final List<String> details;

    public ApiException(HttpStatus status, String code, String message, List<String> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = List.copyOf(details);
    }

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of());
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<String> details() {
        return details;
    }

    static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    static ApiException runNotFound(String runId) {
        return new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND", "실행 기록 없음: " + runId);
    }
}
