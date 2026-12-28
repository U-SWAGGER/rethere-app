-- 확인 아이콘을 촬영 사실에서 장소로 옮긴다. 작품마다가 아니라 장소마다 하나만 붙인다 [결정, 2026-12-28] (docs/04).
-- 데이터 저장소의 export.py --since가 이 파일을 이름으로 찾아 SQLite에도 넣는다. 파일 이름을 바꾸지 않는다. 번호는 바꿔도 된다
ALTER TABLE places ADD COLUMN check_icon VARCHAR(20) NOT NULL DEFAULT '없음';
UPDATE places SET check_icon = '관리자' WHERE id IN (SELECT place_id FROM appearances WHERE check_icon = '관리자');
UPDATE places SET check_icon = '자동' WHERE id IN (SELECT place_id FROM appearances WHERE check_icon = '자동');
ALTER TABLE appearances DROP COLUMN check_icon;
