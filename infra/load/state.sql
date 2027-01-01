-- 시험 앞뒤의 데이터. 작품과 장소는 한 글자도 바뀌지 않아야 하고, 나머지는 고친 만큼만 바뀌어야 한다
SELECT json_build_object(
  'works', (SELECT count(*) FROM works), 'places', (SELECT count(*) FROM places), 'users', (SELECT count(*) FROM users),
  'trips', (SELECT count(*) FROM trips), 'members', (SELECT count(*) FROM trip_members), 'tripPlaces', (SELECT count(*) FROM trip_places),
  'notifications', (SELECT count(*) FROM notifications), 'tripEdited', (SELECT count(*) FROM notifications WHERE type = 'TRIP_EDITED'),
  'reviews', (SELECT count(*) FROM reviews), 'parkingLots', (SELECT count(*) FROM parking_lots),
  'databaseBytes', pg_database_size(current_database()),
  'seed', (SELECT md5(string_agg(x, '|' ORDER BY x)) FROM (SELECT 'w' || w::text x FROM works w UNION ALL SELECT 'p' || p::text FROM places p
     UNION ALL SELECT 'a' || a::text FROM appearances a UNION ALL SELECT 's' || s::text FROM scenes s) all_rows),
  'samePosition', (SELECT count(*) FROM (SELECT 1 FROM trip_places GROUP BY trip_id, day, position HAVING count(*) > 1) d),
  'deadlocks', (SELECT deadlocks FROM pg_stat_database WHERE datname = current_database()),
  'rollbacks', (SELECT xact_rollback FROM pg_stat_database WHERE datname = current_database()));
