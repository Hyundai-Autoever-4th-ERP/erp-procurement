package erp.procurement.purchaseorder;

// 구매 발주 상태
// DRAFT(작성 중) → CONFIRMED(확정, 입고 대기) → RECEIVING(입고 처리 중) → RECEIVED(입고 완료)
// RECEIVING → CONFIRMED (Inventory가 입고를 거절해 재고가 바뀌지 않은 경우)
// DRAFT, CONFIRMED → CANCELLED(취소)
public enum PurchaseOrderStatus {
    DRAFT,
    CONFIRMED,
    RECEIVING,
    RECEIVED,
    CANCELLED
}