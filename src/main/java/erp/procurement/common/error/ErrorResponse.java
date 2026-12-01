package erp.procurement.common.error;

// 사용자에게 보낼 에러 응답의 모양
// 이 객체가 이런 JSON으로 바뀜 -> {"code": "VENDOR_NOT_FOUND", "message": "공급사를 찾을 수 없습니다."}
public record ErrorResponse(String code, String message) {

    public static ErrorResponse of(ErrorCode errorCode) {
        return new ErrorResponse(errorCode.name(), errorCode.getMessage());
    }
}