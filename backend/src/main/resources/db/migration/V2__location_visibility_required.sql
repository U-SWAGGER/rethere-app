-- 위치 공개 정도를 빠뜨린 장소는 들어가지 않게 한다.
-- V1의 기본값은 EXACT라서, 이 칸이 없는 데이터를 넣으면 위치를 숨길 곳까지 공개로 적힌다.
ALTER TABLE places ALTER COLUMN location_visibility DROP DEFAULT;
