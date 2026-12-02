package vn.thanhtinh.restaurant.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class ValidationException extends ApiException {
    public ValidationException(String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }

    public ValidationException(String message, Map<String, String> details) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, message, details);
    }
}
