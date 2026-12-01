package vn.rikkei.cinemabox.common;

/** Ném ra khi dữ liệu xung đột với bản ghi đã có (vd email trùng). GlobalExceptionHandler chuyển thành 409 CONFLICT. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
