package erp.procurement.purchaseorder;

import erp.procurement.client.inventory.InboundItem;
import erp.procurement.client.inventory.InventoryClient;
import erp.procurement.client.item.ItemClient;
import erp.procurement.client.item.ItemInfo;
import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderCreateRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderLineRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderSearchCondition;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderUpdateRequest;
import erp.procurement.purchaseorder.dto.response.*;
import erp.procurement.vendor.Vendor;
import erp.procurement.vendor.VendorRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PurchaseOrderService {

    // 정렬을 허용하는 필드 → 엔티티 경로 (그 외 필드는 400)
    private static final Map<String, String> SORT_PROPERTIES = Map.of(
            "poNumber", "poNumber",
            "vendorName", "vendor.name",
            "totalAmount", "totalAmount",
            "expectedArrival", "expectedArrival");

    // 정렬 필드 중 값이 비어 있을 수 있는 필드
    private static final String NULLABLE_SORT_PROPERTY = "expectedArrival";

    // 정렬 값이 같을 때 순서를 고정하는 기준
    private static final String TIE_BREAKER = "poNumber";

    // 조회 기간 최대 일수
    private static final int MAX_PERIOD_DAYS = 365;

    // 업무 기준 시간대 (지연 판단의 "오늘")
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    // 발주번호 형식 (PO-연도-순번, 순번은 최소 4자리로 앞을 0으로 채움. 예: PO-2026-0001, PO-2026-10000)
    private static final String PO_NUMBER_FORMAT = "PO-%d-%04d";

    // 생성자 주입
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final VendorRepository vendorRepository;
    private final ItemClient itemClient;
    private final InventoryClient inventoryClient;

    // 화면에서 받은 버전이 맞으면 버전을 바로 올리는 데 사용 (품목만 바뀌어도 다음 비교에서 바뀐 것을 알 수 있게)
    private final EntityManager entityManager;

    // 입고를 단계별 트랜잭션으로 나눠 커밋하는 데 사용 (Inventory를 부르기 전에 입고 처리 중 상태를 먼저 저장)
    private final PlatformTransactionManager transactionManager;

    // 목록 조회 (목록·전체 건수·상태별 건수가 같은 시점의 데이터를 보도록 REPEATABLE READ)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PurchaseOrderListResponse getPurchaseOrders(PurchaseOrderSearchCondition condition, Pageable pageable) {

        // 기간·정렬 검사
        validatePeriod(condition.from(), condition.to());
        Pageable sortedPageable = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), toSort(pageable.getSort()));

        // 작성일 기간: from 0시부터 to 다음 날 0시 전까지
        LocalDateTime from = condition.from() == null ? null : condition.from().atStartOfDay();
        LocalDateTime to = condition.to() == null ? null : condition.to().plusDays(1).atStartOfDay();
        LocalDate delayedBefore = condition.delayed() ? LocalDate.now(BUSINESS_ZONE) : null;
        String pattern = toPattern(condition.keyword());

        Page<PurchaseOrderSummaryResponse> page = purchaseOrderRepository.search(
                condition.status(), condition.vendorCode(), from, to, delayedBefore, pattern, sortedPageable);
        StatusCounts statusCounts = StatusCounts.from(purchaseOrderRepository.countByStatus(
                condition.vendorCode(), from, to, delayedBefore, pattern));

        return PurchaseOrderListResponse.of(page, statusCounts);
    }

    // KPI 요약 (쿼리 한 번이라 네 숫자가 항상 같은 시점 기준. 지연 판단은 목록의 delayed 필터와 같은 "오늘")
    public PurchaseOrderKpiResponse getKpi() {
        return purchaseOrderRepository.summarize(LocalDate.now(BUSINESS_ZONE));
    }

    // 상세 조회 (없는 발주번호면 404)
    public PurchaseOrderDetailResponse getPurchaseOrder(String poNumber) {
        return PurchaseOrderDetailResponse.from(findDetail(poNumber));
    }

    // 발주 작성: DRAFT 상태로 만들고, 품목의 부품명·단가는 지금 Item 값을 복사해 저장한다
    @Transactional
    public PurchaseOrderDetailResponse createPurchaseOrder(PurchaseOrderCreateRequest request,
                                                           String createdBy, String createdByName) {
        // 도착 예정일은 오늘(한국 시간) 이후만
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (request.expectedArrival().isBefore(today)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }

        // 같은 SKU가 두 줄이면 400
        validateUniqueSkus(request.lines());

        // 공급사: 없으면 404, 거래 중단이면 409
        Vendor vendor = vendorRepository.findByCode(request.vendorCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.VENDOR_NOT_FOUND));
        if (!vendor.isActive()) {
            throw new BusinessException(ErrorCode.VENDOR_INACTIVE);
        }

        // 부품: 지금 이름·단가를 가져와 스냅샷으로 쓴다 (없으면 404, 거래 중단이면 409)
        List<DraftLine> draftLines = toDraftLines(request.lines());

        PurchaseOrder purchaseOrder = PurchaseOrder.draft(nextPoNumber(today.getYear()), vendor,
                request.targetWarehouseCode(), request.expectedArrival(), request.note(),
                createdBy, createdByName, LocalDateTime.now(BUSINESS_ZONE), draftLines);

        try {
            // 바로 INSERT를 실행해서 발주번호 UNIQUE 위반을 이 자리에서 잡는다
            purchaseOrderRepository.saveAndFlush(purchaseOrder);
        } catch (DataIntegrityViolationException e) {
            // 동시에 작성되어 같은 번호를 받은 경우 → DB UNIQUE 제약이 막음 → 409 (다시 요청하면 다음 번호를 받는다)
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_NUMBER_CONFLICT);
        }
        return PurchaseOrderDetailResponse.from(purchaseOrder);
    }

    // 초안 수정: 보낸 값만 바꾸고, 품목을 보내면 통째로 바꾼다
    // 이미 있던 SKU는 작성 시점 부품명·단가를 그대로 쓰고, 새 SKU만 지금 Item 값을 복사한다
    @Transactional
    public PurchaseOrderDetailResponse updatePurchaseOrder(String poNumber, PurchaseOrderUpdateRequest request) {
        // 바꿀 값이 하나도 없으면 400
        if (!request.hasChanges()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }

        // 도착 예정일을 바꾼다면 오늘(한국 시간) 이후만
        if (request.expectedArrival() != null && request.expectedArrival().isBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }

        // 품목을 바꾼다면 같은 SKU가 두 줄이면 400
        if (request.lines() != null) {
            validateUniqueSkus(request.lines());
        }

        PurchaseOrder purchaseOrder = findForUpdate(poNumber, request.version());

        // Item을 부르기 전에 상태부터 확인한다 (확정된 발주에 없는 SKU를 보내도 404가 아니라 409가 나오게)
        if (purchaseOrder.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new BusinessException(ErrorCode.PURCHASE_ORDER_INVALID_STATUS);
        }

        List<DraftLine> draftLines = request.lines() == null ? null : toRevisedLines(purchaseOrder, request.lines());
        purchaseOrder.revise(
                request.targetWarehouseCode() != null ? request.targetWarehouseCode() : purchaseOrder.getTargetWarehouseCode(),
                request.expectedArrival() != null ? request.expectedArrival() : purchaseOrder.getExpectedArrival(),
                toNote(request.note(), purchaseOrder.getNote()),
                draftLines);

        // 바뀐 내용과 버전을 바로 DB에 반영해서 응답에 새 버전을 담는다
        purchaseOrderRepository.flush();

        return PurchaseOrderDetailResponse.from(purchaseOrder);
    }

    // 확정: DRAFT → CONFIRMED (확정자는 로그인 사용자, 확정 시각은 지금)
    @Transactional
    public PurchaseOrderDetailResponse confirmPurchaseOrder(String poNumber, Long version, String confirmedBy,
                                                            String confirmedByName) {
        PurchaseOrder purchaseOrder = findForUpdate(poNumber, version);
        purchaseOrder.confirm(confirmedBy, confirmedByName, LocalDateTime.now(BUSINESS_ZONE));
        purchaseOrderRepository.flush();
        return PurchaseOrderDetailResponse.from(purchaseOrder);
    }

    // 취소: DRAFT·CONFIRMED → CANCELLED (취소자는 로그인 사용자, 취소 시각은 지금, 사유는 요청에서)
    @Transactional
    public PurchaseOrderDetailResponse cancelPurchaseOrder(String poNumber, Long version, String cancelledBy,
                                                           String cancelledByName, String cancelReason) {
        PurchaseOrder purchaseOrder = findForUpdate(poNumber, version);
        purchaseOrder.cancel(cancelledBy, cancelledByName, LocalDateTime.now(BUSINESS_ZONE), cancelReason);
        purchaseOrderRepository.flush();
        return PurchaseOrderDetailResponse.from(purchaseOrder);
    }

    // 입고: CONFIRMED → RECEIVING → RECEIVED (입고자는 로그인 사용자, 입고 시각은 지금)
    // 발주 DB와 재고 DB를 한 트랜잭션으로 묶을 수 없어서 단계마다 따로 커밋한다
    // 1. 입고 처리 중(RECEIVING)으로 바꿔 커밋 → 2. 트랜잭션 밖에서 Inventory 호출 → 3. 결과 반영
    // Inventory 결과를 모르면(응답 지연·장애) RECEIVING으로 남겨 취소를 막고, 다시 입고해 결과를 확정하게 한다
    // 입고를 다시 시작할 때마다 버전이 바뀌므로, 버전으로 어느 입고 시도의 응답인지 구분한다
    // 입고 처리자는 처음 입고를 누른 사람으로 남기고, 다른 직원이 다시 입고해도 그 사람으로 Inventory에 요청한다
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PurchaseOrderDetailResponse receivePurchaseOrder(String poNumber, Long version, String receivedBy,
                                                            String receivedByName) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        // 1. 버전·상태를 확인하고 입고 처리 중으로 바꾼 뒤, 이번 시도의 버전과 Inventory에 보낼 내용을 꺼내 둔다
        //    (확정·입고 처리 중이 아니면 Inventory를 부르기 전에 409)
        ReceivingAttempt attempt = transaction.execute(status -> {
            PurchaseOrder purchaseOrder = findForUpdate(poNumber, version);
            purchaseOrder.startReceiving(receivedBy, receivedByName);
            purchaseOrderRepository.flush();
            List<InboundItem> items = purchaseOrder.getLines().stream()
                    .map(line -> new InboundItem(line.getSku(), line.getQuantity()))
                    .toList();
            return new ReceivingAttempt(purchaseOrder.getVersion(), purchaseOrder.getTargetWarehouseCode(),
                    purchaseOrder.getReceivedBy(), purchaseOrder.getReceivedByName(), items);
        });

        // 2. 재고 반영 요청 (발주번호를 입고 번호로 보내므로 다시 요청해도 Inventory는 한 번만 반영)
        try {
            inventoryClient.inbound(poNumber, attempt.warehouseCode(), attempt.receivedBy(), attempt.receivedByName(),
                    attempt.items());
        } catch (BusinessException e) {
            // Inventory가 입고 창고를 거절했으면 이번 시도로는 재고가 바뀌지 않았으므로 확정 상태로 되돌린다
            // 단, 그 사이 다른 입고 시도가 시작됐으면(버전이 바뀜) 그 시도의 결과를 모르므로 되돌리지 않는다
            // 그 밖의 실패는 재고가 이미 반영됐을 수 있으므로 입고 처리 중으로 남긴다
            if (e.getErrorCode() == ErrorCode.INVALID_RECEIVING_WAREHOUSE) {
                transaction.executeWithoutResult(status -> {
                    PurchaseOrder purchaseOrder = findLocked(poNumber);
                    if (purchaseOrder.getStatus() == PurchaseOrderStatus.RECEIVING
                            && purchaseOrder.getVersion().equals(attempt.version())) {
                        purchaseOrder.cancelReceiving();
                    }
                });
            }
            throw e;
        }

        // 3. 입고 완료
        //    성공 응답은 어느 시도의 것이든 이 발주번호의 재고가 반영됐다는 뜻이므로 그대로 반영하고,
        //    다른 시도가 먼저 입고 완료했으면 완료된 상세를 돌려준다
        return transaction.execute(status -> {
            PurchaseOrder purchaseOrder = findLocked(poNumber);
            if (purchaseOrder.getStatus() != PurchaseOrderStatus.RECEIVED) {
                purchaseOrder.receive(LocalDateTime.now(BUSINESS_ZONE));
                purchaseOrderRepository.flush();
            }
            return PurchaseOrderDetailResponse.from(purchaseOrder);
        });
    }

    // 기간은 둘 다 보내거나 둘 다 생략. 시작일이 종료일보다 늦거나 365일을 넘으면 400
    private void validatePeriod(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return;
        }
        if (from == null || to == null
                || from.isAfter(to)
                || ChronoUnit.DAYS.between(from, to) >= MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    // 요청 정렬을 엔티티 경로로 바꾸고, 마지막에 발주번호 내림차순을 붙여 순서를 고정한다
    private Sort toSort(Sort requested) {
        List<Sort.Order> orders = new ArrayList<>();
        boolean hasTieBreaker = false;

        for (Sort.Order order : requested) {
            String property = SORT_PROPERTIES.get(order.getProperty());
            if (property == null) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
            if (property.equals(TIE_BREAKER)) {
                hasTieBreaker = true;
            }
            // 도착 예정일이 비어 있는 발주는 방향과 상관없이 맨 뒤로
            // (비어 있을 수 없는 필드에 NULLS LAST를 붙이면 PostgreSQL이 인덱스 순서로 읽지 못하고 전체를 정렬한다)
            Sort.Order converted = new Sort.Order(order.getDirection(), property);
            orders.add(property.equals(NULLABLE_SORT_PROPERTY) ? converted.nullsLast() : converted);
        }

        if (!hasTieBreaker) {
            orders.add(Sort.Order.desc(TIE_BREAKER));
        }
        return Sort.by(orders);
    }

    // 검색어 정리
    private String toPattern(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        // LIKE 특수문자를 글자 그대로 찾도록 \를 붙인다 (\ 자체를 먼저 바꿔야 뒤에서 붙인 \와 섞이지 않는다)
        String escaped = keyword.trim().toLowerCase()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    // 같은 SKU가 두 줄이면 400 (부품을 조회하기 전에 확인해야 없는·거래 중단 SKU를 두 줄 보내도 404·409가 아니라 400이 된다)
    private void validateUniqueSkus(List<PurchaseOrderLineRequest> lines) {
        long distinctSkus = lines.stream().map(PurchaseOrderLineRequest::sku).distinct().count();
        if (distinctSkus != lines.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    // 요청 품목 + Item 부품 정보 → 도메인이 쓰는 작성 재료
    private List<DraftLine> toDraftLines(List<PurchaseOrderLineRequest> lines) {
        Map<String, ItemInfo> items = itemClient.findBySkus(
                lines.stream().map(PurchaseOrderLineRequest::sku).toList());

        List<DraftLine> draftLines = new ArrayList<>();
        for (PurchaseOrderLineRequest line : lines) {
            draftLines.add(toDraftLine(items.get(line.sku()), line));
        }
        return draftLines;
    }

    // 수정 요청 품목 → 작성 재료 (이미 있던 SKU는 기존 스냅샷, 새 SKU만 Item에서 조회)
    private List<DraftLine> toRevisedLines(PurchaseOrder purchaseOrder, List<PurchaseOrderLineRequest> lines) {
        Map<String, PurchaseOrderLine> currentLines = purchaseOrder.getLines().stream()
                .collect(Collectors.toMap(PurchaseOrderLine::getSku, Function.identity()));
        List<String> newSkus = lines.stream()
                .map(PurchaseOrderLineRequest::sku)
                .filter(sku -> !currentLines.containsKey(sku))
                .toList();
        Map<String, ItemInfo> newItems = newSkus.isEmpty() ? Map.of() : itemClient.findBySkus(newSkus);

        List<DraftLine> draftLines = new ArrayList<>();
        for (PurchaseOrderLineRequest line : lines) {
            PurchaseOrderLine current = currentLines.get(line.sku());
            if (current != null) {
                draftLines.add(new DraftLine(current.getSku(), current.getNameSnapshot(),
                        current.getUnitPriceSnapshot(), line.quantity()));
            } else {
                draftLines.add(toDraftLine(newItems.get(line.sku()), line));
            }
        }
        return draftLines;
    }

    // Item 부품 하나 → 작성 재료 (없으면 404, 거래 중단이면 409)
    private DraftLine toDraftLine(ItemInfo item, PurchaseOrderLineRequest line) {
        if (item == null) {
            throw new BusinessException(ErrorCode.ITEM_NOT_FOUND);
        }
        if (!item.active()) {
            throw new BusinessException(ErrorCode.ITEM_INACTIVE);
        }
        return new DraftLine(item.sku(), item.name(), item.unitPrice(), line.quantity());
    }

    // 비고: 보내지 않으면(null) 그대로, 빈 문자열이면 삭제
    private String toNote(String requested, String current) {
        if (requested == null) {
            return current;
        }
        return requested.isBlank() ? null : requested;
    }

    // 올해 발주번호 중 가장 큰 순번 + 1 (올해 첫 발주면 0001)
    // 순번은 "PO-2026-" 다음 글자부터라서 시작 위치는 접두어 길이 + 1 (substring은 1부터 센다)
    private String nextPoNumber(int year) {
        String prefix = "PO-" + year + "-";
        purchaseOrderRepository.lockNumberYear(year);
        int next = purchaseOrderRepository.findMaxPoSequence(prefix + "%", prefix.length() + 1)
                .orElse(0) + 1;
        return String.format(PO_NUMBER_FORMAT, year, next);
    }

    // 발주번호로 공급사·품목까지 한 번에 조회 (없으면 404)
    private PurchaseOrder findDetail(String poNumber) {
        return purchaseOrderRepository.findDetailByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(ErrorCode.PURCHASE_ORDER_NOT_FOUND));
    }

    // 입고 단계 사이에 다시 잠그는 발주 (버전은 첫 단계에서 확인했으므로 비교하지 않음, 없으면 404)
    private PurchaseOrder findLocked(String poNumber) {
        return purchaseOrderRepository.findForUpdateByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(ErrorCode.PURCHASE_ORDER_NOT_FOUND));
    }

    // 수정·확정·취소·입고할 발주 (없으면 404)
    // 행을 잠근 뒤 화면을 열 때 받은 버전과 비교하고, 다르면 그 사이 다른 사람이 바꾼 것이므로 409
    // 같으면 버전을 바로 올려 둔다 (품목만 바뀌고 발주 행 값이 그대로여도 다음 비교에서 바뀐 것을 알 수 있게)
    private PurchaseOrder findForUpdate(String poNumber, Long version) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findForUpdateByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(ErrorCode.PURCHASE_ORDER_NOT_FOUND));
        if (!purchaseOrder.getVersion().equals(version)) {
            throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
        }
        entityManager.lock(purchaseOrder, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return purchaseOrder;
    }

    // 입고 시도 하나의 정보: 입고 처리 중으로 바꾼 뒤의 버전(어느 시도의 응답인지 구분), Inventory에 보낼 내용
    // (트랜잭션이 끝난 뒤에도 쓰도록 값으로 꺼내 둔다)
    private record ReceivingAttempt(Long version, String warehouseCode, String receivedBy, String receivedByName,
                                    List<InboundItem> items) {
    }
}