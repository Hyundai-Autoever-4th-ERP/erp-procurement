package erp.procurement.purchaseorder.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

// 구매 발주 KPI 요약 (PO-01 상단 카드 4개, 목록 필터와 상관없는 전체 현황)
public record PurchaseOrderKpiResponse(
        // 전체 발주 (취소 제외)
        @Schema(description = "전체 발주 (취소 제외)", example = "5")
        long activeTotal,
        // 승인 대기 (작성 중, DRAFT)
        @Schema(description = "승인 대기 (작성 중, DRAFT)", example = "1")
        long draft,
        // 도착 예정 (확정, 입고 대기)
        @Schema(description = "도착 예정 (확정, 입고 대기, CONFIRMED)", example = "2")
        long confirmed,
        // 지연 (확정 + 도착 예정일 지남, 도착 예정에 포함)
        @Schema(description = "지연 (확정이면서 도착 예정일이 오늘 이전, confirmed에 포함)", example = "1")
        long delayed
) {
}