package vn.rikkei.cinemabox.common;

/** Tham số không hợp lệ (ngoài phạm vi, giá trị lạ). Chuyển thành 400 BAD_REQUEST. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
