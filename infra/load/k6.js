// 구경하기와 일정 고치기. 함께 보기(실시간 연결)는 k6가 하지 못해서 live.mjs가 한다
import { check, randomSeed, sleep } from 'k6';
import http from 'k6/http';
import { Counter, Rate, Trend } from 'k6/metrics';
import { plan, shift, stageAt } from './plan.js';

const BASE = __ENV.BASE_URL || 'http://localhost';
// 배포한 서버에 부하를 주지 않는다 (#240)
if (!/^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/.test(BASE)) throw new Error(`localhost가 아니면 시작하지 않는다: ${BASE}`);

const P = plan(__ENV.MODE || 'quick');
const START = Number(__ENV.START || 0);
const DATA = JSON.parse(__ENV.PREPARED ? open(__ENV.PREPARED) : '{"cookies":[],"works":[],"places":[],"addable":[],"edits":[]}');

const BROWSE = ['GET /api/works', 'GET /api/works/{id}', 'GET /api/places', 'GET /api/places/{id}', 'GET /api/places/{id}/nearby', 'GET /api/places/{id}/parking', 'GET /api/places/{id}/reviews'];
const EDIT = ['GET /api/trips/{id}', 'GET /api/trips/{id}/members', 'GET /api/trips/{id}/expenses', 'GET /api/trips/{id}/settlement', 'GET /api/trips/{id}/memos', 'POST /api/trips/{id}/places', 'PATCH /api/trips/{id}/places/{id}', 'DELETE /api/trips/{id}/places/{id}'];

const time = new Trend('api_time', true);
const failed = new Rate('api_failed');
const wrongStatus = new Counter('api_wrong_status');
const wrongBody = new Counter('api_wrong_body');
const started = new Counter('flow_started');
const done = new Counter('flow_done');

// 기준 없이 적어 두면 단계와 API마다 값이 따로 모인다. 판정은 report.mjs가 한다
const END = Array.from({ length: P.maxEdit }, (_, i) => START + shift(P, 'edit', i).to * 1000);

const thresholds = {};
for (const { name: step } of P.stages) {
  for (const flow of ['browse', 'edit']) {
    thresholds[`api_time{flow:${flow},step:${step}}`] = [];
    thresholds[`api_failed{flow:${flow},step:${step}}`] = [];
    thresholds[`flow_started{flow:${flow},step:${step}}`] = [];
    thresholds[`flow_done{flow:${flow},step:${step}}`] = [];
    for (const api of flow === 'browse' ? BROWSE : EDIT)
      for (const metric of ['api_time', 'api_failed', 'api_wrong_status', 'api_wrong_body']) thresholds[`${metric}{api:${api},step:${step}}`] = [];
  }
}

const stages = [];
for (const s of P.stages) stages.push({ duration: `${P.ramp}s`, target: s.browse }, { duration: `${s.seconds}s`, target: s.browse });
const scenarios = {
  browse: { executor: 'ramping-vus', exec: 'browse', startVUs: 0, stages, gracefulRampDown: '10s', gracefulStop: '5s' },
};
// 여행마다 고치는 사람을 한 명으로 한다. 그래야 알림 하나가 어느 수정의 것인지 안다
for (let i = 0; i < P.maxEdit; i++) {
  const { from, to } = shift(P, 'edit', i);
  scenarios[`edit_${i}`] = { executor: 'constant-vus', exec: 'edit', vus: 1, startTime: `${from}s`, duration: `${to - from}s`, gracefulStop: `${P.ramp - 2}s`, env: { EDITOR: String(i) } };
}
export const options = {
  scenarios, thresholds, discardResponseBodies: false, setupTimeout: '120s',
  summaryTrendStats: ['count', 'avg', 'min', 'med', 'p(95)', 'p(99)', 'max'],
};

/** Node와 같은 시각에 시작한다 */
export function setup() {
  const wait = START - Date.now();
  if (START && wait < 0) throw new Error('준비가 늦어 시작할 시각을 놓쳤다');
  sleep(Math.max(0, wait) / 1000);
}

const step = (at = Date.now()) => stageAt(P, (at - START) / 1000);
const think = (from, to) => sleep(from + Math.random() * (to - from));
const pick = (list) => list[Math.floor(Math.random() * list.length)];
const log = (line) => console.log(JSON.stringify(line));

/** 상태와 답의 내용을 함께 본다. 둘 중 하나라도 틀리면 실패다 */
function judge(res, tags, status, right) {
  time.add(res.timings.duration, tags);
  let ok = res.status === status;
  if (!ok) wrongStatus.add(1, tags);
  else {
    try {
      ok = right(status === 204 ? undefined : res.json());
    } catch (e) {
      ok = false;
    }
    if (!ok) wrongBody.add(1, tags);
  }
  failed.add(!ok, tags);
  check(ok, { [tags.api]: (v) => v }, tags);
  if (!ok) log({ wrong: tags.api, step: tags.step, status: res.status, error: res.error_code });
  return ok;
}

