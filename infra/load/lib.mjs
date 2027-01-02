// 결과를 계산하는 것. lib.test.mjs가 본다
import { LIMITS } from './plan.js';

/** 줄 세워서 q 번째에 있는 값. 사이에 있으면 나눠서 구한다 (k6와 같다) */
export function percentile(values, q) {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  const at = (sorted.length - 1) * q;
  const low = sorted[Math.floor(at)];
  const high = sorted[Math.ceil(at)];
  return low === high ? low : low + (high - low) * (at - Math.floor(at));
}

/**
 * 연결 하나가 받은 알림을 수정과 맞춘다. 알림에는 내용이 없어서 차례와 시각으로 맞춘다.
 * 여행마다 고치는 사람이 한 명이고 서버는 한 줄로 보내므로 차례는 바뀌지 않는다.
 *
 * @param edits 그 여행을 고친 것 [{from, step}]. 보낸 차례대로
 * @param events 알림을 받은 시각. 받은 차례대로
 * @returns matched 수정마다 걸린 시간(밀리초). 오지 않았으면 null. late는 다음 수정을 보낸 뒤에 온 수, extra는 짝이 없는 알림의 수
 */
export function match(edits, events) {
  const matched = [];
  let used = 0;
  let late = 0;
  let extra = 0;
  edits.forEach((edit, i) => {
    while (used < events.length && events[used] < edit.from) {
      used++;
      extra++;
    }
    const event = events[used];
    const next = edits[i + 1]?.from ?? Infinity;
    // 다음 수정보다 늦게 왔으면 늦은 것인지 다음 것인지 알 수 없다. 남은 알림이 모자라면 이것이 빠진 것으로 본다
    const passed = event >= next;
    if (event === undefined || (passed && events.length - used < edits.length - i)) matched.push({ ...edit, ms: null });
    else {
      if (passed) late++;
      used++;
      matched.push({ ...edit, ms: event - edit.from });
    }
  });
  return { matched, late, extra: extra + events.length - used };
}

const GRACE = 3000;

/**
 * 연결 하나가 열려 있는 동안의 수정만 맞춘다. 닫은 뒤의 수정은 알림이 오지 않는 것이 맞다.
 * 닫기 바로 전의 것은 오는 중이었을 수 있어서 맞추기만 하고 세지 않는다
 */
export function received(connection, edits) {
  const opened = connection.opens[0]?.to ?? Infinity;
  const closed = connection.closed || Infinity;
  const mine = edits.filter((e) => e.ok && e.edit === connection.tripId && e.from >= opened && e.from <= closed).sort((a, b) => a.from - b.from);
  const result = match(mine, connection.changed);
  return { ...result, matched: result.matched.filter((m) => m.from <= closed - GRACE) };
}

/** 오지 않은 알림은 한없이 늦은 것으로 보고 p95에 넣는다 */
export function delays(list) {
  const got = list.filter((m) => m.ms !== null).map((m) => m.ms);
  const all = list.map((m) => m.ms ?? Infinity);
  return { count: list.length, missing: list.length - got.length, p50: percentile(all, 0.5), p95: percentile(all, 0.95), p99: percentile(all, 0.99), max: got.length ? Math.max(...got) : null };
}

/** 단계 하나의 합격 여부. 전체와 API마다 모두 본다. 하나의 느린 API가 전체에 묻히지 않게 한다 */
export function judge(stage) {
  const reasons = [];
  const look = (name, limit, row) => {
    if (!row?.count) return reasons.push(`${name}: 잰 것이 없다`);
    if (!(row.p95 < limit)) reasons.push(`${name}: p95 ${Math.round(row.p95)}ms (기준 ${limit}ms)`);
    if (row.failed !== undefined && !(row.failed < LIMITS.failed)) reasons.push(`${name}: 실패 ${(row.failed * 100).toFixed(2)}% (기준 1%)`);
  };
  for (const flow of ['browse', 'edit']) {
    look(flow === 'browse' ? '구경하기 전체' : '일정 고치기 전체', LIMITS[flow], stage.flows[flow]);
    for (const [api, row] of Object.entries(stage.apis)) if (row.flow === flow) look(api, LIMITS[flow], row);
  }
  look('알림이 가는 시간', LIMITS.event, stage.events);
  if (stage.events?.missing) reasons.push(`오지 않은 알림 ${stage.events.missing}개`);
  return { pass: reasons.length === 0, reasons };
}

/** 여러 번 잰 값. 가운데 값과 가장 작은 값, 큰 값 */
export function spread(values) {
  const real = values.filter((v) => v !== null && v !== undefined);
  return real.length ? { median: percentile(real, 0.5), min: Math.min(...real), max: Math.max(...real) } : null;
}
