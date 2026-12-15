package erp.procurement.client.notification;

import erp.procurement.client.notification.NotificationOutbox.Claim;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.BooleanNode;

import java.net.http.HttpClient;
import java.time.Duration;

@Slf4j
class NotificationDispatcher {

    private final NotificationOutbox outbox;
    private final RestClient client;
    private final String token;

    NotificationDispatcher(NotificationOutbox outbox, RestClient.Builder builder, String baseUrl, String token) {
        this.outbox = outbox;
        this.token = token;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = builder.baseUrl(baseUrl).requestFactory(factory).build();
        if (token.isBlank()) {
            log.warn("Notification outbox paused: publisher token missing");
        }
    }

    @Scheduled(fixedDelayString = "${notification.outbox.poll-delay-ms:5000}")
    void dispatch() {
        if (token.isBlank()) {
            return;
        }
        for (int sent = 0; sent < 20; sent++) {
            var next = outbox.claim();
            if (next.isEmpty()) {
                return;
            }
            if (!send(next.get())) {
                // 공통 장애나 만료된 토큰으로 대기 중인 모든 이벤트를 연달아 호출하지 않는다.
                return;
            }
        }
    }

    private boolean send(Claim claim) {
        try {
            var response = client.post().uri("/internal/notifications/events")
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(claim.event())
                    .retrieve()
                    .toEntity(JsonNode.class);
            JsonNode body = response.getBody();
            if (response.getStatusCode().value() != 202 || body == null
                    || !BooleanNode.TRUE.equals(body.path("success")) || !body.path("error").isNull()
                    || !BooleanNode.TRUE.equals(body.at("/data/accepted"))
                    || !claim.event().eventId().equals(body.at("/data/eventId").asString(""))) {
                return failed(claim, "INVALID_RECEIPT", false);
            }
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            return failed(claim, "HTTP_" + status, status == 400 || status == 409 || status == 422);
        } catch (RestClientException failure) {
            return failed(claim, "DELIVERY_ERROR", false);
        }
        outbox.sent(claim);
        return true;
    }

    private boolean failed(Claim claim, String reason, boolean permanent) {
        outbox.failed(claim, reason, permanent);
        log.warn("Notification delivery failed event={} attempt={} reason={} retry={}",
                claim.event().eventId(), claim.attempt(), reason, !permanent);
        return permanent;
    }
}
