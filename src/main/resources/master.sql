BEGIN;
SELECT pg_advisory_xact_lock(hashtext('erp-procurement-master'));

-- 이 파일은 고객사가 제공한 실제 데이터만 둔다 (테이블 정의는 schema.sql)

-- 공급사
WITH seed (code, name, contact_person, phone, address, active) AS (
    VALUES
        ('VD-001', '모비스코리아', '김태훈', '02-1234-5678', '서울특별시 강남구 역삼동', TRUE),
        ('VD-002', '만도오토', '이수진', '031-555-1212', '경기도 평택시 청북읍', TRUE),
        ('VD-003', '한라엔진부품', '박정호', '051-777-3300', '부산광역시 사상구', TRUE),
        ('VD-004', '동방전장', '최영미', '053-444-9900', '대구광역시 달서구', TRUE),
        ('VD-005', '코리아타이어', '정민호', '061-222-5500', '전라남도 광양시', TRUE),
        ('VD-006', '동남자동차부품', '한승호', '032-111-2200', '인천광역시 부평구', FALSE)
)
INSERT INTO vendors (code, name, contact_person, phone, address, active)
SELECT seed.* FROM seed
WHERE NOT EXISTS (SELECT 1 FROM vendors existing WHERE existing.code = seed.code)
    ON CONFLICT (code) DO NOTHING;
COMMIT;