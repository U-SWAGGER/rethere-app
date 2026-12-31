-- 확인 아이콘을 공식, 비공식, 미분류로 나눈다 [결정, 2026-12-30] (#228, docs/04 규칙 3). 칸의 값은 그대로 두고 뜻을 정한다.
-- 자동 = 공식, 관리자 = 비공식(관리자 인증), 없음 = 미분류. 전에는 관리자가 붙인 것도 공식 자료가 있는 곳뿐이었다.
-- 공식 자료가 1건 이상 있으면 2022 데이터에 있는지와 상관없이 모두 공식이다
UPDATE places SET check_icon = '자동' WHERE check_icon <> '자동' AND id IN (
  SELECT a.place_id FROM appearances a JOIN sources o ON o.appearance_id = a.id
  WHERE a.visibility <> '숨김' AND o.is_official);
