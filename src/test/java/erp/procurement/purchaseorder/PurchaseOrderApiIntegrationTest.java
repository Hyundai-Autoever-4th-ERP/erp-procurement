package erp.procurement.purchaseorder;

import com.jayway.jsonpath.JsonPath;
import erp.procurement.support.TestTokens;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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

    @PersistenceContext
    EntityManager entityManager;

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

    @Test
    @DisplayName("발주를 작성하면 201과 Location, 작성 시점 부품명·단가로 계산한 상세를 반환한다")
    void create_success() throws Exception {
        givenVendor("VD-902", true);

        String body = mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("VD-902", today.plusDays(7), """
                                [{"sku": "OIL-FLT-001", "quantity": 10}, {"sku": "BRK-PAD-FR-001", "quantity": 2}]
                                """)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        matchesPattern("/api/v1/purchase-orders/PO-" + today.getYear() + "-\\d{4,}")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.vendorCode").value("VD-902"))
                .andExpect(jsonPath("$.data.targetWarehouseCode").value("WH-HQ-001"))
                .andExpect(jsonPath("$.data.createdBy").value("HQ002"))
                .andExpect(jsonPath("$.data.createdByName").value("박철수"))
                .andExpect(jsonPath("$.data.lines[0].lineNo").value(1))
                .andExpect(jsonPath("$.data.lines[0].name").value("오일필터"))
                .andExpect(jsonPath("$.data.lines[0].unitPrice").value(3200.0))
                .andExpect(jsonPath("$.data.lines[0].lineAmount").value(32000.0))
                .andExpect(jsonPath("$.data.lines[1].lineNo").value(2))
                .andExpect(jsonPath("$.data.lines[1].lineAmount").value(77000.0))
                .andExpect(jsonPath("$.data.totalAmount").value(109000.0))
                .andReturn().getResponse().getContentAsString();

        String poNumber = JsonPath.read(body, "$.data.poNumber");
        mockMvc.perform(get(URL + "/" + poNumber))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lines.length()").value(2));
    }

    @Test
    @DisplayName("주문을 저장한 트랜잭션이 끝나기 전에는 다른 연결이 같은 연도 번호를 발급할 수 없다")
    void numberLockIsScopedToYearAndTransaction() throws Exception {
        givenVendor("VD-902", true);
        String body = createBody("VD-902", today.plusDays(7), oneLine("OIL-FLT-001"));

        String number = createAndReadPoNumber(body);
        int orderYear = Integer.parseInt(number.split("-")[1]);
        try (var connection = jdbcTemplate.getDataSource().getConnection();
             var statement = connection.prepareStatement("SELECT pg_try_advisory_xact_lock(20559, ?)")) {
            statement.setInt(1, orderYear);
            try (var sameYear = statement.executeQuery()) {
                assertThat(sameYear.next()).isTrue();
                assertThat(sameYear.getBoolean(1)).isFalse();
            }
            statement.setInt(1, orderYear + 1);
            try (var nextYear = statement.executeQuery()) {
                assertThat(nextYear.next()).isTrue();
                assertThat(nextYear.getBoolean(1)).isTrue();
            }
        }
    }

    @Test
    @DisplayName("발주번호는 올해 마지막 번호 다음 순번이다")
    void create_nextPoNumber() throws Exception {
        givenVendor("VD-902", true);
        String body = createBody("VD-902", today.plusDays(7), oneLine("OIL-FLT-001"));

        int first = poSequence(createAndReadPoNumber(body));
        int second = poSequence(createAndReadPoNumber(body));

        assertThat(second).isEqualTo(first + 1);
    }

    @Test
    @DisplayName("발주번호 순번은 숫자로 비교해서 9999와 10000이 있으면 10001을 발급한다")
    void create_nextPoNumberComparesNumerically() throws Exception {
        givenVendor(VENDOR_CODE, true);
        String prefix = "PO-" + today.getYear() + "-";
        insertOrder(prefix + "9999", "DRAFT", "1000", today.plusDays(1), today.atTime(9, 0));
        insertOrder(prefix + "10000", "DRAFT", "1000", today.plusDays(1), today.atTime(9, 0));

        String poNumber = createAndReadPoNumber(createBody(VENDOR_CODE, today.plusDays(7), oneLine("OIL-FLT-001")));

        assertThat(poNumber).isEqualTo(prefix + "10001");
    }

    @Test
    @DisplayName("없는 공급사면 404와 VENDOR_NOT_FOUND를 반환한다")
    void create_vendorNotFound() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("VD-999", today.plusDays(7), oneLine("OIL-FLT-001"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("VENDOR_NOT_FOUND"));
    }

    @Test
    @DisplayName("거래 중단 공급사면 409와 VENDOR_INACTIVE를 반환한다")
    void create_vendorInactive() throws Exception {
        givenVendor("VD-903", false);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("VD-903", today.plusDays(7), oneLine("OIL-FLT-001"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VENDOR_INACTIVE"));
    }

    @Test
    @DisplayName("없는 부품이면 404와 ITEM_NOT_FOUND를 반환한다")
    void create_itemNotFound() throws Exception {
        givenVendor("VD-902", true);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("VD-902", today.plusDays(7), oneLine("NO-SUCH-SKU"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("ITEM_NOT_FOUND"));
    }

    @Test
    @DisplayName("거래 중단 부품이면 409와 ITEM_INACTIVE를 반환한다")
    void create_itemInactive() throws Exception {
        givenVendor("VD-902", true);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("VD-902", today.plusDays(7), oneLine("WPR-BLD-22"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_INACTIVE"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCreateRequests")
    @DisplayName("잘못된 작성 요청이면 400과 INVALID_REQUEST를 반환한다")
    void create_invalidRequest(String description, String body) throws Exception {
        givenVendor("VD-902", true);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    static Stream<Arguments> invalidCreateRequests() {
        LocalDate nextWeek = LocalDate.now(BUSINESS_ZONE).plusDays(7);
        return Stream.of(
                Arguments.of("공급사 코드 없음", """
                        {"targetWarehouseCode": "WH-HQ-001", "expectedArrival": "%s", "lines": [{"sku": "OIL-FLT-001", "quantity": 1}]}
                        """.formatted(nextWeek)),
                Arguments.of("입고 창고 없음", """
                        {"vendorCode": "VD-902", "expectedArrival": "%s", "lines": [{"sku": "OIL-FLT-001", "quantity": 1}]}
                        """.formatted(nextWeek)),
                Arguments.of("도착 예정일 없음", """
                        {"vendorCode": "VD-902", "targetWarehouseCode": "WH-HQ-001", "lines": [{"sku": "OIL-FLT-001", "quantity": 1}]}
                        """),
                Arguments.of("품목 없음", createBody("VD-902", nextWeek, "[]")),
                Arguments.of("품목에 null", createBody("VD-902", nextWeek, "[null]")),
                Arguments.of("수량 0", createBody("VD-902", nextWeek, """
                        [{"sku": "OIL-FLT-001", "quantity": 0}]""")),
                Arguments.of("수량 없음", createBody("VD-902", nextWeek, """
                        [{"sku": "OIL-FLT-001"}]""")),
                Arguments.of("SKU 공백", createBody("VD-902", nextWeek, """
                        [{"sku": " ", "quantity": 1}]""")),
                Arguments.of("같은 SKU 두 줄", createBody("VD-902", nextWeek, """
                        [{"sku": "OIL-FLT-001", "quantity": 1}, {"sku": "OIL-FLT-001", "quantity": 2}]""")),
                Arguments.of("없는 SKU 두 줄", createBody("VD-902", nextWeek, """
                        [{"sku": "NO-SUCH-SKU", "quantity": 1}, {"sku": "NO-SUCH-SKU", "quantity": 2}]""")),
                Arguments.of("거래 중단 SKU 두 줄", createBody("VD-902", nextWeek, """
                        [{"sku": "WPR-BLD-22", "quantity": 1}, {"sku": "WPR-BLD-22", "quantity": 2}]""")),
                Arguments.of("도착 예정일이 어제", createBody("VD-902",
                        LocalDate.now(BUSINESS_ZONE).minusDays(1), oneLine("OIL-FLT-001"))),
                Arguments.of("비고 501자", """
                        {"vendorCode": "VD-902", "targetWarehouseCode": "WH-HQ-001", "expectedArrival": "%s", "note": "%s", "lines": [{"sku": "OIL-FLT-001", "quantity": 1}]}
                        """.formatted(nextWeek, "가".repeat(501))),
                Arguments.of("JSON 형식 오류", "{")
        );
    }

    @Test
    @DisplayName("DRAFT 발주를 확정하면 200과 CONFIRMED 상세를 반환하고 확정자·버전이 저장된다")
    void confirm_draft() throws Exception {
        givenOrders();

        mockMvc.perform(confirm("PO-TEST-0001", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.poNumber").value("PO-TEST-0001"))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmedBy").value("HQ002"))
                .andExpect(jsonPath("$.data.confirmedByName").value("박철수"))
                .andExpect(jsonPath("$.data.confirmedAt").value(notNullValue()))
                .andExpect(jsonPath("$.data.cancelledAt").value(nullValue()));

        Map<String, Object> row = savedRow("PO-TEST-0001");
        assertThat(row)
                .containsEntry("status", "CONFIRMED")
                .containsEntry("confirmed_by", "HQ002")
                .containsEntry("confirmed_by_name", "박철수");
        assertThat((Long) row.get("version")).isPositive();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO-TEST-0002", "PO-TEST-0004", "PO-TEST-0005"})
    @DisplayName("DRAFT가 아닌 발주(확정·입고 완료·취소)를 확정하면 409와 PURCHASE_ORDER_INVALID_STATUS를 반환한다")
    void confirm_invalidStatus(String poNumber) throws Exception {
        givenOrders();

        mockMvc.perform(confirm(poNumber, 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_INVALID_STATUS"));
    }

    @Test
    @DisplayName("공급사가 거래 중단이면 확정할 수 없고 409와 VENDOR_INACTIVE를 반환한다")
    void confirm_inactiveVendor() throws Exception {
        givenOrders();
        jdbcTemplate.update("update vendors set active = false where code = ?", VENDOR_CODE);

        mockMvc.perform(confirm("PO-TEST-0001", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VENDOR_INACTIVE"));
    }

    @Test
    @DisplayName("없는 발주를 확정하면 404와 PURCHASE_ORDER_NOT_FOUND를 반환한다")
    void confirm_notFound() throws Exception {
        mockMvc.perform(confirm("PO-NONE-9999", 0))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO-TEST-0001", "PO-TEST-0002"})
    @DisplayName("DRAFT·CONFIRMED 발주를 취소하면 200과 CANCELLED 상세를 반환하고 취소자·사유가 저장된다")
    void cancel_success(String poNumber) throws Exception {
        givenOrders();

        mockMvc.perform(cancel(poNumber, """
                        {"version": 0, "reason": "공급사 단종으로 발주 취소"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.poNumber").value(poNumber))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledBy").value("HQ002"))
                .andExpect(jsonPath("$.data.cancelledByName").value("박철수"))
                .andExpect(jsonPath("$.data.cancelReason").value("공급사 단종으로 발주 취소"))
                .andExpect(jsonPath("$.data.cancelledAt").value(notNullValue()));

        Map<String, Object> row = savedRow(poNumber);
        assertThat(row)
                .containsEntry("status", "CANCELLED")
                .containsEntry("cancelled_by", "HQ002")
                .containsEntry("cancelled_by_name", "박철수")
                .containsEntry("cancel_reason", "공급사 단종으로 발주 취소");
        assertThat((Long) row.get("version")).isPositive();
        assertThat(row.get("cancelled_at")).isNotNull();
    }

    @Test
    @DisplayName("취소 사유는 200자까지 저장할 수 있다")
    void cancel_reasonMaxLength() throws Exception {
        givenOrders();
        String reason = "가".repeat(200);

        mockMvc.perform(cancel("PO-TEST-0001", """
                        {"version": 0, "reason": "%s"}
                        """.formatted(reason)))
                .andExpect(status().isOk());

        assertThat(savedRow("PO-TEST-0001")).containsEntry("cancel_reason", reason);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO-TEST-0004", "PO-TEST-0005"})
    @DisplayName("입고 완료·이미 취소된 발주를 취소하면 409와 PURCHASE_ORDER_INVALID_STATUS를 반환한다")
    void cancel_invalidStatus(String poNumber) throws Exception {
        givenOrders();

        mockMvc.perform(cancel(poNumber, """
                        {"version": 0, "reason": "중복 요청"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_INVALID_STATUS"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCancelRequests")
    @DisplayName("취소 사유가 잘못되면 400과 INVALID_REQUEST를 반환한다")
    void cancel_invalidRequest(String description, String body) throws Exception {
        givenOrders();

        mockMvc.perform(cancel("PO-TEST-0001", body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    static Stream<Arguments> invalidCancelRequests() {
        return Stream.of(
                Arguments.of("사유 없음", """
                        {"version": 0}"""),
                Arguments.of("빈 사유", """
                        {"version": 0, "reason": ""}"""),
                Arguments.of("공백 사유", """
                        {"version": 0, "reason": "   "}"""),
                Arguments.of("사유 201자", """
                        {"version": 0, "reason": "%s"}""".formatted("가".repeat(201))),
                Arguments.of("버전 없음", """
                        {"reason": "공급사 단종"}"""),
                Arguments.of("본문 없음", "")
        );
    }

    @Test
    @DisplayName("없는 발주를 취소하면 404와 PURCHASE_ORDER_NOT_FOUND를 반환한다")
    void cancel_notFound() throws Exception {
        mockMvc.perform(cancel("PO-NONE-9999", """
                        {"version": 0, "reason": "공급사 단종"}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_NOT_FOUND"));
    }

    @Test
    @DisplayName("헤더만 보내면 보낸 값만 바뀌고 나머지와 품목은 그대로다")
    void update_headerOnly() throws Exception {
        givenOrders();
        LocalDate newArrival = today.plusDays(14);

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "expectedArrival": "%s", "note": "납기 조정"}
                        """.formatted(newArrival)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.expectedArrival").value(newArrival.toString()))
                .andExpect(jsonPath("$.data.note").value("납기 조정"))
                .andExpect(jsonPath("$.data.targetWarehouseCode").value("WH-HQ-001"))
                .andExpect(jsonPath("$.data.totalAmount").value(1000.0))
                .andExpect(jsonPath("$.data.lines").isEmpty());
    }

    @Test
    @DisplayName("품목을 교체하면 기존 SKU는 작성 시점 단가를 유지하고 새 SKU만 지금 단가를 쓴다")
    void update_replaceLines() throws Exception {
        givenDraftWithLines();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "lines": [{"sku": "OIL-FLT-001", "quantity": 10}, {"sku": "BRK-PAD-FR-001", "quantity": 2}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines.length()").value(2))
                .andExpect(jsonPath("$.data.lines[0].lineNo").value(1))
                .andExpect(jsonPath("$.data.lines[0].sku").value("OIL-FLT-001"))
                .andExpect(jsonPath("$.data.lines[0].name").value("오일필터(작성 당시)"))
                .andExpect(jsonPath("$.data.lines[0].unitPrice").value(1000.0))
                .andExpect(jsonPath("$.data.lines[0].lineAmount").value(10000.0))
                .andExpect(jsonPath("$.data.lines[1].lineNo").value(2))
                .andExpect(jsonPath("$.data.lines[1].sku").value("BRK-PAD-FR-001"))
                .andExpect(jsonPath("$.data.lines[1].unitPrice").value(38500.0))
                .andExpect(jsonPath("$.data.totalAmount").value(87000.0));

        List<Map<String, Object>> lines = savedLines("PO-TEST-0001");
        assertThat(lines).extracting(row -> row.get("line_no")).containsExactly(1, 2);
        assertThat(lines).extracting(row -> row.get("sku")).containsExactly("OIL-FLT-001", "BRK-PAD-FR-001");
        assertThat((BigDecimal) lines.get(0).get("unit_price_snapshot")).isEqualByComparingTo("1000");
        assertThat((Long) savedRow("PO-TEST-0001").get("version")).isPositive();
    }

    @Test
    @DisplayName("품목을 줄이면 남은 품목이 라인 번호 1부터 다시 저장된다")
    void update_shrinkLines() throws Exception {
        givenDraftWithLines();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "lines": [{"sku": "AIR-FLT-002", "quantity": 4}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andExpect(jsonPath("$.data.lines[0].lineNo").value(1))
                .andExpect(jsonPath("$.data.lines[0].sku").value("AIR-FLT-002"))
                .andExpect(jsonPath("$.data.totalAmount").value(8000.0));

        List<Map<String, Object>> lines = savedLines("PO-TEST-0001");
        assertThat(lines).extracting(row -> row.get("line_no")).containsExactly(1);
        assertThat(lines).extracting(row -> row.get("sku")).containsExactly("AIR-FLT-002");
    }

    @Test
    @DisplayName("비고에 빈 문자열을 보내면 비고가 지워진다")
    void update_clearNote() throws Exception {
        givenOrders();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "note": ""}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.note").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO-TEST-0002", "PO-TEST-0004", "PO-TEST-0005"})
    @DisplayName("DRAFT가 아닌 발주를 수정하면 부품 조회보다 먼저 409와 PURCHASE_ORDER_INVALID_STATUS를 반환한다")
    void update_invalidStatus(String poNumber) throws Exception {
        givenOrders();

        mockMvc.perform(update(poNumber, """
                        {"version": 0, "lines": [{"sku": "NO-SUCH-SKU", "quantity": 1}]}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_INVALID_STATUS"));
    }

    @Test
    @DisplayName("새로 추가한 부품이 없으면 404와 ITEM_NOT_FOUND를 반환한다")
    void update_newItemNotFound() throws Exception {
        givenOrders();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "lines": [{"sku": "NO-SUCH-SKU", "quantity": 1}]}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("ITEM_NOT_FOUND"));
    }

    @Test
    @DisplayName("새로 추가한 부품이 거래 중단이면 409와 ITEM_INACTIVE를 반환한다")
    void update_newItemInactive() throws Exception {
        givenOrders();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "lines": [{"sku": "WPR-BLD-22", "quantity": 1}]}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_INACTIVE"));
    }

    @Test
    @DisplayName("없는 발주를 수정하면 404와 PURCHASE_ORDER_NOT_FOUND를 반환한다")
    void update_notFound() throws Exception {
        mockMvc.perform(update("PO-NONE-9999", """
                        {"version": 0, "note": "변경"}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_NOT_FOUND"));
    }

    @Test
    @DisplayName("상세 조회 응답에 발주 버전이 담긴다")
    void detail_version() throws Exception {
        givenOrders();

        mockMvc.perform(get(URL + "/PO-TEST-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(0));
    }

    @Test
    @DisplayName("다른 직원이 먼저 품목을 저장한 뒤 이전 화면의 버전으로 저장하면 409와 CONCURRENT_MODIFICATION을 반환하고, 먼저 저장한 품목은 그대로 남는다")
    void update_staleVersion() throws Exception {
        givenDraftWithLines();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "lines": [{"sku": "OIL-FLT-001", "quantity": 3}, {"sku": "AIR-FLT-002", "quantity": 1}, {"sku": "BRK-PAD-FR-001", "quantity": 2}]}
                        """))
                .andExpect(status().isOk());

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "lines": [{"sku": "OIL-FLT-001", "quantity": 5}]}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_MODIFICATION"));

        assertThat(savedLines("PO-TEST-0001")).extracting(row -> row.get("sku"))
                .containsExactly("OIL-FLT-001", "AIR-FLT-002", "BRK-PAD-FR-001");
    }

    @Test
    @DisplayName("응답의 새 버전으로 이어서 수정할 수 있다")
    void update_chainWithResponseVersion() throws Exception {
        givenOrders();

        String response = mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "note": "첫 번째 저장"}
                        """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long newVersion = ((Number) JsonPath.read(response, "$.data.version")).longValue();

        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": %d, "note": "두 번째 저장"}
                        """.formatted(newVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.note").value("두 번째 저장"));
    }

    @Test
    @DisplayName("확정 응답의 버전은 저장된 버전과 같고, 그 버전으로 이어서 취소할 수 있다")
    void cancel_withConfirmResponseVersion() throws Exception {
        givenOrders();

        String response = mockMvc.perform(confirm("PO-TEST-0001", 0))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long newVersion = ((Number) JsonPath.read(response, "$.data.version")).longValue();
        assertThat(savedRow("PO-TEST-0001")).containsEntry("version", newVersion);

        mockMvc.perform(cancel("PO-TEST-0001", """
                        {"version": %d, "reason": "공급사 단종"}
                        """.formatted(newVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("화면을 연 뒤 다른 직원이 수정했으면 이전 버전으로 확정할 수 없어 409이고 DRAFT로 남는다")
    void confirm_staleVersion() throws Exception {
        givenOrders();
        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "note": "수량 확인 중"}
                        """))
                .andExpect(status().isOk());

        mockMvc.perform(confirm("PO-TEST-0001", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_MODIFICATION"));

        assertThat(savedRow("PO-TEST-0001")).containsEntry("status", "DRAFT");
    }

    @Test
    @DisplayName("화면을 연 뒤 다른 직원이 수정했으면 이전 버전으로 취소할 수 없어 409이고 DRAFT로 남는다")
    void cancel_staleVersion() throws Exception {
        givenOrders();
        mockMvc.perform(update("PO-TEST-0001", """
                        {"version": 0, "note": "곧 확정"}
                        """))
                .andExpect(status().isOk());

        mockMvc.perform(cancel("PO-TEST-0001", """
                        {"version": 0, "reason": "필요 없음"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_MODIFICATION"));

        assertThat(savedRow("PO-TEST-0001")).containsEntry("status", "DRAFT");
    }

    @Test
    @DisplayName("버전 없이 확정하면 400과 INVALID_REQUEST를 반환한다")
    void confirm_missingVersion() throws Exception {
        givenOrders();

        mockMvc.perform(post(URL + "/PO-TEST-0001/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidUpdateRequests")
    @DisplayName("잘못된 수정 요청이면 400과 INVALID_REQUEST를 반환한다")
    void update_invalidRequest(String description, String body) throws Exception {
        givenOrders();

        mockMvc.perform(update("PO-TEST-0001", body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    static Stream<Arguments> invalidUpdateRequests() {
        return Stream.of(
                Arguments.of("버전 없음", """
                        {"note": "변경"}"""),
                Arguments.of("바꿀 값 없음", """
                        {"version": 0}"""),
                Arguments.of("도착 예정일이 어제", """
                        {"version": 0, "expectedArrival": "%s"}""".formatted(LocalDate.now(BUSINESS_ZONE).minusDays(1))),
                Arguments.of("입고 창고 공백", """
                        {"version": 0, "targetWarehouseCode": "   "}"""),
                Arguments.of("비고 501자", """
                        {"version": 0, "note": "%s"}""".formatted("가".repeat(501))),
                Arguments.of("품목 0개", """
                        {"version": 0, "lines": []}"""),
                Arguments.of("품목에 null", """
                        {"version": 0, "lines": [null]}"""),
                Arguments.of("수량 0", """
                        {"version": 0, "lines": [{"sku": "OIL-FLT-001", "quantity": 0}]}"""),
                Arguments.of("같은 SKU 두 줄", """
                        {"version": 0, "lines": [{"sku": "OIL-FLT-001", "quantity": 1}, {"sku": "OIL-FLT-001", "quantity": 2}]}"""),
                Arguments.of("없는 SKU 두 줄", """
                        {"version": 0, "lines": [{"sku": "NO-SUCH-SKU", "quantity": 1}, {"sku": "NO-SUCH-SKU", "quantity": 2}]}"""),
                Arguments.of("거래 중단 SKU 두 줄", """
                        {"version": 0, "lines": [{"sku": "WPR-BLD-22", "quantity": 1}, {"sku": "WPR-BLD-22", "quantity": 2}]}"""),
                Arguments.of("JSON 형식 오류", "{")
        );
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

    private void givenVendor(String code, boolean active) {
        jdbcTemplate.update("insert into vendors (code, name, active) values (?, ?, ?)",
                code, "작성테스트공급사", active);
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

    private MockHttpServletRequestBuilder cancel(String poNumber, String body) {
        return post(URL + "/" + poNumber + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_MANAGER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletRequestBuilder confirm(String poNumber, long version) {
        return post(URL + "/" + poNumber + "/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": %d}""".formatted(version));
    }

    private Map<String, Object> savedRow(String poNumber) {
        entityManager.flush();
        return jdbcTemplate.queryForMap("""
                select status, confirmed_by, confirmed_by_name, cancelled_by, cancelled_by_name, cancelled_at,
                       cancel_reason, version
                from purchase_orders where po_number = ?
                """, poNumber);
    }

    private void givenDraftWithLines() {
        givenOrders();
        insertLine("PO-TEST-0001", 1, "OIL-FLT-001", "오일필터(작성 당시)", "1000", 3);
        insertLine("PO-TEST-0001", 2, "AIR-FLT-002", "에어필터", "2000", 1);
    }

    private MockHttpServletRequestBuilder update(String poNumber, String body) {
        return patch(URL + "/" + poNumber)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private List<Map<String, Object>> savedLines(String poNumber) {
        entityManager.flush();
        return jdbcTemplate.queryForList("""
                select line_no, sku, name_snapshot, unit_price_snapshot, quantity
                from purchase_order_lines
                where purchase_order_id = (select id from purchase_orders where po_number = ?)
                order by line_no
                """, poNumber);
    }

    private static String createBody(String vendorCode, LocalDate expectedArrival, String lines) {
        return """
                {"vendorCode": "%s", "targetWarehouseCode": "WH-HQ-001", "expectedArrival": "%s", "note": "긴급 보충", "lines": %s}
                """.formatted(vendorCode, expectedArrival, lines);
    }

    private static String oneLine(String sku) {
        return """
                [{"sku": "%s", "quantity": 1}]""".formatted(sku);
    }

    private String createAndReadPoNumber(String body) throws Exception {
        String response = mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.poNumber");
    }

    private int poSequence(String poNumber) {
        return Integer.parseInt(poNumber.substring(poNumber.lastIndexOf('-') + 1));
    }
}