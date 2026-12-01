package vn.rikkei.cinemabox.common;

/** Trùng dữ liệu duy nhất. Chuyển thành 409 CONFLICT. */
public class DuplicateException extends RuntimeException {
    public DuplicateException(String message) {
        super(message);
    }
}
