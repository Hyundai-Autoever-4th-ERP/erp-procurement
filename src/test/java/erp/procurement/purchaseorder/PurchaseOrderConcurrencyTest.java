package erp.procurement.purchaseorder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class PurchaseOrderConcurrencyTest {

    static final String PO_NUMBER = "PO-CONC-0001";

    @Autowired
    PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    PurchaseOrderService purchaseOrderService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void insertDraft() {
        jdbcTemplate.update("""
                insert into purchase_orders (po_number, vendor_id, target_warehouse_code, status,
                                             created_by, created_by_name, created_at, total_amount)
                values (?, (select id from vendors where code = 'VD-001'), 'WH-HQ-001', 'DRAFT',
                        'HQ002', '박철수', now(), 0)
                """, PO_NUMBER);
    }

    @AfterEach
    void deleteDraft() {
        jdbcTemplate.update("delete from purchase_orders where po_number = ?", PO_NUMBER);
    }

    @Test
    @DisplayName("확정 중 취소가 먼저 커밋되면 확정은 충돌로 실패하고 취소가 유지된다")
    void confirm_conflictsWithCancel() {
        TransactionTemplate requestA = new TransactionTemplate(transactionManager);
        TransactionTemplate requestB = new TransactionTemplate(transactionManager);
        requestB.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> requestA.executeWithoutResult(status -> {
            PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(PO_NUMBER).orElseThrow();

            requestB.executeWithoutResult(inner ->
                    purchaseOrderService.cancelPurchaseOrder(PO_NUMBER, "공급사 단종", "HQ001"));

            purchaseOrder.confirm("HQ002", LocalDateTime.now());
        })).isInstanceOf(OptimisticLockingFailureException.class);

        String status = jdbcTemplate.queryForObject(
                "select status from purchase_orders where po_number = ?", String.class, PO_NUMBER);
        assertThat(status).isEqualTo("CANCELLED");
    }
}