package erp.procurement.purchaseorder;

import erp.procurement.vendor.Vendor;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "purchase_orders")
// 값을 읽는 메서드들(값을 쓰기는 막고, 읽기만 public으로 열기)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrder {

    // 발주 ID
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 발주번호 (예: PO-2026-0001)
    @Column(nullable = false, unique = true)
    private String poNumber;

    // 공급사 (필요할 때만 조회하도록 LAZY)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private Vendor vendor;

    // 입고될 본사 창고 코드 (Inventory의 창고 코드, 예: WH-HQ-001)
    @Column(nullable = false)
    private String targetWarehouseCode;

    // 상태 (enum 이름을 문자열로 저장)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseOrderStatus status;

    // 작성자 사번, 작성 시점 이름, 작성 시각
    @Column(nullable = false)
    private String createdBy;

    private String createdByName;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 확정자 사번, 확정 시각, 공급사 전달 시각
    private String confirmedBy;

    private LocalDateTime confirmedAt;

    private LocalDateTime orderedAt;

    // 도착 예정일 (납기 희망일)
    private LocalDate expectedArrival;

    // 입고 시각, 입고 처리자 사번
    private LocalDateTime receivedAt;

    private String receivedBy;

    // 취소 시각
    private LocalDateTime cancelledAt;

    // 총액 (품목별 단가 × 수량의 합, 부가세 별도)
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount;

    // 비고
    private String note;

    // 버전 (낙관적 락): 확정·취소·입고가 동시에 들어와도 하나만 성공하고 나머지는 실패한다
    @Version
    private Long version;

    // 발주 품목 (발주를 통해서만 추가·삭제, 라인 번호 순서로 조회)
    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    // 품목 목록은 읽기만 가능 (밖에서 add·remove로 바꾸지 못하게)
    public List<PurchaseOrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}