package erp.procurement.purchaseorder;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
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

    // 확정자 이름 (확정 시점 이름, 확정 전에는 null)
    private String confirmedByName;

    // 도착 예정일 (납기 희망일)
    private LocalDate expectedArrival;

    // 입고 시각, 입고 처리자 사번
    private LocalDateTime receivedAt;

    private String receivedBy;

    // 입고 처리자 이름 (입고 시점 이름, 입고 전에는 null)
    private String receivedByName;

    // 취소 시각
    private LocalDateTime cancelledAt;

    // 취소자 사번, 취소 사유
    private String cancelledBy;

    private String cancelReason;

    // 취소자 이름 (취소 시점 이름, 취소 전에는 null)
    private String cancelledByName;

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

    // 생성 메서드만 열어 두고 생성자는 private로 막기
    private PurchaseOrder(String poNumber, Vendor vendor, String targetWarehouseCode, LocalDate expectedArrival,
                          String note, String createdBy, String createdByName, LocalDateTime createdAt) {
        this.poNumber = poNumber;
        this.vendor = vendor;
        this.targetWarehouseCode = targetWarehouseCode;
        this.expectedArrival = expectedArrival;
        this.note = note;
        this.createdBy = createdBy;
        this.createdByName = createdByName;
        this.createdAt = createdAt;
        this.status = PurchaseOrderStatus.DRAFT;
        this.totalAmount = BigDecimal.ZERO;
    }

    // 발주 작성: 항상 DRAFT로 시작하고, 품목은 적은 순서대로 라인 번호 1, 2, 3...을 받는다
    public static PurchaseOrder draft(String poNumber, Vendor vendor, String targetWarehouseCode,
                                      LocalDate expectedArrival, String note,
                                      String createdBy, String createdByName, LocalDateTime createdAt,
                                      List<DraftLine> draftLines) {
        validateLines(draftLines);

        PurchaseOrder purchaseOrder = new PurchaseOrder(poNumber, vendor, targetWarehouseCode,
                expectedArrival, note, createdBy, createdByName, createdAt);
        purchaseOrder.replaceLines(draftLines);
        return purchaseOrder;
    }

    // 초안 수정: 작성 중(DRAFT)인 발주만 고칠 수 있다
    // 헤더는 받은 값으로 바꾸고, 품목은 보냈을 때(null이 아닐 때)만 통째로 바꾼다
    public void revise(String targetWarehouseCode, LocalDate expectedArrival, String note,
                       List<DraftLine> draftLines) {
        if (status != PurchaseOrderStatus.DRAFT) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }
        if (draftLines != null) {
            validateLines(draftLines);
            replaceLines(draftLines);
        }
        this.targetWarehouseCode = targetWarehouseCode;
        this.expectedArrival = expectedArrival;
        this.note = note;
    }

    // 확정: 작성 중(DRAFT)인 발주만 확정할 수 있고, 거래가 중단된 공급사에는 확정할 수 없다
    public void confirm(String confirmedBy, String confirmedByName, LocalDateTime confirmedAt) {
        if (status != PurchaseOrderStatus.DRAFT) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }
        if (!vendor.isActive()) {
            throw new BusinessException(ErrorCode.VENDOR_INACTIVE);
        }
        this.status = PurchaseOrderStatus.CONFIRMED;
        this.confirmedBy = confirmedBy;
        this.confirmedByName = confirmedByName;
        this.confirmedAt = confirmedAt;
    }

    // 입고 시작: 확정(CONFIRMED)된 발주를 입고 처리 중(RECEIVING)으로 바꾼다
    // Inventory 결과를 모르는 동안 취소되지 않도록 재고 반영을 요청하기 전에 먼저 저장한다
    // 이미 입고 처리 중이면 그대로 둔다 (응답을 받지 못한 입고를 다시 요청하는 경우)
    // 처음 입고를 누른 사람을 입고 처리자로 남기고, 다른 직원이 다시 입고해도 처음 처리자를 그대로 둔다
    // (Inventory 재고 이력의 처리자와 발주의 입고 처리자가 같도록)
    public void startReceiving(String receivedBy, String receivedByName) {
        if (status != PurchaseOrderStatus.CONFIRMED && status != PurchaseOrderStatus.RECEIVING) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }
        this.status = PurchaseOrderStatus.RECEIVING;
        if (this.receivedBy == null) {
            this.receivedBy = receivedBy;
            this.receivedByName = receivedByName;
        }
    }

    // 입고 완료: Inventory가 재고 반영을 확인해 준 입고 처리 중(RECEIVING) 발주만 완료할 수 있고,
    // 전량 입고라 품목별 입고 수량을 발주 수량으로 채운다
    // 입고 처리자는 입고를 시작할 때 남긴 사람이다
    public void receive(LocalDateTime receivedAt) {
        if (status != PurchaseOrderStatus.RECEIVING) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }
        lines.forEach(PurchaseOrderLine::receiveAll);
        this.status = PurchaseOrderStatus.RECEIVED;
        this.receivedAt = receivedAt;
    }

    // 입고 되돌리기: Inventory가 입고를 거절해 재고가 바뀌지 않은 게 확실할 때만 확정(CONFIRMED)으로 되돌린다
    // 입고를 시작할 때 남긴 처리자도 비운다 (다음 입고는 그때 누른 사람이 처리자가 된다)
    public void cancelReceiving() {
        if (status != PurchaseOrderStatus.RECEIVING) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }
        this.status = PurchaseOrderStatus.CONFIRMED;
        this.receivedBy = null;
        this.receivedByName = null;
    }

    // 취소: 입고 전(DRAFT, CONFIRMED)인 발주만 취소할 수 있고, 취소 사유는 반드시 남긴다
    public void cancel(String cancelledBy, String cancelledByName, LocalDateTime cancelledAt, String cancelReason) {
        if (cancelReason == null || cancelReason.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        // 입고 처리 중이면 재고가 이미 늘었을 수 있으므로 취소하지 않는다 (입고를 다시 진행해 결과를 확정해야 한다)
        if (status == PurchaseOrderStatus.RECEIVING) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_RECEIVING);
        }
        if (status != PurchaseOrderStatus.DRAFT && status != PurchaseOrderStatus.CONFIRMED) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }
        this.status = PurchaseOrderStatus.CANCELLED;
        this.cancelledBy = cancelledBy;
        this.cancelledByName = cancelledByName;
        this.cancelledAt = cancelledAt;
        this.cancelReason = cancelReason;
    }

    // 품목 목록은 읽기만 가능 (밖에서 add·remove로 바꾸지 못하게)
    public List<PurchaseOrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }

    // 작성·수정 공통 품목 규칙
    private static void validateLines(List<DraftLine> draftLines) {
        // 품목이 하나도 없는 발주는 만들 수 없다
        if (draftLines == null || draftLines.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        // 같은 부품은 한 줄로만 적는다 (수량을 합쳐서)
        long distinctSkus = draftLines.stream().map(DraftLine::sku).distinct().count();
        if (distinctSkus != draftLines.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    // 품목을 통째로 바꾸고 라인 번호를 1부터 다시 매긴다
    // 같은 라인 번호는 기존 라인을 재사용해 내용만 덮어쓴다
    // (지우고 같은 번호로 새로 넣으면 Hibernate가 INSERT를 DELETE보다 먼저 실행해 (purchase_order_id, line_no) UNIQUE에 걸린다)
    private void replaceLines(List<DraftLine> draftLines) {
        // 먼저 모든 품목을 검사한다 (하나라도 잘못되면 기존 품목은 그대로 남는다)
        draftLines.forEach(PurchaseOrderLine::validate);

        for (int i = 0; i < draftLines.size(); i++) {
            if (i < lines.size()) {
                lines.get(i).overwrite(draftLines.get(i));
            } else {
                lines.add(PurchaseOrderLine.create(this, i + 1, draftLines.get(i)));
            }
        }
        // 남는 기존 라인은 뒤에서부터 지운다 (orphanRemoval로 DELETE)
        while (lines.size() > draftLines.size()) {
            lines.remove(lines.size() - 1);
        }
        // 총액 = 라인 금액(스냅샷 단가 × 수량)의 합
        this.totalAmount = lines.stream()
                .map(PurchaseOrderLine::getLineAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}