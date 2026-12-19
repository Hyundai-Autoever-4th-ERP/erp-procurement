package erp.procurement.purchaseorder;

import erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderSummaryResponse;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    // 상태를 뺀 공통 검색 조건 (목록과 상태별 건수가 같이 쓴다)
    // 날짜·시각 파라미터는 PostgreSQL이 "? is null"만 보고 타입을 알 수 없어서 cast로 타입을 적어 준다
    // 검색어 패턴의 \는 이스케이프 문자 (사용자가 입력한 %, _를 글자 그대로 찾는다)
    String COMMON_FILTER = """
            where (:vendorCode is null or v.code = :vendorCode)
              and (cast(:from as LocalDateTime) is null or po.createdAt >= :from)
              and (cast(:to as LocalDateTime) is null or po.createdAt < :to)
              and (cast(:delayedBefore as LocalDate) is null
                   or (po.status = erp.procurement.purchaseorder.PurchaseOrderStatus.CONFIRMED
                       and po.expectedArrival < :delayedBefore))
              and (:pattern is null
                   or lower(po.poNumber) like :pattern escape '\\'
                   or lower(v.name) like :pattern escape '\\')
            """;

    // 상태 조건 (목록에만 붙는다)
    String STATUS_FILTER = """
              and (:status is null or po.status = :status)
            """;

    // 발주번호로 한 건 조회 (상세·상태 변경에서 사용)
    Optional<PurchaseOrder> findByPoNumber(String poNumber);

    // 상세 조회: 공급사와 품목을 한 번의 쿼리로 같이 가져온다 (LAZY라 따로 조회하면 쿼리가 3번 나간다)
    @EntityGraph(attributePaths = {"vendor", "lines"})
    Optional<PurchaseOrder> findDetailByPoNumber(String poNumber);

    // 수정·확정·취소용 조회: 행을 잠가(SELECT ... FOR UPDATE) 같은 발주를 동시에 바꾸는 요청은 앞 요청이 끝날 때까지 기다린다
    // 화면을 열 때 받은 버전과의 비교·버전 올리기는 서비스가 한다
    // 락은 발주에만 걸어야 해서 공급사·품목을 같이 가져오지 않는다 (응답을 만들 때 트랜잭션 안에서 지연 로딩)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PurchaseOrder> findForUpdateByPoNumber(String poNumber);

    // 잠금 획득 후 별도 SELECT로 직전 트랜잭션이 커밋한 순번을 읽는다.
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(20559, :year)", nativeQuery = true)
    int lockNumberYear(@Param("year") int year);

    // 해당 연도 발주번호 순번 중 가장 큰 값 (예: PO-2026-0007 → 7, 없으면 빈 값)
    // 문자열로 비교하면 "9999"가 "10000"보다 크게 잡히므로 뒤쪽 순번을 숫자로 바꿔 비교한다
    @Query("""
            select max(cast(substring(po.poNumber, :sequenceStart) as Integer))
            from PurchaseOrder po
            where po.poNumber like :prefix
            """)
    Optional<Integer> findMaxPoSequence(@Param("prefix") String prefix,
                                        @Param("sequenceStart") int sequenceStart);

    // 목록 검색: 공급사를 조인하고 품목 수는 서브쿼리로 세서, 한 번의 쿼리로 목록 DTO를 만든다
    @Query(value = """
            select new erp.procurement.purchaseorder.dto.response.PurchaseOrderSummaryResponse(
                po.poNumber, v.code, v.name, size(po.lines), po.totalAmount, po.status,
                po.expectedArrival, po.receivedAt, po.cancelledAt,
                po.createdBy, po.createdByName, po.createdAt)
            from PurchaseOrder po join po.vendor v
            """ + COMMON_FILTER + STATUS_FILTER,
            countQuery = """
            select count(po)
            from PurchaseOrder po join po.vendor v
            """ + COMMON_FILTER + STATUS_FILTER)
    Page<PurchaseOrderSummaryResponse> search(@Param("status") PurchaseOrderStatus status,
                                              @Param("vendorCode") String vendorCode,
                                              @Param("from") LocalDateTime from,
                                              @Param("to") LocalDateTime to,
                                              @Param("delayedBefore") LocalDate delayedBefore,
                                              @Param("pattern") String pattern,
                                              Pageable pageable);

    // 상태별 건수 (상태 탭 숫자): 상태 조건만 빼고 목록과 같은 조건을 적용한다
    @Query("""
            select new erp.procurement.purchaseorder.PurchaseOrderStatusCount(po.status, count(po))
            from PurchaseOrder po join po.vendor v
            """ + COMMON_FILTER + """
            group by po.status
            """)
    List<PurchaseOrderStatusCount> countByStatus(@Param("vendorCode") String vendorCode,
                                                 @Param("from") LocalDateTime from,
                                                 @Param("to") LocalDateTime to,
                                                 @Param("delayedBefore") LocalDate delayedBefore,
                                                 @Param("pattern") String pattern);

    // KPI 요약: 조건마다 해당하는 행만 세서, 한 번의 쿼리로 카드 4개 숫자를 만든다
    @Query("""
            select new erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse(
                count(case when po.status <> erp.procurement.purchaseorder.PurchaseOrderStatus.CANCELLED then 1 end),
                count(case when po.status = erp.procurement.purchaseorder.PurchaseOrderStatus.DRAFT then 1 end),
                count(case when po.status = erp.procurement.purchaseorder.PurchaseOrderStatus.CONFIRMED then 1 end),
                count(case when po.status = erp.procurement.purchaseorder.PurchaseOrderStatus.CONFIRMED
                                and po.expectedArrival < :today then 1 end))
            from PurchaseOrder po
            """)
    PurchaseOrderKpiResponse summarize(@Param("today") LocalDate today);
}