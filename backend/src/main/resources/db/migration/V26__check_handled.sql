-- 관리자가 처리한 확인 기록인지. applied만으로는 "그대로 두기"를 누른 것과 아직 안 본 것이 구분되지 않는다 (docs/04).
-- "그대로예요"는 관리자가 보지 않으므로 늘 false다
ALTER TABLE status_checks ADD COLUMN handled BOOLEAN NOT NULL DEFAULT false;
