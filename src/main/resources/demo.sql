BEGIN;
SELECT pg_advisory_xact_lock(hashtext('erp-procurement-demo'));

-- 구매 발주 데모 시드 (안내북 부록: 발주 5건 + 품목 12건, 화면 시연용 취소 1건 추가)
-- 날짜는 처음 넣는 날 기준 상대값. 이미 있는 발주번호는 건너뛰고, 새로 넣은 발주에만 품목을 넣는다
WITH po_seed (po_number, vendor_code, target_warehouse_code, status,
              created_by, created_by_name, created_days_ago,
              confirmed_by, confirmed_days_ago, expected_in_days,
              received_by, received_days_ago,
              cancelled_by, cancelled_days_ago, cancel_reason, note) AS (
    VALUES
        ('PO-2026-0001', 'VD-001', 'WH-HQ-001', 'RECEIVED',  'HQ002', '박철수', 40, 'HQ002', 38, -30, 'HQ002', 29, NULL,    NULL::int, NULL,                '필터류 정기 발주'),
        ('PO-2026-0002', 'VD-005', 'WH-HQ-002', 'RECEIVED',  'HQ002', '박철수', 25, 'HQ001', 24, -15, 'HQ002', 14, NULL,    NULL,      NULL,                '동절기 타이어 보충'),
        ('PO-2026-0003', 'VD-002', 'WH-HQ-001', 'CONFIRMED', 'HQ002', '박철수', 14, 'HQ001', 12,  -3, NULL,    NULL, NULL,    NULL,      NULL,                '재고 소진 브레이크 부품 보충'),
        ('PO-2026-0004', 'VD-004', 'WH-HQ-001', 'CONFIRMED', 'HQ002', '박철수',  5, 'HQ002',  4,   2, NULL,    NULL, NULL,    NULL,      NULL,                '전장 부품 정기 발주'),
        ('PO-2026-0005', 'VD-003', 'WH-HQ-003', 'DRAFT',     'HQ002', '박철수',  1, NULL,  NULL,  10, NULL,    NULL, NULL,    NULL,      NULL,                '점화 부품 발주 초안'),
        ('PO-2026-0006', 'VD-001', 'WH-HQ-002', 'CANCELLED', 'HQ001', '김영희', 10, NULL,  NULL,   5, NULL,    NULL, 'HQ001', 9,         '수요 재검토로 취소', '수요 재검토로 취소')
),
line_seed (po_number, line_no, sku, name_snapshot, unit_price_snapshot, quantity, received_quantity) AS (
    VALUES
        ('PO-2026-0001', 1, 'OIL-FLT-001',    '오일필터',              3200.00, 200, 200),
        ('PO-2026-0001', 2, 'AIR-FLT-002',    '에어필터',              4500.00, 100, 100),
        ('PO-2026-0001', 3, 'CAB-FLT-003',    '캐빈필터',              8000.00,  80,  80),
        ('PO-2026-0002', 1, 'TIR-205-55-16',  '타이어 205/55 R16',    95000.00,  40,  40),
        ('PO-2026-0002', 2, 'TIR-225-45-17',  '타이어 225/45 R17',   135000.00,  20,  20),
        ('PO-2026-0003', 1, 'BRK-PAD-FR-001', '브레이크 패드 (전륜)',  38500.00,  60,   0),
        ('PO-2026-0003', 2, 'BRK-PAD-RR-001', '브레이크 패드 (후륜)',  35000.00,  40,   0),
        ('PO-2026-0003', 3, 'BRK-DSC-FR-001', '브레이크 디스크 (전륜)', 68000.00,  20,   0),
        ('PO-2026-0004', 1, 'BAT-12V-60',     '배터리 12V 60Ah',      95000.00,  30,   0),
        ('PO-2026-0004', 2, 'O2-SNS-UP-01',   '산소센서 (상류)',       68000.00,  20,   0),
        ('PO-2026-0005', 1, 'SPK-PLG-IRD-04', '스파크플러그 이리듐 4P', 28000.00,  40,   0),
        ('PO-2026-0005', 2, 'IGN-COIL-V6-01', '점화코일 V6 엔진용',    45000.00,  15,   0),
        ('PO-2026-0006', 1, 'WSH-FLU-2L',     '워셔액 2L',             4500.00, 100,   0),
        ('PO-2026-0006', 2, 'WPR-BLD-24',     '와이퍼 블레이드 24인치', 12000.00,  50,   0)
),
-- 발주 총액 = 품목별 단가 × 수량의 합
totals AS (
    SELECT po_number, SUM(unit_price_snapshot * quantity) AS total_amount
    FROM line_seed
    GROUP BY po_number
),
-- 발주를 넣고, 실제로 새로 들어간 발주의 id만 돌려받는다
inserted AS (
    INSERT INTO purchase_orders (po_number, vendor_id, target_warehouse_code, status,
                                 created_by, created_by_name, created_at,
                                 confirmed_by, confirmed_at, ordered_at, expected_arrival,
                                 received_by, received_at,
                                 cancelled_by, cancelled_at, cancel_reason, total_amount, note)
    SELECT p.po_number, v.id, p.target_warehouse_code, p.status,
           p.created_by, p.created_by_name, (CURRENT_DATE - p.created_days_ago) + TIME '09:30',
           p.confirmed_by,
           (CURRENT_DATE - p.confirmed_days_ago) + TIME '14:00',
           (CURRENT_DATE - p.confirmed_days_ago) + TIME '14:00',
           CURRENT_DATE + p.expected_in_days,
           p.received_by, (CURRENT_DATE - p.received_days_ago) + TIME '11:00',
           p.cancelled_by, (CURRENT_DATE - p.cancelled_days_ago) + TIME '16:00', p.cancel_reason,
           t.total_amount, p.note
    FROM po_seed p, vendors v, totals t
    WHERE v.code = p.vendor_code
      AND t.po_number = p.po_number
    ON CONFLICT (po_number) DO NOTHING
    RETURNING id, po_number
)
INSERT INTO purchase_order_lines (purchase_order_id, line_no, sku, name_snapshot,
                                  unit_price_snapshot, quantity, received_quantity)
