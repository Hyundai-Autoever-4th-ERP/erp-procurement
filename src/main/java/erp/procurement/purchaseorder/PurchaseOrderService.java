package erp.procurement.purchaseorder;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderSearchCondition;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderDetailResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderListResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderSummaryResponse;
import erp.procurement.purchaseorder.dto.response.StatusCounts;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    // 생성자 주입
    private final PurchaseOrderRepository purchaseOrderRepository;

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
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findDetailByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(ErrorCode.PURCHASE_ORDER_NOT_FOUND));
        return PurchaseOrderDetailResponse.from(purchaseOrder);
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
}