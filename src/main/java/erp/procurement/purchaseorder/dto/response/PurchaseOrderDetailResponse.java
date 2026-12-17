package erp.procurement.purchaseorder.dto.response;

import erp.procurement.purchaseorder.PurchaseOrder;
import erp.procurement.purchaseorder.PurchaseOrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// 구매 발주 상세 (헤더 + 품목 목록). 작성 API의 응답으로도 쓴다
public record PurchaseOrderDetailResponse(
        @Schema(description = "발주번호", example = "PO-2026-0003")
        String poNumber,
        @Schema(description = "공급사 코드", example = "VD-002")
        String vendorCode,
        @Schema(description = "공급사명", example = "만도오토")
        String vendorName,
        @Schema(description = "입고될 본사 창고 코드", example = "WH-HQ-001")
        String targetWarehouseCode,
        @Schema(description = "상태 (DRAFT: 작성 중, CONFIRMED: 확정·입고 대기, RECEIVED: 입고 완료, CANCELLED: 취소)", example = "CONFIRMED")
        PurchaseOrderStatus status,
        @Schema(description = "도착 예정일", example = "2026-11-30")
        LocalDate expectedArrival,
        @Schema(description = "총액 (품목별 단가 × 수량의 합, 부가세 별도)", example = "5070000.00")
        BigDecimal totalAmount,
        @Schema(description = "비고", example = "긴급 보충", nullable = true)
        String note,
        @Schema(description = "작성자 사번", example = "HQ002")
        String createdBy,
        @Schema(description = "작성자 이름 (작성 시점 이름)", example = "박철수")
        String createdByName,
        @Schema(description = "작성 시각", example = "2026-11-19T09:30:00")
        LocalDateTime createdAt,
        @Schema(description = "확정자 사번 (확정 전이면 null)", example = "HQ001", nullable = true)
        String confirmedBy,
        @Schema(description = "확정자 이름 (확정 시점 이름, 확정 전이면 null)", example = "김영희", nullable = true)
        String confirmedByName,
        @Schema(description = "확정 시각 (확정 전이면 null)", example = "2026-11-19T14:00:00", nullable = true)
        LocalDateTime confirmedAt,
        @Schema(description = "입고 처리자 사번 (입고 전이면 null)", example = "HQ002", nullable = true)
        String receivedBy,
        @Schema(description = "입고 처리자 이름 (입고 시점 이름, 입고 전이면 null)", example = "박철수", nullable = true)
        String receivedByName,
        @Schema(description = "입고 시각 (입고 전이면 null)", example = "2026-11-30T11:00:00", nullable = true)
        LocalDateTime receivedAt,
        @Schema(description = "취소 시각 (취소되지 않았으면 null)", example = "2026-11-24T16:00:00", nullable = true)
        LocalDateTime cancelledAt,
        @Schema(description = "취소자 사번 (취소되지 않았으면 null)", example = "HQ001", nullable = true)
        String cancelledBy,
        @Schema(description = "취소자 이름 (취소 시점 이름, 취소되지 않았으면 null)", example = "김영희", nullable = true)
        String cancelledByName,
        @Schema(description = "취소 사유 (취소되지 않았으면 null)", example = "공급사 단종으로 발주 취소", nullable = true)
        String cancelReason,
        @Schema(description = "발주 버전 (수정·확정·취소할 때 그대로 보내고, 성공하면 응답의 새 버전으로 바꾼다)", example = "0")
        Long version,
        @Schema(description = "품목 목록 (라인 번호 순)")
        List<PurchaseOrderLineResponse> lines
) {

        public static PurchaseOrderDetailResponse from(PurchaseOrder purchaseOrder) {
                // 입고를 시작했지만 재고 반영 전(RECEIVING)이면 입고 처리자를 보여 주지 않는다
                boolean received = purchaseOrder.getStatus() == PurchaseOrderStatus.RECEIVED;
                return new PurchaseOrderDetailResponse(
                        purchaseOrder.getPoNumber(),
                        purchaseOrder.getVendor().getCode(),
                        purchaseOrder.getVendor().getName(),
                        purchaseOrder.getTargetWarehouseCode(),
                        purchaseOrder.getStatus(),
                        purchaseOrder.getExpectedArrival(),
                        purchaseOrder.getTotalAmount(),
                        purchaseOrder.getNote(),
                        purchaseOrder.getCreatedBy(),
                        purchaseOrder.getCreatedByName(),
                        purchaseOrder.getCreatedAt(),
                        purchaseOrder.getConfirmedBy(),
                        purchaseOrder.getConfirmedByName(),
                        purchaseOrder.getConfirmedAt(),
                        received ? purchaseOrder.getReceivedBy() : null,
                        received ? purchaseOrder.getReceivedByName() : null,
                        purchaseOrder.getReceivedAt(),
                        purchaseOrder.getCancelledAt(),
                        purchaseOrder.getCancelledBy(),
                        purchaseOrder.getCancelledByName(),
                        purchaseOrder.getCancelReason(),
                        purchaseOrder.getVersion(),
                        purchaseOrder.getLines().stream().map(PurchaseOrderLineResponse::from).toList());
        }
}