SELECT i.id, l.line_no, l.sku, l.name_snapshot, l.unit_price_snapshot, l.quantity, l.received_quantity
FROM inserted i, line_seed l
WHERE l.po_number = i.po_number;

-- 취소자·취소 사유 컬럼이 생기기 전에 데모 데이터를 넣은 DB: 비어 있을 때만 채운다
UPDATE purchase_orders
SET cancelled_by = 'HQ001', cancel_reason = '수요 재검토로 취소'
WHERE po_number = 'PO-2026-0006'
  AND status = 'CANCELLED'
  AND cancel_reason IS NULL;

-- 데모 발주의 확정자·입고 처리자·취소자 이름: 비어 있을 때만 사번에 맞는 데모 사용자 이름으로 채운다
-- (이름 컬럼이 생기기 전에 데모 데이터를 넣은 DB도 함께 채운다)
WITH demo_user (employee_number, name) AS (
    VALUES ('HQ001', '김영희'), ('HQ002', '박철수')
)
UPDATE purchase_orders po
SET confirmed_by_name = COALESCE(po.confirmed_by_name,
        (SELECT u.name FROM demo_user u WHERE u.employee_number = po.confirmed_by)),
    received_by_name = COALESCE(po.received_by_name,
        (SELECT u.name FROM demo_user u WHERE u.employee_number = po.received_by)),
    cancelled_by_name = COALESCE(po.cancelled_by_name,
        (SELECT u.name FROM demo_user u WHERE u.employee_number = po.cancelled_by))
WHERE po.po_number IN ('PO-2026-0001', 'PO-2026-0002', 'PO-2026-0003',
                       'PO-2026-0004', 'PO-2026-0005', 'PO-2026-0006');
COMMIT;