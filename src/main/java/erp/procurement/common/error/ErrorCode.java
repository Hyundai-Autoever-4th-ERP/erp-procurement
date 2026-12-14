package erp.procurement.common.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// 생성자
@RequiredArgsConstructor
@Getter
public enum ErrorCode {

    // 상수 선언: 상수 하나 = 객체 하나 (HTTP 상태 코드 + 에러 메시지)
    // 예) INVALID_REQUEST = 400(BAD_REQUEST) + "요청 값이 올바르지 않습니다."

    // 공통
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 경로를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식입니다. Content-Type을 application/json으로 보내 주세요."),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "다른 사용자가 먼저 수정했습니다. 새로고침 후 다시 시도해 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),

    // 인증·인가
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

    // 공급사
    VENDOR_NOT_FOUND(HttpStatus.NOT_FOUND, "공급사를 찾을 수 없습니다."),
    VENDOR_CODE_DUPLICATED(HttpStatus.CONFLICT, "이미 사용 중인 공급사 코드입니다."),
    VENDOR_INACTIVE(HttpStatus.CONFLICT, "거래가 중단된 공급사입니다."),

    // 부품
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "부품을 찾을 수 없습니다."),
    ITEM_INACTIVE(HttpStatus.CONFLICT, "거래가 중단된 부품입니다."),
    ITEM_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "부품 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요."),

    // 재고 (Inventory)
    INVENTORY_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "재고 반영 결과를 확인하지 못했습니다. 잠시 후 다시 입고해 주세요."),
    INVALID_RECEIVING_WAREHOUSE(HttpStatus.CONFLICT, "입고 창고가 사용 중인 본사 창고가 아니어서 입고할 수 없습니다."),

    // 구매 발주
    PURCHASE_ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "구매 발주를 찾을 수 없습니다."),
    PURCHASE_ORDER_NUMBER_CONFLICT(HttpStatus.CONFLICT, "다른 발주와 발주번호가 겹쳤습니다. 다시 시도해 주세요."),
    PURCHASE_ORDER_INVALID_STATUS(HttpStatus.CONFLICT, "현재 발주 상태에서는 할 수 없는 작업입니다."),
    PURCHASE_ORDER_RECEIVING(HttpStatus.CONFLICT, "입고 처리 중인 발주는 취소할 수 없습니다. 입고를 다시 진행해 주세요.");

    // 필드
    private final HttpStatus status;
    private final String message;
}