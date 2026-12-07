package erp.procurement.purchaseorder.dto.request;

import erp.procurement.purchaseorder.PurchaseOrderStatus;

import java.time.LocalDate;

// 구매 발주 목록 검색 조건 (쿼리 파라미터를 컨트롤러에서 한 덩어리로 묶어 서비스에 넘긴다)
public record PurchaseOrderSearchCondition(
        // 상태 (null이면 전체)
        PurchaseOrderStatus status,
        // 공급사 코드 (null이면 전체)
        String vendorCode,
        // 작성일 기간 (둘 다 있거나 둘 다 없어야 함)
        LocalDate from,
        LocalDate to,
        // true면 지연 건만 (확정 상태 + 도착 예정일 경과)
        boolean delayed,
        // 발주번호·공급사명 검색어
        String keyword
) {
}