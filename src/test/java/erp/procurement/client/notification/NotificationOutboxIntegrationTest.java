package erp.procurement.client.notification;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import erp.procurement.purchaseorder.PurchaseOrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"notification.outbox.enabled=true", "notification.publisher-token="})
@Transactional
class NotificationOutboxIntegrationTest {

    private static final String PO_NUMBER = "PO-OUTBOX-0001";
    private static final String RECEIPT = """
            {"success":true,"data":{"accepted":true,"eventId":"PO_CONFIRMED:PO-OUTBOX-0001"},"error":null}
            """;

    @Autowired
    PurchaseOrderService orders;

    @Autowired
    NotificationOutbox outbox;

    @Autowired
    NotificationDispatcher paused;

    @Autowired
    JdbcTemplate jdbc;

    HttpServer server;
    NotificationDispatcher worker;
    List<String> bodies = new CopyOnWriteArrayList<>();
    volatile int status = 202;
    volatile String response = RECEIPT;

    @BeforeEach
    void setUp() throws IOException {
        // 테스트 트랜잭션에서만 보이는 테이블에 격리해 다른 발주를 선점하지 않는다.
        jdbc.execute("""
                CREATE TEMP TABLE po_confirmation_outbox
                (LIKE public.po_confirmation_outbox INCLUDING ALL) ON COMMIT DROP
                """);
        insertDraft(PO_NUMBER);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/notifications/events", exchange -> {
            if (!"POST".equals(exchange.getRequestMethod()) ||
                    !"Bearer publisher".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(403, -1);
            } else {
                bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        worker = new NotificationDispatcher(outbox, RestClient.builder(),
                "http://127.0.0.1:" + server.getAddress().getPort(), "publisher");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    @DisplayName("확정은 작성자 이벤트만 저장하고 발신 토큰이 없으면 선점하지 않는다")
    void confirmThenPublish() {
        var order = orders.confirmPurchaseOrder(PO_NUMBER, 0L, "HQ001");
        paused.dispatch();
        assertThat(state()).isEqualTo("PENDING:0");
        assertThat(bodies).isEmpty();

        worker.dispatch();
        worker.dispatch();
        assertThat(state()).isEqualTo("SENT:1");
        assertThat(bodies).hasSize(1);
        String body = bodies.getFirst();
        assertThat((String) JsonPath.read(body, "$.recipientEmployeeNumber")).isEqualTo("HQ002");
        assertThat((String) JsonPath.read(body, "$.eventId")).isEqualTo("PO_CONFIRMED:" + PO_NUMBER);
        assertThat((String) JsonPath.read(body, "$.type")).isEqualTo("PO_CONFIRMED");
        assertThat((String) JsonPath.read(body, "$.sourceType")).isEqualTo("PO");
        assertThat((String) JsonPath.read(body, "$.sourceId")).isEqualTo(PO_NUMBER);
        OffsetDateTime occurredAt = OffsetDateTime.parse(JsonPath.read(body, "$.occurredAt"));
        assertThat(occurredAt.toInstant()).isEqualTo(order.confirmedAt().atZone(ZoneId.of("Asia/Seoul")).toInstant());
        assertThat(occurredAt.getNano() % 1000).isZero();
    }

    @Test
    @DisplayName("확정이 롤백되면 알림도 사라지고 다른 연결에는 커밋 전 이벤트가 보이지 않는다")
    void rollbackRemovesBoth(@Autowired PlatformTransactionManager manager) {
        var transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        String number = "PO-OUTBOX-ROLLBACK";
        String events = "SELECT count(*) FROM po_confirmation_outbox WHERE po_number = ?";
        transaction.executeWithoutResult(outer -> {
            insertDraft(number);
            orders.confirmPurchaseOrder(number, 0L, "HQ001");
            assertThat(jdbc.queryForObject(events, Integer.class, number)).isEqualTo(1);
            transaction.executeWithoutResult(reader ->
                    assertThat(jdbc.queryForObject(events, Integer.class, number)).isZero());
            outer.setRollbackOnly();
        });
        transaction.executeWithoutResult(reader -> {
            assertThat(jdbc.queryForObject(events, Integer.class, number)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM purchase_orders WHERE po_number = ?",
                    Integer.class, number)).isZero();
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 429, 503})
    @DisplayName("토큰 만료나 일시 장애 시 대기한 뒤 발생 시각까지 같은 내용으로 전송한다")
    void retriesSameEvent(int code) {
        orders.confirmPurchaseOrder(PO_NUMBER, 0L, "HQ001");
        status = code;
        worker.dispatch();
        assertThat(state()).isEqualTo("PENDING:1");
        assertThat(lastError()).isEqualTo("HTTP_" + code);
        assertThat(outbox.claim()).isEmpty();

        status = 202;
        expireClaim();
        worker.dispatch();
        assertThat(state()).isEqualTo("SENT:2");
        assertThat(lastError()).isNull();
        assertThat(bodies).hasSize(2);
        assertThat(bodies.getLast()).isEqualTo(bodies.getFirst());
    }

    @Test
    @DisplayName("202여도 다른 이벤트의 접수증은 성공으로 기록하지 않는다")
    void rejectsMismatchedReceipt() {
        orders.confirmPurchaseOrder(PO_NUMBER, 0L, "HQ001");
        response = RECEIPT.replace(PO_NUMBER, "PO-OTHER");
        worker.dispatch();
        assertThat(state()).isEqualTo("PENDING:1");
        assertThat(lastError()).isEqualTo("INVALID_RECEIPT");
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 409, 422})
    @DisplayName("입력 오류 및 동일 이벤트 키 충돌은 자동 재시도하지 않는다")
    void stopsAfterPermanentFailure(int code) {
        orders.confirmPurchaseOrder(PO_NUMBER, 0L, "HQ001");
        status = code;
        worker.dispatch();
        assertThat(state()).isEqualTo("FAILED:1");
        assertThat(lastError()).isEqualTo("HTTP_" + code);
        assertThat(outbox.claim()).isEmpty();
    }

    @Test
    @DisplayName("두 슬롯이 같은 발주를 동시에 선점하지 않고 만료된 시도는 새 시도를 되돌리지 못한다")
    void lateResponseDoesNotOverrideNextAttempt() {
        orders.confirmPurchaseOrder(PO_NUMBER, 0L, "HQ001");
        var first = outbox.claim().orElseThrow();
        assertThat(outbox.claim()).isEmpty();
        expireClaim();
        var second = outbox.claim().orElseThrow();
        assertThat(second.event()).isEqualTo(first.event());
        outbox.failed(first, "HTTP_503", false);
        outbox.sent(first);
        assertThat(state()).isEqualTo("SENDING:2");
        outbox.sent(second);
        assertThat(state()).isEqualTo("SENT:2");
    }

    private void insertDraft(String number) {
        jdbc.update("""
                INSERT INTO purchase_orders (po_number, vendor_id, target_warehouse_code, status,
                                             created_by, created_at, total_amount)
                VALUES (?, (SELECT id FROM vendors WHERE code = 'VD-001'), 'WH-HQ-001', 'DRAFT',
                        'HQ002', CURRENT_TIMESTAMP, 0)
                """, number);
    }

    private void expireClaim() {
        jdbc.update("UPDATE po_confirmation_outbox SET next_attempt_at = CURRENT_TIMESTAMP WHERE po_number = ?",
                PO_NUMBER);
    }

    private String state() {
        return jdbc.queryForObject("SELECT state || ':' || attempts FROM po_confirmation_outbox", String.class);
    }

    private String lastError() {
        return jdbc.queryForObject("SELECT last_error FROM po_confirmation_outbox", String.class);
    }
}
