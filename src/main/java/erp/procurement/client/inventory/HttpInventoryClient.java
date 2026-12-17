package erp.procurement.client.inventory;

import erp.procurement.common.error.BusinessException;
import erp.procurement.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

// Inventory 서비스의 입고 API 호출 (내부 호출이라 사용자 토큰 없이 처리자 사번을 본문으로 보낸다)
// local·test 프로필에서는 NoOpInventoryClient를 쓴다
@Component
@Profile("!local & !test")
public class HttpInventoryClient implements InventoryClient {

    // 연결 3초, 응답 5초를 넘기면 Inventory 장애로 보고 503
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    // Inventory가 입고 창고를 거절할 때 쓰는 에러 코드 (활성 본사 창고가 아님)
    private static final String INVALID_INBOUND_WAREHOUSE = "INVALID_INBOUND_WAREHOUSE";

    private final RestClient restClient;

    public HttpInventoryClient(RestClient.Builder builder, @Value("${inventory.base-url}") String baseUrl) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    // POST /internal/inventory/inbounds (201 처음 반영, 200 이미 처리된 번호 → 둘 다 성공)
    // 입고 창고 오류(400)는 409, 그 밖의 응답(200·201이 아닌 2xx·3xx 포함)·타임아웃·연결 실패는 503
    @Override
    public void inbound(String referenceNo, String warehouseCode, String performedBy, String performedByName,
                        List<InboundItem> items) {
        try {
            restClient.post()
                    .uri("/internal/inventory/inbounds")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new InboundRequest(referenceNo, warehouseCode, performedBy, performedByName, items))
                    .retrieve()
                    .onStatus(status -> !isSuccess(status), (request, response) -> {
                        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (response.getStatusCode().value() == 400 && body.contains(INVALID_INBOUND_WAREHOUSE)) {
                            throw new BusinessException(ErrorCode.INVALID_RECEIVING_WAREHOUSE);
                        }
                        throw new BusinessException(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
                    })
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new BusinessException(ErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
        }
    }

    // Inventory 입고 API가 약속한 성공 응답 (201 처음 반영, 200 이미 처리된 번호)
    private static boolean isSuccess(HttpStatusCode status) {
        return status.value() == 200 || status.value() == 201;
    }

    // Inventory 입고 요청 본문
    record InboundRequest(String referenceNo, String warehouseCode, String performedBy, String performedByName,
                          List<InboundItem> items) {
    }
}