package erp.procurement.purchaseorder;

// 구매 발주 상태
// DRAFT(작성 중) → CONFIRMED(확정, 입고 대기) → RECEIVED(입고 완료)
// DRAFT, CONFIRMED → CANCELLED(취소)
public enum PurchaseOrderStatus {
    DRAFT,
    CONFIRMED,
    RECEIVED,
    CANCELLED
}