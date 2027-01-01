// 끝난 뒤 Prometheus에서 단계마다 그 단계의 시간만 잘라 읽는다: START=... node collect.mjs <mode>
// 대시보드의 계산(rethere:...:5m)은 5분을 함께 보아서 앞 단계가 섞인다. 그래서 쓰지 않는다
import { writeFileSync } from 'node:fs';
import { plan } from './plan.js';

const p = plan(process.argv[2]);
const START = Number(process.env.START) / 1000;
const ask = async (query, time) => {
  const res = await fetch(`http://prometheus:9090/api/v1/query?${new URLSearchParams({ query, time })}`);
  const body = await res.json();
  if (body.status !== 'success') throw new Error(`${query}: ${body.error}`);
  return body.data.result;
};
const one = async (query, time) => {
  const value = Number((await ask(query, time))[0]?.value[1]);
  return Number.isFinite(value) ? value : null;
};

const stages = {};
for (const s of p.stages) {
  const at = START + s.to;
  const d = `${s.seconds}s`;
  const each = `[${d}:15s]`;
  stages[s.name] = Object.fromEntries(await Promise.all(Object.entries({
    // 백엔드가 쓴 CPU. 1이면 CPU 2개를 모두 쓴 것이다. process_cpu_usage는 PC의 CPU 전체에 견준 값이라 쓰지 않는다
    cpuAvg: `rate(process_cpu_time_ns_total[${d}]) / 1e9 / 2`,
    cpuMax: `max_over_time((rate(process_cpu_time_ns_total[30s]) / 1e9 / 2)${each})`,
    heapMaxBytes: `max_over_time(sum(jvm_memory_used_bytes{area="heap"})${each})`,
    gcSeconds: `sum(increase(jvm_gc_pause_seconds_sum[${d}]))`,
    gcCount: `sum(increase(jvm_gc_pause_seconds_count[${d}]))`,
    gcMaxSeconds: `max(max_over_time(jvm_gc_pause_seconds_max[${d}]))`,
    dbActiveMax: `max_over_time(sum(hikaricp_connections_active)${each})`,
    dbPendingMax: `max_over_time(sum(hikaricp_connections_pending)${each})`,
    dbAcquireAvgMs: `1000 * sum(increase(hikaricp_connections_acquire_seconds_sum[${d}])) / sum(increase(hikaricp_connections_acquire_seconds_count[${d}]))`,
    dbAcquireMaxMs: `1000 * max(max_over_time(hikaricp_connections_acquire_seconds_max[${d}]))`,
    dbUseAvgMs: `1000 * sum(increase(hikaricp_connections_usage_seconds_sum[${d}])) / sum(increase(hikaricp_connections_usage_seconds_count[${d}]))`,
    dbTimeouts: `sum(increase(hikaricp_connections_timeout_total[${d}]))`,
    tomcatBusyMax: `max_over_time(sum(tomcat_threads_busy_threads{name=~".*8080.*"})${each})`,
    liveMax: `max_over_time(sum(rethere_trip_events_connections)${each})`,
  }).map(async ([name, query]) => [name, await one(query, at)])));
}
// 실시간 연결만 본 시간. 한꺼번에 고칠 때 DB 연결을 얼마나 기다렸는지
const now = Date.now() / 1000;
const after = `${Math.floor(now - START - p.seconds)}s`;
const alone = {
  dbAcquireMaxMs: await one(`1000 * max(max_over_time(hikaricp_connections_acquire_seconds_max[${after}]))`, now),
  dbPendingMax: await one(`max(max_over_time(hikaricp_connections_pending[${after}]))`, now),
  dbTimeouts: await one(`sum(increase(hikaricp_connections_timeout_total[${after}]))`, now),
};
const info = {
  cpus: await one('system_cpu_count', START + p.seconds),
  dbPool: await one('sum(hikaricp_connections_max)', START + p.seconds),
  tomcatThreads: await one('sum(tomcat_threads_config_max_threads{name=~".*8080.*"})', START + p.seconds),
  heapMaxBytes: await one('sum(jvm_memory_max_bytes{area="heap"} > 0)', START + p.seconds),
};
writeFileSync('/out/prometheus.json', JSON.stringify({ stages, alone, info }));
