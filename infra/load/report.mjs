// 잰 것을 사람이 읽을 report.md와 다시 견줄 result.json으로 만든다
//   node report.mjs run <폴더>   한 번 잰 것 → result.json
//   node report.mjs all <폴더>   run-1, run-2... → result.json, report.md
//   node report.mjs compare <앞의 result.json> <뒤의 result.json>   두 결과를 견준다
import { existsSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { delays, judge, percentile, received, spread } from './lib.mjs';
import { LIMITS, plan } from './plan.js';

const [what, dir, other] = process.argv.slice(2);
const read = (name) => readFileSync(`${dir}/${name}`, 'utf8');
const json = (name) => JSON.parse(read(name));
const lines = (name) => read(name).split(/\r?\n/).filter(Boolean);
// 한없이 큰 수는 JSON에 적을 수 없다
const save = (name, value) => writeFileSync(`${dir}/${name}`, JSON.stringify(value, (k, v) => (v === Infinity ? 'Infinity' : v), 2) + '\n');
const load = (path) => JSON.parse(readFileSync(path, 'utf8'), (k, v) => (v === 'Infinity' ? Infinity : v));

/** 나중에 쓸 여행과 회원의 수는 prepared.json 대신 연결 기록에서 안다 */
function oneRun() {
  const env = Object.fromEntries(lines('env.txt').map((l) => [l.split(' ')[0], l.slice(l.indexOf(' ') + 1)]));
  const p = plan(env.mode);
  const START = Number(read('start.txt'));
  const metrics = json('k6.json').metrics;
  const of = (name) => metrics[name]?.values;
  const log = lines('edits.log').map((l) => JSON.parse(l));
  const edits = log.filter((l) => l.edit);
  const mix = json('live-mix.json');
  const alone = json('live-alone.json');
  const prom = json('prometheus.json');

  // 알림: 연결마다 수정과 맞춘다
  const pairs = [];
  let late = 0;
  let extra = 0;
  for (const c of mix.connections) {
    const result = received(c, edits);
    late += result.late;
    extra += result.extra;
    pairs.push(...result.matched);
  }
  const sameTrip = mix.connections.filter((c) => c.role === 'watch').reduce((n, c) => n.set(c.tripId, (n.get(c.tripId) ?? 0) + 1), new Map());

  const containers = lines('containers.txt').map((l) => l.match(/^(\d+) rethere-load-(\S+?)(?:-1|-run-\S+) ([\d.]+)% ([\d.]+)(\w+)/)).filter(Boolean)
    .map(([, t, name, cpu, size, unit]) => ({ t: Number(t), name, cpu: Number(cpu), mb: size * { KiB: 1 / 1024, MiB: 1, GiB: 1024, B: 0 }[unit] }));
  const db = lines('db.jsonl').map((l) => JSON.parse(l));
  const queries = Object.fromEntries(json('queries.json'));

  const stages = p.stages.map((s) => {
    const [from, to] = [START + s.from * 1000, START + s.to * 1000];
    const inside = (x) => x.t >= from && x.t < to;
    const row = (time, failed, rest = {}) => ({ ...rest, count: time?.count ?? 0, rps: (time?.count ?? 0) / s.seconds, avg: time?.avg, p50: time?.med, p95: time?.['p(95)'], p99: time?.['p(99)'], max: time?.max, failed: failed?.rate ?? 0 });
    const flows = {};
    for (const flow of ['browse', 'edit']) {
      const tag = `{flow:${flow},step:${s.name}}`;
      flows[flow] = row(of(`api_time${tag}`), of(`api_failed${tag}`), { started: of(`flow_started${tag}`)?.count ?? 0, done: of(`flow_done${tag}`)?.count ?? 0 });
    }
    const apis = {};
    for (const key of Object.keys(metrics)) {
      const [, api] = key.match(/^api_time\{api:(.+),step:([^,]+)\}$/) ?? [];
      if (!api || !key.endsWith(`,step:${s.name}}`)) continue;
      const tag = key.slice('api_time'.length);
      apis[api] = row(of(key), of(`api_failed${tag}`), {
        flow: /trips/.test(api) ? 'edit' : 'browse', wrongStatus: of(`api_wrong_status${tag}`)?.count ?? 0, wrongBody: of(`api_wrong_body${tag}`)?.count ?? 0,
      });
    }
    const here = pairs.filter((m) => m.step === s.name);
    const reloads = mix.reloads.filter((r) => r.from >= from && r.from < to);
    // 서버는 20초마다 신호를 보낸다. 그보다 늦은 만큼 전송이 밀린 것이다
    const gaps = mix.connections.flatMap((c) => c.alive.slice(1).map((t, i) => ({ t, ms: t - c.alive[i] }))).filter(inside).map((g) => g.ms);
    const usage = {};
    for (const c of containers.filter(inside)) (usage[c.name] ??= []).push(c);
    const samples = db.filter(inside);
    const [a, b] = [samples[0], samples.at(-1)];
    const before = new Map((a?.statements ?? []).map((q) => [q[0], q]));
    // 배포 서버에서 함께 도는 것을 모두 더한다. DB는 RDS라서 뺀다
    const server = ['web', 'backend', 'monitor-prometheus', 'monitor-loki', 'monitor-alloy', 'monitor-grafana'];
    const moments = Map.groupBy(containers.filter(inside).filter((c) => server.includes(c.name)), (c) => c.t);
    const sums = [...moments.values()].filter((list) => list.length === server.length).map((list) => ({ cpu: list.reduce((n, c) => n + c.cpu, 0), mb: list.reduce((n, c) => n + c.mb, 0) }));
    const top = (b?.statements ?? []).map(([id, calls, total, max]) => {
      const old = before.get(id) ?? [id, 0, 0, 0];
      return { query: queries[id] ?? id, calls: calls - old[1], ms: total - old[2], maxSoFarMs: max };
    }).filter((q) => q.calls > 0).sort((x, y) => y.ms - x.ms);
    const stage = {
      name: s.name, users: s.users, seconds: s.seconds, judged: s.judge, browse: s.browse, edit: s.edit, watch: s.watch,
      flows, apis,
      events: { ...delays(here), connections: s.edit + s.watch },
      reloads: { count: reloads.length, failed: reloads.filter((r) => !r.ok).length, p50: percentile(reloads.map((r) => r.ms), 0.5), p95: percentile(reloads.map((r) => r.ms), 0.95), p99: percentile(reloads.map((r) => r.ms), 0.99) },
      aliveGapMaxMs: gaps.length ? Math.max(...gaps) : null,
      server: prom.stages[s.name],
      containers: Object.fromEntries(Object.entries(usage).map(([name, list]) => [name, { cpuAvg: list.reduce((n, c) => n + c.cpu, 0) / list.length, cpuMax: Math.max(...list.map((c) => c.cpu)), mbMax: Math.max(...list.map((c) => c.mb)) }])),
      together: sums.length ? { cpuAvg: sums.reduce((n, x) => n + x.cpu, 0) / sums.length, cpuMax: Math.max(...sums.map((x) => x.cpu)), mbMax: Math.max(...sums.map((x) => x.mb)) } : null,
      db: samples.length ? {
        samples: samples.length, activeMax: Math.max(...samples.map((x) => x.active)), lockWaitsMax: Math.max(...samples.map((x) => x.lockWaits)), longestLockMs: Math.max(...samples.map((x) => x.longestLockMs)),
        ioWaitsMax: Math.max(...samples.map((x) => x.ioWaits)), busy: top.reduce((n, q) => n + q.ms, 0) / (b.t - a.t || 1), top: top.slice(0, 5),
      } : null,
    };
    stage.verdict = s.judge ? judge(stage) : null;
    return stage;
  });

  // 실시간 연결만. 저장하는 시간과, 저장한 뒤 알림을 보내려고 기다린 시간을 나눈다
  const afterAnswer = (list) => {
    const waits = list.flatMap((r) => r.got.filter(Boolean).map((t) => t - r.to));
    return { waitP50: percentile(waits, 0.5), waitP95: percentile(waits, 0.95) };
  };
  const groups = alone.groups.map((g) => {
    const list = g.rounds.flat();
    const all = list.flatMap((r) => r.got.map((t) => ({ ms: t === null ? null : t - r.from })));
    // 한 번에 보낸 것 가운데 첫째와 마지막의 차이. 줄을 서서 나가는 시간이다
    const widths = g.rounds.map((round) => round.flatMap((r) => r.got).filter(Boolean)).filter((got) => got.length > 1).map((got) => Math.max(...got) - Math.min(...got));
    return { name: g.name, size: g.size, rounds: g.rounds.length, extra: g.extra, wrong: list.filter((r) => !r.ok).length, ...delays(all), answerP50: percentile(list.map((r) => r.to - r.from), 0.5), answerP95: percentile(list.map((r) => r.to - r.from), 0.95), ...afterAnswer(list), spreadP50: percentile(widths, 0.5), spreadP95: percentile(widths, 0.95) };
  });
  const flat = (key) => alone.again.flatMap((a) => a[key]);
  const again = {
    times: alone.again.length, connections: alone.again[0].openMs.length, ghosts: alone.again.reduce((n, a) => n + a.ghosts, 0),
    openP50: percentile(flat('openMs'), 0.5), openP95: percentile(flat('openMs'), 0.95),
    before: delays(flat('before').flatMap((r) => r.got.map((t) => ({ ms: t === null ? null : t - r.from })))),
    after: delays(flat('after').flatMap((r) => r.got.map((t) => ({ ms: t === null ? null : t - r.from })))),
  };

  // 데이터가 고친 만큼만 바뀌었는지
  const state = Object.fromEntries(['before', 'mix', 'alone'].map((n) => [n, json(`state-${n}.json`)]));
  const ok = edits.filter((e) => e.ok);
  const size = (trip) => 1 + (sameTrip.get(trip) ?? 0);
  const members = new Map(edits.map((e) => [e.edit, size(e.edit)]));
  const expect = {
    장소: state.before.tripPlaces + ok.filter((e) => e.kind === 'POST').length - ok.filter((e) => e.kind === 'DELETE').length,
    알림: state.before.tripEdited + ok.reduce((n, e) => n + members.get(e.edit) - 1, 0),
  };
  const sameEdits = alone.groups.filter((g) => g.name === 'same').reduce((n, g) => n + g.rounds.length, 0);
  const checks = [
    ['작품, 장소, 촬영 사실이 그대로다', state.before.seed === state.mix.seed && state.mix.seed === state.alone.seed],
    ['회원, 여행, 일행의 수가 그대로다', ['users', 'trips', 'members'].every((k) => state.before[k] === state.alone[k])],
    [`여행에 담은 장소가 고친 만큼이다 (바란 것 ${expect.장소}, 실제 ${state.mix.tripPlaces})`, state.mix.tripPlaces === expect.장소],
    [`일행에게 쌓인 알림이 고친 만큼이다 (바란 것 ${expect.알림}, 실제 ${state.mix.tripEdited})`, state.mix.tripEdited === expect.알림],
    [`실시간 연결만 본 뒤의 알림도 맞다 (바란 것 ${state.mix.tripEdited + sameEdits * 9}, 실제 ${state.alone.tripEdited})`, state.alone.tripEdited === state.mix.tripEdited + sameEdits * 9],
    ['같은 날에 순서가 겹친 것이 없다', state.alone.samePosition === 0],
    ['DB에서 서로 막혀 취소된 것이 없다', state.alone.deadlocks === state.before.deadlocks],
  ];

  const limits = lines('limits.txt').map((l) => l.split(' ')).map(([name, cpus, memory, realCpus, realMemory]) => ({ name: name.replace('/rethere-load-', '').replace(/-1$/, ''), cpus, memory: Number(memory), realCpus, realMemory }));
  const ten = stages.find((s) => s.name === '10');
  const back = stages.find((s) => s.name === 'recover');
  save('result.json', {
    version: 1, env, info: prom.info, limits, data: state.before, stages, late, extra,
    lost: mix.connections.reduce((n, c) => n + c.lost.length, 0), reopenFailed: mix.connections.reduce((n, c) => n + c.failed, 0), reopened: mix.connections.reduce((n, c) => n + Math.max(0, c.opens.length - 1), 0),
    alone: { groups, again, server: prom.alone ?? null }, checks: checks.map(([name, pass]) => ({ name, pass })), dataAfter: state.alone,
    recovery: { browse: back.flows.browse.p95 / ten.flows.browse.p95, edit: back.flows.edit.p95 / ten.flows.edit.p95, failed: Math.max(back.flows.browse.failed, back.flows.edit.failed) },
    problems: lines('backend-problems.log').length, restarts: lines('restarts.txt'), wrongs: log.filter((l) => l.wrong).slice(0, 20),
  });
  for (const s of stages) if (s.verdict) console.log(`${s.name}명: ${s.verdict.pass ? '합격' : '불합격'} ${s.verdict.reasons.join(', ')}`);
  for (const c of checks) if (!c[1]) console.log(`데이터가 맞지 않다: ${c[0]}`);
}

const ms = (v) => (v === null || v === undefined ? '-' : v === Infinity ? '오지 않음' : v < 10 ? v.toFixed(1) : String(Math.round(v)));
const int = (v) => String(Math.round(v));
const pct = (v) => `${(v * 100).toFixed(2)}%`;
const label = (name) => ({ warmup: '워밍업 (5명)', recover: '회복 (10명)' })[name] ?? `${name}명`;
const table = (head, rows) => [`| ${head.join(' | ')} |`, `|${head.map(() => ' --- ').join('|')}|`, ...rows.map((r) => `| ${r.join(' | ')} |`), ''].join('\n');

const byPath = (a, b) => a.split(' ')[1].localeCompare(b.split(' ')[1]) || a.localeCompare(b);

function allRuns() {
  const runs = readdirSync(dir).filter((n) => /^run-\d+$/.test(n) && existsSync(`${dir}/${n}/result.json`)).sort().map((n) => load(`${dir}/${n}/result.json`));
  const first = runs[0];
  const names = first.stages.map((s) => s.name);
  const at = (name) => runs.map((r) => r.stages.find((s) => s.name === name));
  /** 여러 번 잰 것의 가운데 값. 괄호는 가장 작은 값과 큰 값 */
  const show = (values, format = ms) => {
    const s = spread(values);
    if (!s) return '-';
    return runs.length === 1 || format(s.min) === format(s.max) ? format(s.median) : `${format(s.median)} (${format(s.min)}~${format(s.max)})`;
  };
  const verdicts = names.filter((n) => at(n)[0].judged).map((n) => ({ name: n, pass: at(n).filter((s) => s.verdict.pass).length, reasons: [...new Set(at(n).flatMap((s) => s.verdict.reasons))] }));
  save('result.json', { version: 1, env: first.env, limits: LIMITS, runs, verdicts });

  const out = [];
  const add = (...text) => out.push(...text, '');
  add('# 부하 테스트 결과', `${first.env.mode}로 ${runs.length}번 쟀다. 시간은 모두 밀리초다. 여러 번 잰 값은 가운데 값이고 괄호는 가장 작은 값과 큰 값이다.`);
  add('## 합격 여부', table(['동시 사용자', '결과', '까닭'], verdicts.map((v) => [label(v.name), v.pass === runs.length ? `합격 (${runs.length}번 모두)` : v.pass ? `들쭉날쭉 (${runs.length}번 가운데 ${v.pass}번 합격)` : '불합격', v.reasons.join('<br>') || '-'])));
  add(`기준: 구경하기 p95 ${LIMITS.browse}, 일정 고치기 p95 ${LIMITS.edit}, 알림 p95 ${LIMITS.event}, 실패 ${LIMITS.failed * 100}% 미만. 전체와 API마다 모두 지켜야 합격이다. 100명은 판정하지 않는다.`);
  add('## 흐름', table(['단계', '흐름', '요청', '초당 요청', 'p50', 'p95', 'p99', '실패', '끝낸 흐름'], names.flatMap((n) => ['browse', 'edit'].map((f) => {
    const list = at(n).map((s) => s.flows[f]);
    return [label(n), f === 'browse' ? '구경하기' : '일정 고치기', show(list.map((x) => x.count), int), show(list.map((x) => x.rps), (v) => v.toFixed(1)), show(list.map((x) => x.p50)), show(list.map((x) => x.p95)), show(list.map((x) => x.p99)), show(list.map((x) => x.failed), pct), show(list.map((x) => x.done), int)];
  }))));
  add('## API마다', ...names.filter((n) => n !== 'warmup').map((n) => `### ${label(n)}\n\n` + table(['API', '표본', '초당 요청', 'p50', 'p95', 'p99', '가장 느린 것', '실패', '상태 틀림', '내용 틀림'], Object.keys(at(n)[0].apis).sort(byPath).map((api) => {
    const list = at(n).map((s) => s.apis[api]);
    return [`\`${api}\``, show(list.map((x) => x.count), int), show(list.map((x) => x.rps), (v) => v.toFixed(2)), show(list.map((x) => x.p50)), show(list.map((x) => x.p95)), show(list.map((x) => x.p99)), show(list.map((x) => x.max)), show(list.map((x) => x.failed), pct), show(list.map((x) => x.wrongStatus), int), show(list.map((x) => x.wrongBody), int)];
  }))));
  add('## 실시간 연결: 섞어서 잰 것', table(['단계', '연결', '와야 할 알림', '오지 않음', 'p50', 'p95', 'p99', '가장 늦은 것', '알림 뒤 다시 읽기 p95', '20초 신호의 가장 긴 간격'], names.map((n) => {
    const list = at(n);
    return [label(n), list[0].events.connections, show(list.map((s) => s.events.count), int), show(list.map((s) => s.events.missing), int), show(list.map((s) => s.events.p50)), show(list.map((s) => s.events.p95)), show(list.map((s) => s.events.p99)), show(list.map((s) => s.events.max)), show(list.map((s) => s.reloads.p95)), show(list.map((s) => s.aliveGapMaxMs))];
  })));
  add(`끊긴 연결 ${show(runs.map((r) => r.lost), int)}, 다시 연결 ${show(runs.map((r) => r.reopened), int)}, 짝이 없는 알림 ${show(runs.map((r) => r.extra), int)}, 다음 수정보다 늦게 온 알림 ${show(runs.map((r) => r.late), int)}`);
  add('## 실시간 연결: 같은 여행과 서로 다른 여행', table(['모양', '한 번에 보내는 수', '되풀이', '오지 않음', '두 번 온 것', 'p50', 'p95', 'p99', '고치는 답 p50', '고치는 답 p95', '답 뒤에 더 기다린 것 p50', 'p95', '첫째와 마지막의 차이 p95'], first.alone.groups.map((g, i) => {
    const list = runs.map((r) => r.alone.groups[i]);
    return [g.name === 'same' ? '같은 여행 (수정 1개)' : `서로 다른 여행 (수정 ${g.size}개)`, g.size, g.rounds, show(list.map((x) => x.missing), int), show(list.map((x) => x.extra), int), show(list.map((x) => x.p50)), show(list.map((x) => x.p95)), show(list.map((x) => x.p99)), show(list.map((x) => x.answerP50)), show(list.map((x) => x.answerP95)), show(list.map((x) => x.waitP50)), show(list.map((x) => x.waitP95)), show(list.map((x) => x.spreadP95))];
  })));
  const again = runs.map((r) => r.alone.again);
  add(`이때 DB 연결을 가장 오래 기다린 것 ${show(runs.map((r) => r.alone.server?.dbAcquireMaxMs))}, 얻지 못한 것 ${show(runs.map((r) => r.alone.server?.dbTimeouts), int)}`);
  add(`끊었다가 다시 연결: 연결 ${again[0].connections}개를 ${again[0].times}번. 다시 연결하는 시간 p95 ${show(again.map((a) => a.openP95))}, 다시 연결한 뒤 오지 않은 알림 ${show(again.map((a) => a.after.missing), int)}, 끊긴 연결에 온 알림 ${show(again.map((a) => a.ghosts), int)}`);
  add('## 서버 안', table(['단계', '백엔드 CPU 평균', '가장 높은 15초', '힙 MB', 'GC 시간 비율', '가장 긴 GC', 'DB 연결 쓰는 중', '기다림', '연결 얻기 평균', '가장 오래', 'Tomcat 스레드'], names.map((n) => {
    const list = at(n).map((s) => ({ ...s.server, seconds: s.seconds }));
    return [label(n), show(list.map((x) => x.cpuAvg), pct), show(list.map((x) => x.cpuMax), pct), show(list.map((x) => x.heapMaxBytes / 1048576)), show(list.map((x) => x.gcSeconds / x.seconds), pct), show(list.map((x) => x.gcMaxSeconds * 1000)), show(list.map((x) => x.dbActiveMax), int), show(list.map((x) => x.dbPendingMax), int), show(list.map((x) => x.dbAcquireAvgMs), (v) => v.toFixed(2)), show(list.map((x) => x.dbAcquireMaxMs)), show(list.map((x) => x.tomcatBusyMax), int)];
  })));
  add(`CPU는 서버로 쓴 2개를 100%로 본다 (JVM이 쓴 CPU 시간). DB 연결은 모두 ${first.info.dbPool}개, Tomcat 스레드는 ${first.info.tomcatThreads}개, 힙은 ${Math.round(first.info.heapMaxBytes / 1048576)}MB까지다. 15초마다 본 값이라 그 사이의 것은 놓친다.`);
  add('## 컨테이너마다 (docker stats, CPU 1개가 100%)', table(['컨테이너', ...names.map(label), '메모리 가장 많이 (MB)'], [...new Set(runs.flatMap((r) => r.stages.flatMap((s) => Object.keys(s.containers))))].sort().map((c) => [c, ...names.map((n) => show(at(n).map((s) => s.containers[c]?.cpuAvg), (v) => v.toFixed(0))), ms(Math.max(...runs.flatMap((r) => r.stages.map((s) => s.containers[c]?.mbMax ?? 0))))]).concat([['**서버 모두** (web, backend, 모니터링. 200%까지)', ...names.map((n) => show(at(n).map((s) => s.together?.cpuAvg), int)), ms(Math.max(...runs.flatMap((r) => r.stages.map((s) => s.together?.mbMax ?? 0))))]])));
  add('## DB', table(['단계', '쿼리가 쓴 시간 (1초에 몇 초)', '함께 도는 쿼리', '잠금 기다림', '가장 긴 잠금', '디스크 기다림'], names.map((n) => {
    const list = at(n).map((s) => s.db ?? {});
    return [label(n), show(list.map((x) => x.busy), (v) => v.toFixed(3)), show(list.map((x) => x.activeMax), int), show(list.map((x) => x.lockWaitsMax), int), show(list.map((x) => x.longestLockMs), int), show(list.map((x) => x.ioWaitsMax), int)];
  })), ...['50', '100'].map((n) => `### 시간을 많이 쓴 쿼리, ${label(n)} (첫 번째 측정)\n\n` + table(['쿼리', '부른 수', '모두 (밀리초)', '한 번에'], (at(n)[0].db?.top ?? []).map((q) => [`\`${q.query.replaceAll('|', '\\|').replaceAll('`', '')}\``, q.calls, ms(q.ms), (q.ms / q.calls).toFixed(2)]))));
  add('## 100명 뒤에 돌아왔는지', table(['측정', '구경하기 p95가 처음 10명의 몇 배', '일정 고치기', '실패'], runs.map((r, i) => [i + 1, r.recovery.browse.toFixed(2), r.recovery.edit.toFixed(2), pct(r.recovery.failed)])));
  add('## 데이터가 맞는지', ...runs.map((r, i) => `**${i + 1}번째**\n\n` + r.checks.map((c) => `- ${c.pass ? '맞다' : '**틀리다**'}: ${c.name}`).join('\n') + `\n- 백엔드의 WARN과 ERROR ${r.problems}줄, ${r.restarts.join(', ')}\n`));
  const d = first.data;
  add('## 잰 환경', `- 커밋 \`${first.env.sha}\`${first.env.changed === '0' ? '' : ` (서비스 코드나 설정에 커밋하지 않은 파일 ${first.env.changed}개)`}`, `- ${first.env.cpu}. Docker ${first.env.docker}`,
    `- 작품 ${d.works}, 장소 ${d.places}, 회원 ${d.users}, 여행 ${d.trips}, 일행 ${d.members}, 여행에 담은 장소 ${d.tripPlaces}, 리뷰 ${d.reviews}, 주차장 ${d.parkingLots}, DB ${Math.round(d.databaseBytes / 1048576)}MB`, '',
    table(['컨테이너', '정한 CPU', '정한 메모리 (MB)', '안에서 본 CPU', '안에서 본 메모리 (MB)'], first.limits.map((l) => [l.name, l.cpus || '모두', l.memory ? l.memory / 1048576 : '없음', l.realCpus, Number(l.realMemory) ? Math.round(l.realMemory / 1048576) : l.realMemory])));
  writeFileSync(`${dir}/report.md`, out.join('\n').replace(/\n{3,}/g, '\n\n'));
}

function compare() {
  const [a, b] = [load(dir), load(other)];
  const rows = [];
  for (const s of a.runs[0].stages) for (const api of [...Object.keys(s.flows), ...Object.keys(s.apis)]) {
    const p95 = (r) => spread(r.runs.map((x) => x.stages.find((y) => y.name === s.name)).map((y) => (y.flows[api] ?? y.apis[api]).p95))?.median;
    const [x, y] = [p95(a), p95(b)];
    if (x && y) rows.push([label(s.name), api, ms(x), ms(y), `${y > x ? '+' : ''}${Math.round((y / x - 1) * 100)}%`]);
  }
  console.log(`앞: ${a.env.sha.slice(0, 7)} ${a.env.mode}, 뒤: ${b.env.sha.slice(0, 7)} ${b.env.mode}. p95의 가운데 값\n\n${table(['단계', '무엇', '앞', '뒤', '달라진 것'], rows)}`);
}

({ run: oneRun, all: allRuns, compare })[what]();
