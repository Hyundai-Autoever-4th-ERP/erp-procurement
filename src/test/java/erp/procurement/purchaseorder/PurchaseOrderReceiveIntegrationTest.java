package erp.procurement.purchaseorder;

import erp.procurement.client.inventory.InboundItem;
import erp.procurement.client.inventory.InventoryClient;
import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import erp.procurement.support.TestTokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PurchaseOrderReceiveIntegrationTest {

    static final String URL = "/api/v1/purchase-orders";
    static final String VENDOR_CODE = "VD-903";
    static final String PO_PREFIX = "PO-RCV-";
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    InventoryClient inventoryClient;

    MockMvc mockMvc;

    LocalDate today;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_STAFF")))
                .build();
        today = LocalDate.now(BUSINESS_ZONE);

        jdbcTemplate.update("insert into vendors (code, name, active) values (?, ?, true)", VENDOR_CODE, "입고테스트공급사");
        insertOrder("PO-RCV-0001", "DRAFT");
        insertOrder("PO-RCV-0002", "CONFIRMED");
        insertOrder("PO-RCV-0003", "RECEIVING");
        insertOrder("PO-RCV-0004", "RECEIVED");
        insertOrder("PO-RCV-0005", "CANCELLED");
        insertLine("PO-RCV-0002", 1, "OIL-FLT-001", "오일필터", "1000", 3);
        insertLine("PO-RCV-0002", 2, "AIR-FLT-002", "에어필터", "2000", 1);
        insertLine("PO-RCV-0003", 1, "OIL-FLT-001", "오일필터", "1000", 5);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("""
                delete from purchase_order_lines
                where purchase_order_id in (select id from purchase_orders where po_number like ?)
                """, PO_PREFIX + "%");
        jdbcTemplate.update("delete from purchase_orders where po_number like ?", PO_PREFIX + "%");
        jdbcTemplate.update("delete from vendors where code = ?", VENDOR_CODE);
    }

    @Test
    @DisplayName("확정된 발주를 입고하면 Inventory에 재고 증가를 요청하고 RECEIVED가 되며 입고 수량이 발주 수량으로 채워진다")
    void receive() throws Exception {
        mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.receivedBy").value("HQ002"))
                .andExpect(jsonPath("$.data.receivedByName").value("박철수"))
                .andExpect(jsonPath("$.data.receivedAt").value(notNullValue()))
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(3))
                .andExpect(jsonPath("$.data.lines[1].receivedQuantity").value(1));

        verify(inventoryClient).inbound("PO-RCV-0002", "WH-HQ-001", "HQ002", "박철수",
                List.of(new InboundItem("OIL-FLT-001", 3), new InboundItem("AIR-FLT-002", 1)));
        Map<String, Object> row = savedRow("PO-RCV-0002");
        assertThat(row).containsEntry("status", "RECEIVED").containsEntry("received_by", "HQ002")
                .containsEntry("received_by_name", "박철수");
        assertThat(row.get("received_at")).isNotNull();
    }

    @Test
    @DisplayName("입고 처리 중인 발주는 다시 입고할 수 있고, 같은 발주번호로 Inventory를 불러 RECEIVED가 된다")
    void receive_retryReceiving() throws Exception {
        mockMvc.perform(receive("PO-RCV-0003", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(5));

        verify(inventoryClient).inbound("PO-RCV-0003", "WH-HQ-001", "HQ002", "박철수",
                List.of(new InboundItem("OIL-FLT-001", 5)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PO-RCV-0001", "PO-RCV-0004", "PO-RCV-0005"})
    @DisplayName("작성 중·입고 완료·취소된 발주를 입고하면 Inventory를 부르지 않고 409를 반환한다")
    void receive_invalidStatus(String poNumber) throws Exception {
        mockMvc.perform(receive(poNumber, 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_INVALID_STATUS"));

        verifyNoInteractions(inventoryClient);
    }

    @Test
    @DisplayName("입고한 발주를 응답의 새 버전으로 다시 입고하면 409이고 Inventory는 한 번만 호출된다")
    void receive_twice() throws Exception {
        String response = mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long newVersion = ((Number) com.jayway.jsonpath.JsonPath.read(response, "$.data.version")).longValue();

        mockMvc.perform(receive("PO-RCV-0002", newVersion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_INVALID_STATUS"));

        verify(inventoryClient, times(1)).inbound(anyString(), anyString(), anyString(), any(), anyList());
    }

    @Test
    @DisplayName("화면을 연 뒤 발주가 바뀌어 버전이 다르면 Inventory를 부르지 않고 409를 반환하며 상태도 그대로다")
    void receive_staleVersion() throws Exception {
        mockMvc.perform(receive("PO-RCV-0002", 5))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_MODIFICATION"));

        verifyNoInteractions(inventoryClient);
        assertThat(savedRow("PO-RCV-0002")).containsEntry("status", "CONFIRMED");
    }

    @Test
    @DisplayName("버전 없이 입고하면 400을 반환한다")
    void receive_missingVersion() throws Exception {
        mockMvc.perform(post(URL + "/PO-RCV-0002/receive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));

        verifyNoInteractions(inventoryClient);
    }

    @Test
    @DisplayName("없는 발주를 입고하면 404를 반환한다")
    void receive_notFound() throws Exception {
        mockMvc.perform(receive("PO-NONE-9999", 0))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"BRANCH_MANAGER", "BRANCH_STAFF"})
    @DisplayName("지점 사용자는 입고할 수 없어 403을 반환한다")
    void receive_forbidden(String role) throws Exception {
        mockMvc.perform(receive("PO-RCV-0002", 0).header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        verifyNoInteractions(inventoryClient);
    }

    @Test
    @DisplayName("Inventory 결과를 확인하지 못하면 503이고 발주는 입고 처리 중(RECEIVING)으로 남으며, 처음 입고 처리자는 저장되지만 상세에는 아직 보이지 않는다")
    void receive_inventoryUnavailable() throws Exception {
        doThrow(new BusinessException(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE))
                .when(inventoryClient).inbound(any(), any(), any(), any(), any());

        mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("INVENTORY_SERVICE_UNAVAILABLE"));

        assertThat(savedRow("PO-RCV-0002"))
                .containsEntry("status", "RECEIVING")
                .containsEntry("received_by", "HQ002")
                .containsEntry("received_by_name", "박철수");
        mockMvc.perform(get(URL + "/PO-RCV-0002"))
                .andExpect(jsonPath("$.data.status").value("RECEIVING"))
                .andExpect(jsonPath("$.data.receivedBy").doesNotExist())
                .andExpect(jsonPath("$.data.receivedByName").doesNotExist());
    }

    @Test
    @DisplayName("입고 창고가 활성 본사 창고가 아니면 409이고 재고가 바뀌지 않았으므로 발주는 CONFIRMED로 되돌아간다")
    void receive_invalidWarehouse() throws Exception {
        doThrow(new BusinessException(ErrorCode.INVALID_RECEIVING_WAREHOUSE))
                .when(inventoryClient).inbound(any(), any(), any(), any(), any());

        mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_RECEIVING_WAREHOUSE"));

        assertThat(savedRow("PO-RCV-0002"))
                .containsEntry("status", "CONFIRMED")
                .containsEntry("received_by", null)
                .containsEntry("received_by_name", null);
    }

    @Test
    @DisplayName("재고 반영 뒤 응답이 유실되어 다른 직원이 다시 입고하면, 처음 입고한 직원의 사번·이름으로 Inventory에 요청하고 입고 처리자도 처음 직원으로 남는다")
    void receive_responseLost_retryByOtherStaff_keepsFirstReceiver() throws Exception {
        doThrow(new BusinessException(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE))
                .doNothing()
                .when(inventoryClient).inbound(any(), any(), any(), any(), any());

        mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isServiceUnavailable());
        long receivingVersion = savedVersion("PO-RCV-0002");

        mockMvc.perform(receive("PO-RCV-0002", receivingVersion).header(HttpHeaders.AUTHORIZATION, otherStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.receivedBy").value("HQ002"))
                .andExpect(jsonPath("$.data.receivedByName").value("박철수"));

        verify(inventoryClient, times(2)).inbound(eq("PO-RCV-0002"), eq("WH-HQ-001"), eq("HQ002"), eq("박철수"), anyList());
        verify(inventoryClient, never()).inbound(anyString(), anyString(), eq("HQ003"), any(), anyList());
        verify(inventoryClient, never()).inbound(anyString(), anyString(), anyString(), eq("최민수"), anyList());
        assertThat(savedRow("PO-RCV-0002"))
                .containsEntry("status", "RECEIVED")
                .containsEntry("received_by", "HQ002")
                .containsEntry("received_by_name", "박철수");
    }

    @Test
    @DisplayName("입고 창고 오류로 확정 상태로 되돌아간 뒤 다른 직원이 입고하면, 그 직원으로 Inventory에 요청하고 입고 처리자가 된다")
    void receive_afterInvalidWarehouse_otherStaffBecomesReceiver() throws Exception {
        doThrow(new BusinessException(ErrorCode.INVALID_RECEIVING_WAREHOUSE))
                .doNothing()
                .when(inventoryClient).inbound(any(), any(), any(), any(), any());

        mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isConflict());
        long confirmedVersion = savedVersion("PO-RCV-0002");

        mockMvc.perform(receive("PO-RCV-0002", confirmedVersion).header(HttpHeaders.AUTHORIZATION, otherStaff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.receivedBy").value("HQ003"))
                .andExpect(jsonPath("$.data.receivedByName").value("최민수"));

        verify(inventoryClient).inbound(eq("PO-RCV-0002"), eq("WH-HQ-001"), eq("HQ003"), eq("최민수"), anyList());
    }

    @Test
    @DisplayName("재고 반영 뒤 응답이 유실되면 입고 처리 중으로 남아 취소가 막히고, 같은 발주번호로 다시 입고하면 재고는 한 번만 늘고 RECEIVED가 된다")
    void receive_responseLost_blocksCancel_retryAppliesOnce() throws Exception {
        Set<String> appliedReferenceNos = ConcurrentHashMap.newKeySet();
        AtomicInteger stockIncreases = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (appliedReferenceNos.add(invocation.getArgument(0))) {
                stockIncreases.incrementAndGet();
            }
            if (calls.incrementAndGet() == 1) {
                throw new BusinessException(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
            }
            return null;
        }).when(inventoryClient).inbound(any(), any(), any(), any(), any());

        mockMvc.perform(receive("PO-RCV-0002", 0))
                .andExpect(status().isServiceUnavailable());
        long receivingVersion = savedVersion("PO-RCV-0002");

        mockMvc.perform(post(URL + "/PO-RCV-0002/cancel")
                        .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("HQ_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version": %d, "reason": "입고 지연"}""".formatted(receivingVersion)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PURCHASE_ORDER_RECEIVING"));
        assertThat(savedRow("PO-RCV-0002")).containsEntry("status", "RECEIVING");

        mockMvc.perform(receive("PO-RCV-0002", receivingVersion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));

        verify(inventoryClient, times(2)).inbound(eq("PO-RCV-0002"), eq("WH-HQ-001"), anyString(), any(), anyList());
        assertThat(stockIncreases).hasValue(1);
        assertThat(savedRow("PO-RCV-0002")).containsEntry("status", "RECEIVED");
    }

    private static String otherStaff() {
        Map<String, Object> claims = TestTokens.claims("HQ_STAFF");
        claims.put("sub", "HQ003");
        claims.put("name", "최민수");
        return "Bearer " + TestTokens.token(claims);
    }

    private MockHttpServletRequestBuilder receive(String poNumber, long version) {
        return post(URL + "/" + poNumber + "/receive")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"version": %d}""".formatted(version));
    }

    private void insertOrder(String poNumber, String status) {
        jdbcTemplate.update("""
                        insert into purchase_orders (po_number, vendor_id, target_warehouse_code, status,
                                                     created_by, created_by_name, created_at,
                                                     expected_arrival, total_amount)
                        values (?, (select id from vendors where code = ?), 'WH-HQ-001', ?,
                                'HQ002', '박철수', ?, ?, ?)
                        """,
                poNumber, VENDOR_CODE, status, LocalDateTime.now(BUSINESS_ZONE), today.plusDays(3), new BigDecimal("5000"));
    }

    private void insertLine(String poNumber, int lineNo, String sku, String name, String unitPrice, int quantity) {
        jdbcTemplate.update("""
                        insert into purchase_order_lines (purchase_order_id, line_no, sku, name_snapshot,
                                                          unit_price_snapshot, quantity)
                        values ((select id from purchase_orders where po_number = ?), ?, ?, ?, ?, ?)
                        """,
                poNumber, lineNo, sku, name, new BigDecimal(unitPrice), quantity);
    }

    private Map<String, Object> savedRow(String poNumber) {
        return jdbcTemplate.queryForMap(
                "select status, received_by, received_by_name, received_at from purchase_orders where po_number = ?", poNumber);
    }

    private long savedVersion(String poNumber) {
        return jdbcTemplate.queryForObject(
                "select version from purchase_orders where po_number = ?", Long.class, poNumber);
    }
}