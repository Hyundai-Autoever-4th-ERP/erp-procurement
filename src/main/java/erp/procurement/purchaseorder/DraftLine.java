package erp.procurement.purchaseorder;

import java.math.BigDecimal;

// 발주 작성 시 품목 한 줄의 재료 (Item에서 조회한 작성 시점 부품명·단가 + 주문 수량)
public record DraftLine(String sku, String name, BigDecimal unitPrice, int quantity) {
}