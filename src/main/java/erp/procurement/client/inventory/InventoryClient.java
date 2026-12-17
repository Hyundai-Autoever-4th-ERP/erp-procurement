package erp.procurement.client.inventory;

import java.util.List;

// Inventory 서비스 재고 반영 (구현을 바꿔도 서비스 코드는 그대로 두기 위한 인터페이스)
public interface InventoryClient {

    // 입고: 창고의 품목별 재고를 늘린다
    // 같은 referenceNo로 다시 요청하면 Inventory가 재고를 바꾸지 않고 성공으로 돌려준다 (재시도해도 안전)
    void inbound(String referenceNo, String warehouseCode, String performedBy, String performedByName,
                 List<InboundItem> items);
}