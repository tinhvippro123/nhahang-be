package vn.thanhtinh.restaurant.exception;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(
        int status,
        String message,
        Map<String, String> details,
        String traceId,
        Instant timestamp
) {
    public static ErrorResponse of(int status, String message, Map<String, String> details, String traceId) {
        return new ErrorResponse(status, message, details, traceId, Instant.now());
    }
}
