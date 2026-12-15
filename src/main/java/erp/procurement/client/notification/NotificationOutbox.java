package erp.procurement.client.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;

@RequiredArgsConstructor
public class NotificationOutbox {

    private final JdbcTemplate jdbc;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String poNumber, String recipient, OffsetDateTime occurredAt) {
        jdbc.update("""
                INSERT INTO po_confirmation_outbox (po_number, recipient, occurred_at)
                VALUES (?, ?, ?)
                """, poNumber, recipient, occurredAt);
    }

    // 한 문장으로 한 건만 선점한다. HTTP 호출 중에는 DB 연결이나 잠금을 보유하지 않는다.
    // 슬롯이 종료되면 다른 슬롯이 30초 뒤 같은 이벤트를 재전송할 수 있다.
    Optional<Claim> claim() {
        return jdbc.query("""
                UPDATE po_confirmation_outbox SET state = 'SENDING', attempts = attempts + 1,
                       next_attempt_at = CURRENT_TIMESTAMP + INTERVAL '30 seconds'
                WHERE po_number = (
                    SELECT po_number FROM po_confirmation_outbox
                    WHERE state IN ('PENDING', 'SENDING') AND next_attempt_at <= CURRENT_TIMESTAMP
                    ORDER BY next_attempt_at, po_number LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                RETURNING po_number, recipient, occurred_at, attempts
                """, (row, index) -> {
            String number = row.getString("po_number");
            Event event = new Event("PO_CONFIRMED:" + number, "PO_CONFIRMED", row.getString("recipient"),
                    "PO", number, row.getObject("occurred_at", OffsetDateTime.class));
            return new Claim(event, row.getInt("attempts"));
        }).stream().findFirst();
    }

    // 이전 슬롯의 늦은 응답은 새 시도의 결과를 바꾸지 못한다.
    void sent(Claim claim) {
        jdbc.update("""
                UPDATE po_confirmation_outbox SET state = 'SENT', sent_at = CURRENT_TIMESTAMP,
                       next_attempt_at = NULL, last_error = NULL
                WHERE po_number = ? AND state = 'SENDING' AND attempts = ?
                """, claim.event().sourceId(), claim.attempt());
    }

    void failed(Claim claim, String reason, boolean permanent) {
        int delaySeconds = Math.min(900, 5 << Math.min(claim.attempt() - 1, 8));
        jdbc.update("""
                UPDATE po_confirmation_outbox SET state = ?, last_error = ?,
                       next_attempt_at = CASE WHEN ? THEN NULL ELSE CURRENT_TIMESTAMP + ? * INTERVAL '1 second' END
                WHERE po_number = ? AND state = 'SENDING' AND attempts = ?
                """, permanent ? "FAILED" : "PENDING", reason, permanent, delaySeconds,
                claim.event().sourceId(), claim.attempt());
    }

    record Claim(Event event, int attempt) {}
    record Event(String eventId, String type, String recipientEmployeeNumber,
                 String sourceType, String sourceId, OffsetDateTime occurredAt) {}
}
