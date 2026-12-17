package erp.procurement.purchaseorder;

import erp.procurement.client.inventory.InventoryClient;
import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderLineRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderUpdateRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class PurchaseOrderConcurrencyTest {

    static final String VENDOR_CODE = "VD-990";
    static final String PO_NUMBER = "PO-CONC-0001";

    @Autowired
    PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    PurchaseOrderService purchaseOrderService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    InventoryClient inventoryClient;

    @BeforeEach
    void insertDraft() {
        jdbcTemplate.update("insert into vendors (code, name, active) values (?, ?, true)",
                VENDOR_CODE, "동시성테스트공급사");
        jdbcTemplate.update("""
                insert into purchase_orders (po_number, vendor_id, target_warehouse_code, status,
                                             created_by, created_by_name, created_at, total_amount)
                values (?, (select id from vendors where code = ?), 'WH-HQ-001', 'DRAFT',
                        'HQ002', '박철수', now(), 0)
                """, PO_NUMBER, VENDOR_CODE);
    }

    @AfterEach
    void deleteDraft() {
        jdbcTemplate.update("""
                delete from purchase_order_lines
                where purchase_order_id = (select id from purchase_orders where po_number = ?)
                """, PO_NUMBER);
        jdbcTemplate.update("update purchase_orders set total_amount = 2000 where po_number = ?", PO_NUMBER);
        jdbcTemplate.update("delete from purchase_orders where po_number = ?", PO_NUMBER);
        jdbcTemplate.update("delete from vendors where code = ?", VENDOR_CODE);
    }

    @Test
    @DisplayName("잠금 없이 읽은 뒤 다른 요청이 먼저 취소를 커밋하면, 확정은 커밋할 때 @Version 검사로 실패하고 취소가 유지된다")
    void confirm_conflictsWithCancel() {
        TransactionTemplate requestA = new TransactionTemplate(transactionManager);
        TransactionTemplate requestB = new TransactionTemplate(transactionManager);
        requestB.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> requestA.executeWithoutResult(status -> {
            PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(PO_NUMBER).orElseThrow();

            requestB.executeWithoutResult(inner ->
                    purchaseOrderService.cancelPurchaseOrder(PO_NUMBER, 0L, "HQ001", "김영희", "공급사 단종"));

            purchaseOrder.confirm("HQ002", "박철수", LocalDateTime.now());
        })).isInstanceOf(OptimisticLockingFailureException.class);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "select status, confirmed_by, cancelled_by, cancel_reason from purchase_orders where po_number = ?",
                PO_NUMBER);
        assertThat(row)
                .containsEntry("status", "CANCELLED")
                .containsEntry("confirmed_by", null)
                .containsEntry("cancelled_by", "HQ001")
                .containsEntry("cancel_reason", "공급사 단종");
    }

    @Test
    @DisplayName("같은 버전으로 품목 수정과 확정이 동시에 들어오면 하나만 성공하고, 품목만 바꾼 수정도 확정과 충돌한다")
    void reviseAndConfirm_sameVersion() throws Exception {
        jdbcTemplate.update("""
                insert into purchase_order_lines (purchase_order_id, line_no, sku, name_snapshot,
                                                  unit_price_snapshot, quantity)
                values ((select id from purchase_orders where po_number = ?), 1, 'OIL-FLT-001', '오일필터', 1000, 2)
                """, PO_NUMBER);
        jdbcTemplate.update("update purchase_orders set total_amount = 2000 where po_number = ?", PO_NUMBER);
        PurchaseOrderUpdateRequest revise = new PurchaseOrderUpdateRequest(
                0L, null, null, null, List.of(new PurchaseOrderLineRequest("AIR-FLT-002", 1)));

        List<Throwable> failures = runTogether(
                () -> purchaseOrderService.updatePurchaseOrder(PO_NUMBER, revise),
                () -> purchaseOrderService.confirmPurchaseOrder(PO_NUMBER, 0L, "HQ001", "김영희"));

        assertThat(failures).singleElement()
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONCURRENT_MODIFICATION);
        Map<String, Object> row = jdbcTemplate.queryForMap("""
                select po.status, l.sku
                from purchase_orders po join purchase_order_lines l on l.purchase_order_id = po.id
                where po.po_number = ?
                """, PO_NUMBER);
        assertThat(row).satisfiesAnyOf(
                saved -> assertThat(saved).containsEntry("status", "CONFIRMED").containsEntry("sku", "OIL-FLT-001"),
                saved -> assertThat(saved).containsEntry("status", "DRAFT").containsEntry("sku", "AIR-FLT-002"));
    }

    @Test
    @DisplayName("같은 버전으로 입고가 동시에 두 번 들어오면 하나만 성공하고 Inventory는 한 번만 호출된다")
    void receive_twiceAtOnce() throws Exception {
        jdbcTemplate.update("update purchase_orders set status = 'CONFIRMED', confirmed_by = 'HQ001', confirmed_at = now() where po_number = ?",
                PO_NUMBER);

        List<Throwable> failures = runTogether(
                () -> purchaseOrderService.receivePurchaseOrder(PO_NUMBER, 0L, "HQ002", "박철수"),
                () -> purchaseOrderService.receivePurchaseOrder(PO_NUMBER, 0L, "HQ003", "최민수"));

        assertThat(failures).hasSize(1);
        assertThat(failures.getFirst())
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONCURRENT_MODIFICATION);
        verify(inventoryClient, times(1)).inbound(anyString(), anyString(), anyString(), anyString(), anyList());
        assertThat(jdbcTemplate.queryForObject("select status from purchase_orders where po_number = ?", String.class, PO_NUMBER))
                .isEqualTo("RECEIVED");
    }

    private List<Throwable> runTogether(Callable<?>... requests) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(requests.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (Callable<?> request : requests) {
                results.add(executor.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();

            List<Throwable> failures = new ArrayList<>();
            for (Future<?> result : results) {
                try {
                    result.get(10, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }
}