package erp.procurement.purchaseorder.dto.response;

import erp.procurement.purchaseorder.PurchaseOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

// 구매 발주 목록의 한 줄 (리포지토리 쿼리가 이 생성자로 바로 만든다)
public record PurchaseOrderSummaryResponse(
        String poNumber,
        String vendorCode,
        String vendorName,
        int lineCount,
        BigDecimal totalAmount,
        PurchaseOrderStatus status,
        LocalDate expectedArrival,
        LocalDateTime receivedAt,
        LocalDateTime cancelledAt,
        String createdBy,
        String createdByName,
        LocalDateTime createdAt
) {
}