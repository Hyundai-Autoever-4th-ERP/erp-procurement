package erp.procurement.client.inventory;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpInventoryClientTest {

    HttpServer server;
    HttpInventoryClient inventoryClient;
    AtomicReference<String> receivedMethod = new AtomicReference<>();
    AtomicReference<String> receivedContentType = new AtomicReference<>();
    AtomicReference<String> receivedBody = new AtomicReference<>();
    AtomicInteger responseStatus = new AtomicInteger(201);
    AtomicReference<String> responseBody = new AtomicReference<>("""
            {"success": true, "data": {}, "error": null}
            """);

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/inventory/inbounds", exchange -> {
            receivedMethod.set(exchange.getRequestMethod());
            receivedContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        inventoryClient = new HttpInventoryClient(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    @DisplayName("발주번호를 입고 번호로, 입고 창고·처리자 사번과 이름·품목별 수량을 JSON으로 보낸다")
    void inbound() {
        inventoryClient.inbound("PO-2026-0001", "WH-HQ-001", "HQ002", "박철수",
                List.of(new InboundItem("OIL-FLT-001", 3), new InboundItem("AIR-FLT-002", 1)));

        assertThat(receivedMethod.get()).isEqualTo("POST");
        assertThat(receivedContentType.get()).startsWith("application/json");
        String body = receivedBody.get();
        assertThat((String) JsonPath.read(body, "$.referenceNo")).isEqualTo("PO-2026-0001");
        assertThat((String) JsonPath.read(body, "$.warehouseCode")).isEqualTo("WH-HQ-001");
        assertThat((String) JsonPath.read(body, "$.performedBy")).isEqualTo("HQ002");
        assertThat((String) JsonPath.read(body, "$.performedByName")).isEqualTo("박철수");
        assertThat((List<String>) JsonPath.read(body, "$.items[*].sku")).containsExactly("OIL-FLT-001", "AIR-FLT-002");
        assertThat((List<Integer>) JsonPath.read(body, "$.items[*].quantity")).containsExactly(3, 1);
    }

    @ParameterizedTest
    @ValueSource(ints = {200, 201})
    @DisplayName("Inventory가 201(처음 반영)이든 200(이미 처리된 번호)이든 성공으로 본다")
    void success(int status) {
        responseStatus.set(status);

        assertThatCode(() -> inventoryClient.inbound("PO-2026-0001", "WH-HQ-001", "HQ002", "박철수",
                List.of(new InboundItem("OIL-FLT-001", 3)))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("입고 창고가 활성 본사 창고가 아니라는 400이면 INVALID_RECEIVING_WAREHOUSE로 바꾼다")
    void invalidWarehouse() {
        responseStatus.set(400);
        responseBody.set("""
                {"success": false, "data": null, "error": {"code": "INVALID_INBOUND_WAREHOUSE", "message": "입고 창고는 활성 상태의 본사 창고여야 합니다."}}
                """);

        assertError(ErrorCode.INVALID_RECEIVING_WAREHOUSE);
    }

    @Test
    @DisplayName("그 밖의 400이면 INVENTORY_SERVICE_UNAVAILABLE로 바꾼다")
    void otherBadRequest() {
        responseStatus.set(400);
        responseBody.set("""
                {"success": false, "data": null, "error": {"code": "INVALID_INPUT_VALUE", "message": "요청 값이 올바르지 않습니다."}}
                """);

        assertError(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("같은 번호에 다른 내용이라는 409면 INVENTORY_SERVICE_UNAVAILABLE로 바꾼다")
    void referenceNoConflict() {
        responseStatus.set(409);
        responseBody.set("""
                {"success": false, "data": null, "error": {"code": "REFERENCE_NO_CONFLICT", "message": "이미 다른 내용으로 처리된 번호입니다."}}
                """);

        assertError(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("Inventory가 500이면 INVENTORY_SERVICE_UNAVAILABLE로 바꾼다")
    void serverError() {
        responseStatus.set(500);
        responseBody.set("");

        assertError(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
    }

    @ParameterizedTest
    @ValueSource(ints = {202, 302})
    @DisplayName("Inventory가 약속한 200·201이 아닌 응답(처리 대기, 리다이렉트)이면 INVENTORY_SERVICE_UNAVAILABLE로 바꾼다")
    void unexpectedStatus(int status) {
        responseStatus.set(status);

        assertError(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("Inventory에 연결할 수 없으면 INVENTORY_SERVICE_UNAVAILABLE로 바꾼다")
    void connectionRefused() {
        server.stop(0);

        assertError(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
    }

    private void assertError(ErrorCode errorCode) {
        assertThatThrownBy(() -> inventoryClient.inbound("PO-2026-0001", "WH-HQ-001", "HQ002", "박철수",
                List.of(new InboundItem("OIL-FLT-001", 3))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(errorCode);
    }
}