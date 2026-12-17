package erp.procurement.purchaseorder;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.vendor.Vendor;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseOrderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);
    private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 5, 14, 30);

    private final Vendor vendor = Vendor.create("VD-001", "모비스코리아", null, null, null);

    @Test
    @DisplayName("작성한 발주는 DRAFT 상태이고 작성 정보를 가진다")
    void draft_startsAsDraft() {
        PurchaseOrder purchaseOrder = draft(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10)));

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
        assertThat(purchaseOrder.getPoNumber()).isEqualTo("PO-2026-0007");
        assertThat(purchaseOrder.getVendor()).isEqualTo(vendor);
        assertThat(purchaseOrder.getTargetWarehouseCode()).isEqualTo("WH-HQ-001");
        assertThat(purchaseOrder.getExpectedArrival()).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(purchaseOrder.getCreatedBy()).isEqualTo("HQ002");
        assertThat(purchaseOrder.getCreatedByName()).isEqualTo("박철수");
        assertThat(purchaseOrder.getCreatedAt()).isEqualTo(NOW);
        assertThat(purchaseOrder.getConfirmedAt()).isNull();
        assertThat(purchaseOrder.getReceivedAt()).isNull();
        assertThat(purchaseOrder.getCancelledAt()).isNull();
    }

    @Test
    @DisplayName("품목은 적은 순서대로 라인 번호 1부터 받고 입고 수량은 0이다")
    void draft_assignsLineNumbers() {
        PurchaseOrder purchaseOrder = draft(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10),
                new DraftLine("OF-002", "오일 필터", new BigDecimal("8500"), 3),
                new DraftLine("SP-003", "점화 플러그", new BigDecimal("12000"), 4)));

        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getLineNo, PurchaseOrderLine::getSku, PurchaseOrderLine::getReceivedQuantity)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "BP-001", 0),
                        org.assertj.core.groups.Tuple.tuple(2, "OF-002", 0),
                        org.assertj.core.groups.Tuple.tuple(3, "SP-003", 0));
        assertThat(purchaseOrder.getLines()).allSatisfy(line ->
                assertThat(line.getPurchaseOrder()).isSameAs(purchaseOrder));
    }

    @Test
    @DisplayName("작성 시점 부품명·단가를 저장하고 총액은 단가 × 수량의 합이다")
    void draft_keepsSnapshotAndCalculatesTotal() {
        PurchaseOrder purchaseOrder = draft(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10),
                new DraftLine("OF-002", "오일 필터", new BigDecimal("8500.50"), 3)));

        PurchaseOrderLine first = purchaseOrder.getLines().get(0);
        assertThat(first.getNameSnapshot()).isEqualTo("브레이크 패드");
        assertThat(first.getUnitPriceSnapshot()).isEqualByComparingTo("32000");
        assertThat(first.getQuantity()).isEqualTo(10);
        assertThat(first.getLineAmount()).isEqualByComparingTo("320000");
        assertThat(purchaseOrder.getLines().get(1).getLineAmount()).isEqualByComparingTo("25501.50");
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo("345501.50");
    }

    @Test
    @DisplayName("품목 목록은 밖에서 바꿀 수 없다")
    void draft_linesAreReadOnly() {
        PurchaseOrder purchaseOrder = draft(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10)));

        assertThatThrownBy(() -> purchaseOrder.getLines().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("품목이 없으면 INVALID_REQUEST")
    void draft_noLines() {
        assertInvalid(List.of());
    }

    @Test
    @DisplayName("같은 SKU가 두 줄이면 INVALID_REQUEST")
    void draft_duplicateSku() {
        assertInvalid(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10),
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 5)));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @DisplayName("수량이 1보다 작으면 INVALID_REQUEST")
    void draft_invalidQuantity(int quantity) {
        assertInvalid(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), quantity)));
    }

    @Test
    @DisplayName("단가가 음수면 INVALID_REQUEST")
    void draft_negativePrice() {
        assertInvalid(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("-1"), 10)));
    }

    @Test
    @DisplayName("DRAFT 발주를 확정하면 CONFIRMED가 되고 확정자와 확정 시각을 기록한다")
    void confirm_draft() {
        PurchaseOrder purchaseOrder = draftOrder();

        purchaseOrder.confirm("HQ001", "김영희", LATER);

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
        assertThat(purchaseOrder.getConfirmedBy()).isEqualTo("HQ001");
        assertThat(purchaseOrder.getConfirmedByName()).isEqualTo("김영희");
        assertThat(purchaseOrder.getConfirmedAt()).isEqualTo(LATER);
    }

    @Test
    @DisplayName("이미 확정된 발주를 다시 확정하면 PURCHASE_ORDER_INVALID_STATUS")
    void confirm_alreadyConfirmed() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ001", "김영희", NOW);

        assertError(() -> purchaseOrder.confirm("HQ001", "김영희", LATER), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getConfirmedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("취소된 발주를 확정하면 PURCHASE_ORDER_INVALID_STATUS")
    void confirm_cancelled() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.cancel("HQ001", "김영희", NOW, "공급사 단종");

        assertError(() -> purchaseOrder.confirm("HQ001", "김영희", LATER), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("거래 중단된 공급사의 발주를 확정하면 VENDOR_INACTIVE이고 DRAFT로 남는다")
    void confirm_inactiveVendor() {
        PurchaseOrder purchaseOrder = draftOrder();
        vendor.deactivate();

        assertError(() -> purchaseOrder.confirm("HQ001", "김영희", LATER), ErrorCode.VENDOR_INACTIVE);
        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
        assertThat(purchaseOrder.getConfirmedBy()).isNull();
        assertThat(purchaseOrder.getConfirmedByName()).isNull();
    }

    @Test
    @DisplayName("확정된 발주로 입고를 시작하면 입고 처리 중(RECEIVING)이 되고 처음 누른 사람을 입고 처리자로 남기며 입고 시각·수량은 아직 비어 있다")
    void startReceiving_confirmed() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ001", "김영희", NOW);

        purchaseOrder.startReceiving("HQ002", "박철수");

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVING);
        assertThat(purchaseOrder.getReceivedBy()).isEqualTo("HQ002");
        assertThat(purchaseOrder.getReceivedByName()).isEqualTo("박철수");
        assertThat(purchaseOrder.getReceivedAt()).isNull();
        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getReceivedQuantity)
                .containsExactly(0);
    }

    @Test
    @DisplayName("입고 처리 중인 발주로 다른 직원이 다시 입고를 시작하면 입고 처리 중 그대로이고 처음 입고 처리자가 남는다")
    void startReceiving_receiving() {
        PurchaseOrder purchaseOrder = receivingOrder();

        purchaseOrder.startReceiving("HQ003", "최민수");

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVING);
        assertThat(purchaseOrder.getReceivedBy()).isEqualTo("HQ002");
        assertThat(purchaseOrder.getReceivedByName()).isEqualTo("박철수");
    }

    @Test
    @DisplayName("입고를 되돌린 뒤 다시 입고를 시작하면 그때 누른 사람이 입고 처리자가 된다")
    void startReceiving_afterCancelReceiving() {
        PurchaseOrder purchaseOrder = receivingOrder();
        purchaseOrder.cancelReceiving();

        purchaseOrder.startReceiving("HQ003", "최민수");

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVING);
        assertThat(purchaseOrder.getReceivedBy()).isEqualTo("HQ003");
        assertThat(purchaseOrder.getReceivedByName()).isEqualTo("최민수");
    }

    @Test
    @DisplayName("작성 중·입고 완료·취소된 발주는 입고를 시작할 수 없다")
    void startReceiving_invalidStatus() {
        PurchaseOrder draft = draftOrder();
        PurchaseOrder received = receivingOrder();
        received.receive(NOW);
        PurchaseOrder cancelled = draftOrder();
        cancelled.cancel("HQ001", "김영희", NOW, "공급사 단종");

        assertError(() -> draft.startReceiving("HQ002", "박철수"), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertError(() -> received.startReceiving("HQ002", "박철수"), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertError(() -> cancelled.startReceiving("HQ002", "박철수"), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
    }

    @Test
    @DisplayName("입고 처리 중인 발주를 입고 완료하면 RECEIVED가 되고 입고자·시각을 기록하며 입고 수량을 발주 수량으로 채운다")
    void receive_receiving() {
        PurchaseOrder purchaseOrder = receivingOrder();

        purchaseOrder.receive(LATER);

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVED);
        assertThat(purchaseOrder.getReceivedBy()).isEqualTo("HQ002");
        assertThat(purchaseOrder.getReceivedByName()).isEqualTo("박철수");
        assertThat(purchaseOrder.getReceivedAt()).isEqualTo(LATER);
        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getReceivedQuantity)
                .containsExactly(10);
    }

    @Test
    @DisplayName("입고를 시작하지 않은 확정 발주는 바로 입고 완료할 수 없다")
    void receive_confirmed() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ001", "김영희", NOW);

        assertError(() -> purchaseOrder.receive(LATER), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("작성 중인 발주는 입고할 수 없고 입고 수량도 그대로다")
    void receive_draft() {
        PurchaseOrder purchaseOrder = draftOrder();

        assertError(() -> purchaseOrder.receive(LATER), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getReceivedQuantity)
                .containsExactly(0);
    }

    @Test
    @DisplayName("이미 입고한 발주는 다시 입고할 수 없다")
    void receive_alreadyReceived() {
        PurchaseOrder purchaseOrder = receivingOrder();
        purchaseOrder.receive(NOW);

        assertError(() -> purchaseOrder.receive(LATER), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getReceivedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("취소된 발주는 입고할 수 없다")
    void receive_cancelled() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.cancel("HQ001", "김영희", NOW, "공급사 단종");

        assertError(() -> purchaseOrder.receive(LATER), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
    }

    @Test
    @DisplayName("입고 처리 중인 발주를 되돌리면 확정(CONFIRMED)으로 돌아가고 남겨 둔 입고 처리자도 비운다")
    void cancelReceiving_receiving() {
        PurchaseOrder purchaseOrder = receivingOrder();

        purchaseOrder.cancelReceiving();

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
        assertThat(purchaseOrder.getReceivedBy()).isNull();
        assertThat(purchaseOrder.getReceivedByName()).isNull();
    }

    @Test
    @DisplayName("입고 처리 중이 아닌 발주는 입고를 되돌릴 수 없다")
    void cancelReceiving_confirmed() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ001", "김영희", NOW);

        assertError(purchaseOrder::cancelReceiving, ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
    }

    @Test
    @DisplayName("입고 처리 중인 발주는 재고가 이미 늘었을 수 있어 취소할 수 없다")
    void cancel_receiving() {
        PurchaseOrder purchaseOrder = receivingOrder();

        assertError(() -> purchaseOrder.cancel("HQ001", "김영희", LATER, "납기 지연"), ErrorCode.PURCHASE_ORDER_RECEIVING);
        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVING);
        assertThat(purchaseOrder.getCancelledBy()).isNull();
        assertThat(purchaseOrder.getCancelledByName()).isNull();
    }

    @Test
    @DisplayName("입고한 발주는 취소할 수 없다")
    void cancel_received() {
        PurchaseOrder purchaseOrder = receivingOrder();
        purchaseOrder.receive(NOW);

        assertError(() -> purchaseOrder.cancel("HQ001", "김영희", LATER, "중복 입고"), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
    }

    @Test
    @DisplayName("DRAFT 발주를 취소하면 CANCELLED가 되고 취소자, 취소 시각, 사유를 기록한다")
    void cancel_draft() {
        PurchaseOrder purchaseOrder = draftOrder();

        purchaseOrder.cancel("HQ001", "김영희", LATER, "공급사 단종");

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CANCELLED);
        assertThat(purchaseOrder.getCancelledBy()).isEqualTo("HQ001");
        assertThat(purchaseOrder.getCancelledByName()).isEqualTo("김영희");
        assertThat(purchaseOrder.getCancelledAt()).isEqualTo(LATER);
        assertThat(purchaseOrder.getCancelReason()).isEqualTo("공급사 단종");
    }

    @Test
    @DisplayName("확정된 발주도 취소할 수 있고 확정 기록은 남는다")
    void cancel_confirmed() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ002", "박철수", NOW);

        purchaseOrder.cancel("HQ001", "김영희", LATER, "납기 지연");

        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.CANCELLED);
        assertThat(purchaseOrder.getConfirmedBy()).isEqualTo("HQ002");
        assertThat(purchaseOrder.getConfirmedByName()).isEqualTo("박철수");
        assertThat(purchaseOrder.getCancelledBy()).isEqualTo("HQ001");
        assertThat(purchaseOrder.getCancelledByName()).isEqualTo("김영희");
    }

    @Test
    @DisplayName("이미 취소된 발주를 다시 취소하면 PURCHASE_ORDER_INVALID_STATUS")
    void cancel_alreadyCancelled() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.cancel("HQ001", "김영희", NOW, "공급사 단종");

        assertError(() -> purchaseOrder.cancel("HQ001", "김영희", LATER, "중복 요청"), ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getCancelReason()).isEqualTo("공급사 단종");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("취소 사유가 없거나 공백이면 INVALID_REQUEST이고 상태는 그대로다")
    void cancel_blankReason(String reason) {
        PurchaseOrder purchaseOrder = draftOrder();

        assertError(() -> purchaseOrder.cancel("HQ001", "김영희", LATER, reason), ErrorCode.INVALID_REQUEST);
        assertThat(purchaseOrder.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
    }

    @Test
    @DisplayName("DRAFT 발주를 수정하면 헤더와 품목이 바뀌고 라인 번호와 총액을 다시 계산한다")
    void revise_headerAndLines() {
        PurchaseOrder purchaseOrder = draftOrder();

        purchaseOrder.revise("WH-HQ-002", LocalDate.of(2026, 12, 20), "수량 조정", List.of(
                new DraftLine("OF-002", "오일 필터", new BigDecimal("8500"), 3),
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 5)));

        assertThat(purchaseOrder.getTargetWarehouseCode()).isEqualTo("WH-HQ-002");
        assertThat(purchaseOrder.getExpectedArrival()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(purchaseOrder.getNote()).isEqualTo("수량 조정");
        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getLineNo, PurchaseOrderLine::getSku, PurchaseOrderLine::getQuantity)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "OF-002", 3),
                        org.assertj.core.groups.Tuple.tuple(2, "BP-001", 5));
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo("185500");
    }

    @Test
    @DisplayName("품목을 보내지 않으면(null) 헤더만 바뀌고 품목과 총액은 그대로다")
    void revise_keepsLinesWhenNull() {
        PurchaseOrder purchaseOrder = draftOrder();

        purchaseOrder.revise("WH-HQ-001", LocalDate.of(2026, 12, 15), null, null);

        assertThat(purchaseOrder.getExpectedArrival()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(purchaseOrder.getNote()).isNull();
        assertThat(purchaseOrder.getLines()).hasSize(1);
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo("320000");
    }

    @Test
    @DisplayName("품목을 줄이면 남은 품목이 라인 번호 1부터 다시 매겨진다")
    void revise_shrinksLines() {
        PurchaseOrder purchaseOrder = draft(List.of(
                new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10),
                new DraftLine("OF-002", "오일 필터", new BigDecimal("8500"), 3),
                new DraftLine("SP-003", "점화 플러그", new BigDecimal("12000"), 4)));

        purchaseOrder.revise("WH-HQ-001", LocalDate.of(2026, 12, 11), "긴급 보충", List.of(
                new DraftLine("SP-003", "점화 플러그", new BigDecimal("12000"), 4)));

        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getLineNo, PurchaseOrderLine::getSku)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, "SP-003"));
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo("48000");
    }

    @Test
    @DisplayName("확정된 발주를 수정하면 PURCHASE_ORDER_INVALID_STATUS이고 그대로다")
    void revise_confirmed() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ001", "김영희", NOW);

        assertError(() -> purchaseOrder.revise("WH-HQ-002", LocalDate.of(2026, 12, 20), "변경", null),
                ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        assertThat(purchaseOrder.getTargetWarehouseCode()).isEqualTo("WH-HQ-001");
    }

    @Test
    @DisplayName("취소된 발주를 수정하면 PURCHASE_ORDER_INVALID_STATUS")
    void revise_cancelled() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.cancel("HQ001", "김영희", NOW, "공급사 단종");

        assertError(() -> purchaseOrder.revise("WH-HQ-002", LocalDate.of(2026, 12, 20), "변경", null),
                ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
    }

    @Test
    @DisplayName("품목이 비었거나 같은 SKU가 두 줄이면 INVALID_REQUEST이고 기존 품목은 그대로다")
    void revise_invalidLines() {
        PurchaseOrder purchaseOrder = draftOrder();

        assertError(() -> purchaseOrder.revise("WH-HQ-001", LocalDate.of(2026, 12, 11), null, List.of()),
                ErrorCode.INVALID_REQUEST);
        assertError(() -> purchaseOrder.revise("WH-HQ-001", LocalDate.of(2026, 12, 11), null, List.of(
                        new DraftLine("OF-002", "오일 필터", new BigDecimal("8500"), 1),
                        new DraftLine("OF-002", "오일 필터", new BigDecimal("8500"), 2))),
                ErrorCode.INVALID_REQUEST);
        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getSku)
                .containsExactly("BP-001");
    }

    @Test
    @DisplayName("새 품목 중 수량이 잘못되면 INVALID_REQUEST이고 헤더와 기존 품목 모두 그대로다")
    void revise_invalidQuantityKeepsOriginal() {
        PurchaseOrder purchaseOrder = draftOrder();

        assertError(() -> purchaseOrder.revise("WH-HQ-002", LocalDate.of(2026, 12, 20), "변경", List.of(
                        new DraftLine("OF-002", "오일 필터", new BigDecimal("8500"), 2),
                        new DraftLine("SP-003", "점화 플러그", new BigDecimal("12000"), 0))),
                ErrorCode.INVALID_REQUEST);
        assertThat(purchaseOrder.getTargetWarehouseCode()).isEqualTo("WH-HQ-001");
        assertThat(purchaseOrder.getLines())
                .extracting(PurchaseOrderLine::getSku)
                .containsExactly("BP-001");
        assertThat(purchaseOrder.getTotalAmount()).isEqualByComparingTo("320000");
    }

    private PurchaseOrder draft(List<DraftLine> lines) {
        return PurchaseOrder.draft("PO-2026-0007", vendor, "WH-HQ-001", LocalDate.of(2026, 12, 11),
                "긴급 보충", "HQ002", "박철수", NOW, lines);
    }

    private PurchaseOrder draftOrder() {
        return draft(List.of(new DraftLine("BP-001", "브레이크 패드", new BigDecimal("32000"), 10)));
    }

    private PurchaseOrder receivingOrder() {
        PurchaseOrder purchaseOrder = draftOrder();
        purchaseOrder.confirm("HQ001", "김영희", NOW);
        purchaseOrder.startReceiving("HQ002", "박철수");
        return purchaseOrder;
    }

    private void assertInvalid(List<DraftLine> lines) {
        assertError(() -> draft(lines), ErrorCode.INVALID_REQUEST);
    }

    private void assertError(ThrowingCallable action, ErrorCode errorCode) {
        assertThatThrownBy(action)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(errorCode);
    }
}