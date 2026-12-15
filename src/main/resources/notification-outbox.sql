-- 배포 슬롯 두 곳이 동시에 시작해도 테이블을 한 번만 준비한다.
SELECT pg_advisory_xact_lock(hashtext('erp-procurement-notification-outbox'));

CREATE TABLE IF NOT EXISTS po_confirmation_outbox (
    po_number VARCHAR(60) PRIMARY KEY,
    recipient VARCHAR(40) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    state TEXT NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING', 'SENDING', 'SENT', 'FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    last_error TEXT,
    sent_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS po_confirmation_outbox_due
    ON po_confirmation_outbox (next_attempt_at, po_number)
    WHERE state IN ('PENDING', 'SENDING');
