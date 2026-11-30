package erp.procurement.common.error;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

// 모든 컨트롤러에 공통으로 적용되는 예외 처리기
@RestControllerAdvice
public class GlobalExceptionHandler {

    // BusinessException이 오면 이 메서드가 처리한다
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {

        // 예외에 실려온 ErrorCode 꺼내기
        ErrorCode errorCode = e.getErrorCode();

        // HTTP 상태 + (헤더는 Jackson 컨버터가 (궁금하면 더 찾아보기)) + 본문(에러 코드 + 메시지)를 건네줌
        return ResponseEntity.status(errorCode.getStatus())
                .body(ErrorResponse.of(errorCode));
    }

    // ?active=abc 처럼 파라미터를 지정한 타입(Boolean)으로 변환할 수 없을 때 → 400
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest()
                .body(ErrorResponse.of(ErrorCode.INVALID_REQUEST));
    }
}