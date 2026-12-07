package erp.procurement.purchaseorder;

// 상태별 건수 쿼리의 한 줄 (예: CONFIRMED, 2)
public record PurchaseOrderStatusCount(
        PurchaseOrderStatus status,
        long count
) {
}