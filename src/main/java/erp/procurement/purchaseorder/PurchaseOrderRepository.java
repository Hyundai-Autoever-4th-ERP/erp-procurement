package erp.procurement.purchaseorder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    // 발주번호로 한 건 조회 (상세·상태 변경에서 사용)
    Optional<PurchaseOrder> findByPoNumber(String poNumber);
}