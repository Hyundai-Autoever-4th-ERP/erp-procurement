package erp.procurement.purchaseorder;

import com.jayway.jsonpath.JsonPath;
import erp.procurement.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class PurchaseOrderApiIntegrationTest {

    static final String URL = "/api/v1/purchase-orders";
    static final String VENDOR_CODE = "VD-901";
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbcTemplate;

    MockMvc mockMvc;

    LocalDate today;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_STAFF")))
                .build();
        today = LocalDate.now(BUSINESS_ZONE);
    }

    @Test
    @DisplayName("공급사로 거르면 그 공급사의 발주만 발주번호 내림차순으로 반환한다")
    void list_filterByVendor() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("vendorCode", VENDOR_CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.content[*].poNumber").value(contains(
                        "PO-TEST-0005", "PO-TEST-0004", "PO-TEST-0003", "PO-TEST-0002", "PO-TEST-0001")))
                .andExpect(jsonPath("$.data.content[*].vendorName").value(everyItem(is("테스트공급사"))))
                .andExpect(jsonPath("$.data.content[3].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.content[3].lineCount").value(2))
                .andExpect(jsonPath("$.data.content[3].createdBy").value("HQ002"))
                .andExpect(jsonPath("$.data.content[3].createdByName").value("박철수"))
                .andExpect(jsonPath("$.data.content[4].lineCount").value(0));
    }

    @Test
    @DisplayName("상태로 거르면 목록만 줄고 상태 탭 건수는 상태 조건 없이 센다")
    void list_filterByStatus_keepsStatusCounts() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("vendorCode", VENDOR_CODE).param("status", "CONFIRMED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[*].poNumber").value(contains("PO-TEST-0003", "PO-TEST-0002")))
                .andExpect(jsonPath("$.data.statusCounts.all").value(5))
                .andExpect(jsonPath("$.data.statusCounts.draft").value(1))
                .andExpect(jsonPath("$.data.statusCounts.confirmed").value(2))
                .andExpect(jsonPath("$.data.statusCounts.received").value(1))
                .andExpect(jsonPath("$.data.statusCounts.cancelled").value(1));
    }

    @Test
    @DisplayName("지연만 조회하면 확정 상태이면서 도착 예정일이 지난 발주만 반환한다")
    void list_delayedOnly() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("vendorCode", VENDOR_CODE).param("delayed", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].poNumber").value("PO-TEST-0002"))
                .andExpect(jsonPath("$.data.statusCounts.all").value(1))
                .andExpect(jsonPath("$.data.statusCounts.confirmed").value(1));
    }

    @Test
    @DisplayName("검색어는 발주번호를 대소문자와 앞뒤 공백 없이 찾는다")
    void list_keywordByPoNumber() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("keyword", "  po-test-0003 "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].poNumber").value("PO-TEST-0003"));
    }

    @Test
    @DisplayName("검색어는 공급사명 일부로도 찾는다")
    void list_keywordByVendorName() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("keyword", "테스트공급"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"_", "%"})
    @DisplayName("검색어의 _와 %는 글자 그대로 찾는다")
    void list_keywordWildcardIsLiteral(String keyword) throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("총액 내림차순으로 정렬한다")
    void list_sortByTotalAmountDesc() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("vendorCode", VENDOR_CODE).param("sort", "totalAmount,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].poNumber").value(contains(
                        "PO-TEST-0002", "PO-TEST-0005", "PO-TEST-0003", "PO-TEST-0004", "PO-TEST-0001")));
    }

    @Test
    @DisplayName("정렬 값이 같으면 발주번호 내림차순으로 순서를 고정한다")
    void list_sortTieBreaker() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("vendorCode", VENDOR_CODE).param("sort", "vendorName,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].poNumber").value(contains(
                        "PO-TEST-0005", "PO-TEST-0004", "PO-TEST-0003", "PO-TEST-0002", "PO-TEST-0001")));
    }

    @Test
    @DisplayName("작성일 기간은 시작일과 종료일 당일을 포함한다")
    void list_period() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL)
                        .param("vendorCode", VENDOR_CODE)
                        .param("from", today.minusDays(7).toString())
                        .param("to", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].poNumber").value(contains(
                        "PO-TEST-0005", "PO-TEST-0003", "PO-TEST-0001")));
    }

    @Test
    @DisplayName("페이지 크기와 번호대로 나눠서 반환한다")
    void list_paging() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL).param("vendorCode", VENDOR_CODE).param("size", "2").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].poNumber").value(contains("PO-TEST-0003", "PO-TEST-0002")))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3));
    }

    @Test
    @DisplayName("기간이 정확히 365일이면 조회할 수 있다")
    void list_periodBoundary() throws Exception {
        mockMvc.perform(get(URL).param("from", "2025-12-03").param("to", "2026-12-02"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "status=CANCELED",
            "status=draft",
            "sort=note,asc",
            "from=2026-11-01",
            "to=2026-11-30",
            "from=2026-12-03&to=2026-11-01",
            "from=2025-12-02&to=2026-12-02",
            "from=2026-1-1&to=2026-01-31",
            "delayed=abc"
    })
    @DisplayName("잘못된 검색 조건이면 400과 INVALID_REQUEST를 반환한다")
    void list_invalidRequest(String query) throws Exception {
        mockMvc.perform(get(URL + "?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("KPI는 취소를 뺀 전체, 승인 대기, 도착 예정, 지연 건수를 센다")
    void kpi_counts() throws Exception {
        long activeTotal = readLong(URL + "/summary", "$.data.activeTotal");
        long draft = readLong(URL + "/summary", "$.data.draft");
        long confirmed = readLong(URL + "/summary", "$.data.confirmed");
        long delayed = readLong(URL + "/summary", "$.data.delayed");

        givenOrders();

        mockMvc.perform(get(URL + "/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeTotal").value(activeTotal + 4))
                .andExpect(jsonPath("$.data.draft").value(draft + 1))
                .andExpect(jsonPath("$.data.confirmed").value(confirmed + 2))
                .andExpect(jsonPath("$.data.delayed").value(delayed + 1));
    }

    @Test
    @DisplayName("상세 조회하면 헤더와 품목을 라인 번호 순으로 반환한다")
    void detail_returnsHeaderAndLines() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL + "/PO-TEST-0002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.poNumber").value("PO-TEST-0002"))
                .andExpect(jsonPath("$.data.vendorCode").value(VENDOR_CODE))
                .andExpect(jsonPath("$.data.vendorName").value("테스트공급사"))
                .andExpect(jsonPath("$.data.targetWarehouseCode").value("WH-HQ-001"))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.totalAmount").value(5000.0))
                .andExpect(jsonPath("$.data.createdBy").value("HQ002"))
                .andExpect(jsonPath("$.data.createdByName").value("박철수"))
                .andExpect(jsonPath("$.data.lines.length()").value(2))
                .andExpect(jsonPath("$.data.lines[0].lineNo").value(1))
                .andExpect(jsonPath("$.data.lines[0].sku").value("OIL-FLT-001"))
                .andExpect(jsonPath("$.data.lines[0].name").value("오일필터"))
                .andExpect(jsonPath("$.data.lines[0].unitPrice").value(1000.0))
                .andExpect(jsonPath("$.data.lines[0].quantity").value(3))
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(0))
                .andExpect(jsonPath("$.data.lines[0].lineAmount").value(3000.0))
                .andExpect(jsonPath("$.data.lines[1].lineNo").value(2))
                .andExpect(jsonPath("$.data.lines[1].lineAmount").value(2000.0));
    }

    @Test
    @DisplayName("품목이 없는 발주는 빈 품목 목록을 반환한다")
    void detail_noLines() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL + "/PO-TEST-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lines").isEmpty());
    }

    @Test
    @DisplayName("없는 발주번호면 404와 PURCHASE_ORDER_NOT_FOUND를 반환한다")
    void detail_notFound() throws Exception {
        mockMvc.perform(get(URL + "/PO-NONE-9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_NOT_FOUND"));
    }

    private void givenOrders() {
        jdbcTemplate.update("insert into vendors (code, name, active) values (?, ?, true)",
                VENDOR_CODE, "테스트공급사");

        insertOrder("PO-TEST-0001", "DRAFT", "1000", today.plusDays(10), today.atTime(23, 59));
        insertOrder("PO-TEST-0002", "CONFIRMED", "5000", today.minusDays(1), today.minusDays(10).atTime(9, 0));
        insertOrder("PO-TEST-0003", "CONFIRMED", "3000", today.plusDays(3), today.minusDays(5).atTime(9, 0));
        insertOrder("PO-TEST-0004", "RECEIVED", "2000", today.minusDays(20), today.minusDays(30).atTime(9, 0));
        insertOrder("PO-TEST-0005", "CANCELLED", "4000", today.plusDays(5), today.minusDays(3).atTime(9, 0));

        insertLine("PO-TEST-0002", 1, "OIL-FLT-001", "오일필터", "1000", 3);
        insertLine("PO-TEST-0002", 2, "AIR-FLT-002", "에어필터", "2000", 1);
    }

    private void insertOrder(String poNumber, String status, String totalAmount,
                             LocalDate expectedArrival, LocalDateTime createdAt) {
        jdbcTemplate.update("""
                        insert into purchase_orders (po_number, vendor_id, target_warehouse_code, status,
                                                     created_by, created_by_name, created_at,
                                                     expected_arrival, total_amount)
                        values (?, (select id from vendors where code = ?), 'WH-HQ-001', ?,
                                'HQ002', '박철수', ?, ?, ?)
                        """,
                poNumber, VENDOR_CODE, status, createdAt, expectedArrival, new BigDecimal(totalAmount));
    }

    private void insertLine(String poNumber, int lineNo, String sku, String name,
                            String unitPrice, int quantity) {
        jdbcTemplate.update("""
                        insert into purchase_order_lines (purchase_order_id, line_no, sku, name_snapshot,
                                                          unit_price_snapshot, quantity)
                        values ((select id from purchase_orders where po_number = ?), ?, ?, ?, ?, ?)
                        """,
                poNumber, lineNo, sku, name, new BigDecimal(unitPrice), quantity);
    }

    private long readLong(String url, String path) throws Exception {
        String body = mockMvc.perform(get(url)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, path)).longValue();
    }
}