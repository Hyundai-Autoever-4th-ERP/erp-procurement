-- psql -v ON_ERROR_STOP=1 -f scripts/test-notification-outbox.sql
BEGIN;
DO $$
DECLARE
    order_no TEXT := 'PO-' || gen_random_uuid();
    supplier BIGINT;
BEGIN
    INSERT INTO vendors (code, name, active) VALUES (order_no, 'test', true) RETURNING id INTO supplier;
    INSERT INTO purchase_orders (po_number, vendor_id, target_warehouse_code, status, created_by, created_at, total_amount)
    VALUES (order_no, supplier, 'HQ', 'DRAFT', 'buyer', now(), 0);
    UPDATE purchase_orders SET status = 'CONFIRMED', confirmed_at = '2026-01-01 09:00:00'
    WHERE po_number = order_no;
    UPDATE purchase_orders SET status = 'RECEIVING' WHERE po_number = order_no;
    UPDATE purchase_orders SET status = 'CONFIRMED' WHERE po_number = order_no;
    ASSERT (SELECT count(*) FROM notification_outbox WHERE source_id = order_no) = 1;
    ASSERT EXISTS (SELECT FROM notification_outbox WHERE event_id = 'PO_CONFIRMED:' || order_no
                   AND recipient = 'buyer' AND occurred_at = '2026-01-01 00:00:00+00');
    UPDATE purchase_orders SET status = 'RECEIVING' WHERE po_number = order_no;
    UPDATE purchase_orders SET status = 'RECEIVED', received_at = now() WHERE po_number = order_no;
    ASSERT EXISTS (SELECT FROM notification_outbox WHERE event_id = 'PO_RECEIVED:' || order_no
                   AND recipient IS NULL);
END $$;
ROLLBACK;
