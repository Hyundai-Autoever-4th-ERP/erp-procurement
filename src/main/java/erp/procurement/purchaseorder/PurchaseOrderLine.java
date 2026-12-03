package erp.procurement.purchaseorder;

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
}