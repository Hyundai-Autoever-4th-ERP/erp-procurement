package erp.procurement.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // 상수 선언: 상수 하나 = 객체 하나 (HTTP 상태 코드 + 에러 메시지)
    // 예) INVALID_REQUEST = 400(BAD_REQUEST) + "요청 값이 올바르지 않습니다."
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    VENDOR_NOT_FOUND(HttpStatus.NOT_FOUND, "공급사를 찾을 수 없습니다.");

    // 필드
    private final HttpStatus status;
    private final String message;

    // 생성자
    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    // getter
    public HttpStatus getStatus() { return status; }
    public String getMessage() { return message; }
}