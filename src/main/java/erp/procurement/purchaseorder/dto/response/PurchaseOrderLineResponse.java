package erp.procurement.purchaseorder.dto.response;

import erp.procurement.purchaseorder.PurchaseOrderLine;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

// 구매 발주 상세의 품목 한 줄
public record PurchaseOrderLineResponse(
        @Schema(description = "라인 번호 (1부터)", example = "1")
        int lineNo,
        @Schema(description = "부품 SKU", example = "OIL-FLT-001")
        String sku,
        @Schema(description = "부품명 (작성 시점 이름)", example = "오일필터")
        String name,
        @Schema(description = "단가 (작성 시점 단가)", example = "12000.00")
        BigDecimal unitPrice,
        @Schema(description = "발주 수량", example = "10")
        int quantity,
        @Schema(description = "입고 수량 (입고 전이면 0)", example = "0")
        int receivedQuantity,
        @Schema(description = "라인 금액 (단가 × 수량)", example = "120000.00")
        BigDecimal lineAmount
) {

    public static PurchaseOrderLineResponse from(PurchaseOrderLine line) {
        return new PurchaseOrderLineResponse(line.getLineNo(), line.getSku(), line.getNameSnapshot(),
                line.getUnitPriceSnapshot(), line.getQuantity(), line.getReceivedQuantity(), line.getLineAmount());
    }
}