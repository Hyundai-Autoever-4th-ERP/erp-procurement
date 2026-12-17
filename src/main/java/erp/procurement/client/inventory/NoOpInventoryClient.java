package erp.procurement.client.inventory;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

// 로컬·테스트용 구현: Inventory가 없어도 입고가 동작하도록 호출을 받기만 하고 아무것도 하지 않는다
@Component
@Profile({"local", "test"})
public class NoOpInventoryClient implements InventoryClient {

    @Override
    public void inbound(String referenceNo, String warehouseCode, String performedBy, String performedByName,
                        List<InboundItem> items) {
    }
}