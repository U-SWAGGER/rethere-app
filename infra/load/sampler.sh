#!/bin/sh
# 5초마다 DB가 무엇을 기다리는지와 쿼리마다 쓴 시간을 적는다. 서비스의 DB에는 쓰지 않는다
while true; do
  psql -qAt <<'SQL' >> /out/db.jsonl
SELECT json_build_object('t', (extract(epoch FROM clock_timestamp()) * 1000)::bigint,
  'active', count(*) FILTER (WHERE state = 'active'), 'inTransaction', count(*) FILTER (WHERE state LIKE 'idle in%'),
  'lockWaits', count(*) FILTER (WHERE wait_event_type = 'Lock'), 'ioWaits', count(*) FILTER (WHERE wait_event_type = 'IO'),
  'longestLockMs', coalesce(max(extract(epoch FROM clock_timestamp() - query_start) * 1000) FILTER (WHERE wait_event_type = 'Lock'), 0)::int,
  'longestTransactionMs', coalesce(max(extract(epoch FROM clock_timestamp() - xact_start) * 1000), 0)::int,
  'statements', (SELECT json_agg(json_build_array(queryid::text, calls, round(total_exec_time::numeric, 1), round(max_exec_time::numeric, 1)))
     FROM pg_stat_statements WHERE query NOT LIKE '%pg_stat%'))
FROM pg_stat_activity WHERE datname = current_database() AND pid <> pg_backend_pid() AND application_name <> 'psql';
SQL
  sleep 5
done
