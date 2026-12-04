package erp.procurement.purchaseorder;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.vendor.Vendor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseOrderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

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

    private PurchaseOrder draft(List<DraftLine> lines) {
        return PurchaseOrder.draft("PO-2026-0007", vendor, "WH-HQ-001", LocalDate.of(2026, 12, 11),
                "긴급 보충", "HQ002", "박철수", NOW, lines);
    }

    private void assertInvalid(List<DraftLine> lines) {
        assertThatThrownBy(() -> draft(lines))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }
}