const params = (flow, api, headers) => ({ headers, tags: { flow, api, step: step() }, timeout: '30s', redirects: 0 });
function ask(flow, method, api, path, status, right, body, headers) {
  const p = params(flow, api, headers);
  const res = http.request(method, BASE + path, body === undefined ? null : JSON.stringify(body), p);
  return judge(res, p.tags, status, right) ? res : undefined;
}
/** 화면 하나가 한꺼번에 부르는 것 */
function askAll(flow, list, headers) {
  const requests = list.map(([api, path]) => ({ method: 'GET', url: BASE + path, params: params(flow, api, headers) }));
  return http.batch(requests).map((res, i) => judge(res, requests[i].params.tags, 200, list[i][2])).every(Boolean);
}

// 되풀이해서 잴 때 같은 차례로 고르고 같은 만큼 쉬게 한다
const same = (who) => randomSeed(who * 100000 + __ITER);

export function browse() {
  same(__VU);
  const at = { flow: 'browse', step: step() };
  started.add(1, at);
  const page = 1 + Math.floor(Math.random() * DATA.pages);
  let ok = ask('browse', 'GET', BROWSE[0], `/api/works?page=${page}`, 200, (b) => b.total === DATA.total && b.pages === DATA.pages && b.items.length > 0);
  think(1, 4);
  const work = pick(DATA.works);
  ok = ask('browse', 'GET', BROWSE[1], `/api/works/${work.id}`, 200, (b) => b.id === work.id && b.title === work.title && b.places.length === work.placeCount) && ok;
  think(1, 4);
  ok = ask('browse', 'GET', BROWSE[2], '/api/places?', 200, (b) => b.items.length === DATA.places.length && b.items[0].placeId === DATA.places[0].id) && ok;
  think(1, 4);
  const place = pick(DATA.places);
  ok = askAll('browse', [
    [BROWSE[3], `/api/places/${place.id}`, (b) => b.id === place.id && b.name === place.name],
    [BROWSE[4], `/api/places/${place.id}/nearby`, (b) => Array.isArray(b.items) && b.items.every((i) => i.id !== place.id)],
    [BROWSE[5], `/api/places/${place.id}/parking`, (b) => Array.isArray(b.items)],
    [BROWSE[6], `/api/places/${place.id}/reviews?page=1`, (b) => b.total === 0 && b.items.length === 0],
  ]) && ok;
  think(1, 4);
  if (ok) done.add(1, at);
}

export function edit() {
  same(1000 + Number(__ENV.EDITOR));
  const mine = DATA.edits[Number(__ENV.EDITOR)];
  const cookies = DATA.cookies[mine.owner];
  const headers = { 'x-xsrf-token': cookies['XSRF-TOKEN'], 'content-type': 'application/json' };
  const jar = http.cookieJar();
  for (const name of Object.keys(cookies)) jar.set(BASE, name, cookies[name]);
  const trip = `/api/trips/${mine.id}`;
  const at = { flow: 'edit', step: step() };
  // 그만둘 때가 되면 하던 것을 기다리지 않고 마저 한다. 요청을 보내다 끊기면 저장됐는지 알 수 없다
  const rest = () => Date.now() < END[Number(__ENV.EDITOR)] && think(1, 4);
  started.add(1, at);
  /** 고치는 요청. 보낸 때와 답을 받은 때를 적어 두면 report.mjs가 도착한 알림과 맞춘다 */
  const change = (method, api, path, status, right, body) => {
    const from = Date.now();
    const res = ask('edit', method, api, path, status, right, body, headers);
    log({ edit: mine.id, kind: method, from, to: Date.now(), ok: !!res, step: step(from) });
    return res;
  };

  let size;
  let ok = askAll('edit', [
    [EDIT[0], trip, (b) => { size = b.places.length; return b.id === mine.id && size >= DATA.size; }],
    [EDIT[1], `${trip}/members`, (b) => b.length === mine.members && b.filter((m) => m.me).length === 1],
    [EDIT[2], `${trip}/expenses`, (b) => b.total === 0 && b.items.length === 0],
    [EDIT[3], `${trip}/settlement`, (b) => b.memberCount === mine.members],
    [EDIT[4], `${trip}/memos`, (b) => b.length === 0],
  ], headers);
  rest();
  const placeId = pick(DATA.addable);
  const added = change('POST', EDIT[5], `${trip}/places`, 201, (b) => b.id > 0 && b.placeId === placeId && b.day === 1, { placeId, day: 1, confirmed: true });
  if (!added) return;
  const item = `${trip}/places/${added.json('id')}`;
  rest();
  const memo = `부하 ${Date.now()}`;
  ok = !!change('PATCH', EDIT[6], item, 200, (b) => b.memo === memo && b.placeId === placeId, { memo }) && ok;
  rest();
  ok = !!change('DELETE', EDIT[7], item, 204, () => true) && ok;
  ok = !!ask('edit', 'GET', EDIT[0], trip, 200, (b) => b.places.length === size && !b.places.some((i) => i.id === added.json('id')), undefined, headers) && ok;
  rest();
  if (ok) done.add(1, at);
}

export function handleSummary(data) {
  return { '/out/k6.json': JSON.stringify(data) };
}
