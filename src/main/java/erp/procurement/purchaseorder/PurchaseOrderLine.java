package erp.procurement.purchaseorder;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "purchase_order_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrderLine {

    // 품목 ID
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 소속 발주 (발주 없이 품목만 존재할 수 없음)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    // 라인 번호 (발주 안에서 1부터, 발주 + 라인 번호 조합이 유일)
    @Column(nullable = false)
    private int lineNo;

    // 부품 SKU (Item 서비스의 식별자)
    @Column(nullable = false)
    private String sku;

    // 작성 시점 부품명·단가 (Item 마스터가 바뀌어도 그대로 유지)
    @Column(nullable = false)
    private String nameSnapshot;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal unitPriceSnapshot;

    // 발주 수량, 입고 수량
    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int receivedQuantity;

    // 생성 메서드만 열어 두고 생성자는 private로 막기
    private PurchaseOrderLine(PurchaseOrder purchaseOrder, int lineNo, String sku,
                              String nameSnapshot, BigDecimal unitPriceSnapshot, int quantity) {
        this.purchaseOrder = purchaseOrder;
        this.lineNo = lineNo;
        this.sku = sku;
        this.nameSnapshot = nameSnapshot;
        this.unitPriceSnapshot = unitPriceSnapshot;
        this.quantity = quantity;
        this.receivedQuantity = 0;
    }

    // 발주 작성·수정 시 PurchaseOrder에서만 호출한다 (같은 패키지 안에서만 사용)
    static PurchaseOrderLine create(PurchaseOrder purchaseOrder, int lineNo, DraftLine draftLine) {
        validate(draftLine);
        return new PurchaseOrderLine(purchaseOrder, lineNo, draftLine.sku(),
                draftLine.name(), draftLine.unitPrice(), draftLine.quantity());
    }

    // 초안 수정 시 PurchaseOrder에서만 호출한다: 라인 번호는 그대로 두고 품목 내용만 바꾼다
    void overwrite(DraftLine draftLine) {
        validate(draftLine);
        this.sku = draftLine.sku();
        this.nameSnapshot = draftLine.name();
        this.unitPriceSnapshot = draftLine.unitPrice();
        this.quantity = draftLine.quantity();
    }

    // 입고 시 PurchaseOrder에서만 호출한다: 전량 입고라 입고 수량을 발주 수량으로 채운다
    void receiveAll() {
        this.receivedQuantity = this.quantity;
    }

    // 수량은 1 이상, 단가는 0 이상 (DB CHECK 제약과 같은 규칙)
    static void validate(DraftLine draftLine) {
        if (draftLine.quantity() < 1
                || draftLine.unitPrice() == null
                || draftLine.unitPrice().signum() < 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    // 라인 금액 = 스냅샷 단가 × 수량
    public BigDecimal getLineAmount() {
        return unitPriceSnapshot.multiply(BigDecimal.valueOf(quantity));
    }
}