package erp.procurement.purchaseorder.dto.response;

// 구매 발주 KPI 요약 (PO-01 상단 카드 4개, 목록 필터와 상관없는 전체 현황)
public record PurchaseOrderKpiResponse(
        // 전체 발주 (취소 제외)
        long activeTotal,
        // 승인 대기 (작성 중, DRAFT)
        long draft,
        // 도착 예정 (확정, 입고 대기)
        long confirmed,
        // 지연 (확정 + 도착 예정일 지남, 도착 예정에 포함)
        long delayed
) {
}