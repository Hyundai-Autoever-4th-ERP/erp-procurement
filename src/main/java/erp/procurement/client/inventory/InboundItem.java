package erp.procurement.client.inventory;

// Inventory 입고 요청의 품목 한 줄 (부품 코드, 늘릴 수량)
public record InboundItem(String sku, int quantity) {
}