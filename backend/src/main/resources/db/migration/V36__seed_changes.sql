-- Re:There 초기 데이터 (data-v4에서 달라진 것, rethere-app용)
-- rethere-dataset의 pipeline/export.py가 만들었다. 직접 고치지 않는다.

UPDATE places SET latitude = 37.8798741 WHERE id = 2 AND latitude IS NOT DISTINCT FROM '37.8691601' AND location_visibility = 'EXACT';

UPDATE places SET longitude = 128.8341891 WHERE id = 2 AND longitude IS NOT DISTINCT FROM '128.8365243' AND location_visibility = 'EXACT';
