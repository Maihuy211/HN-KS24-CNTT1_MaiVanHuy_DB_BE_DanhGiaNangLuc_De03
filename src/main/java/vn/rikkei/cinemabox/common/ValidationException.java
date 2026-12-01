package vn.rikkei.cinemabox.common;

import java.util.List;

/** Ném ra khi dữ liệu đầu vào vi phạm quy tắc. GlobalExceptionHandler chuyển thành 400 VALIDATION_FAILED. */
public class ValidationException extends RuntimeException {

    private final List<ApiError.FieldViolation> details;

    public ValidationException(List<ApiError.FieldViolation> details) {
        super("Dữ liệu không hợp lệ");
        this.details = details;
    }

    public List<ApiError.FieldViolation> getDetails() {
        return details;
    }
}
