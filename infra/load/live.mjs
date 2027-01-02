// 실시간 연결. 화면(useTripEvents)처럼 여행마다 연결을 열어 두고, 알림이 오면 여행을 다시 읽는다
//   node live.mjs mix <mode>    k6와 함께. 고치는 사람과 함께 보는 사람의 연결을 단계에 맞춰 열고 닫는다
//   node live.mjs alone <mode>  k6 없이. 같은 여행과 서로 다른 여행을 견주고, 끊었다가 다시 연결한다
import { readFileSync, writeFileSync } from 'node:fs';
import { Member } from './client.mjs';
import { plan, shift } from './plan.js';

const [kind, mode] = process.argv.slice(2);
const p = plan(mode);
const data = JSON.parse(readFileSync('/out/prepared.json', 'utf8'));
const members = data.cookies.map((c) => new Member(c));
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));
const RETRY = 5000; // 화면도 끊기면 5초 뒤에 다시 연결한다

/** 연결 하나. 받은 시각을 모두 적는다. 알림에는 내용이 없어서 시각과 차례만 남는다 */
class Live {
  constructor(member, tripId, role, onChanged = () => {}) {
    Object.assign(this, { member, tripId, role, onChanged, opens: [], changed: [], alive: [], lost: [], failed: 0 });
  }

  async open() {
    this.stop = new AbortController();
    const from = Date.now();
    const res = await this.member.send('GET', `/api/trips/${this.tripId}/events`, undefined, { signal: this.stop.signal });
    if (res.status !== 200) throw new Error(`연결하지 못했다: ${res.status}`);
    const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
    let text = '';
    // 서버가 연결되자마자 주석을 보낸다. 그때부터 알림을 받을 수 있다
    while (!text.includes('\n\n')) {
      const { value, done } = await reader.read();
      if (done) throw new Error('바로 끊겼다');
      text += value;
    }
    this.opens.push({ from, to: Date.now() });
    this.read(reader, text.slice(text.indexOf('\n\n') + 2));
  }

  async read(reader, text) {
    try {
      for (;;) {
        let end;
        while ((end = text.indexOf('\n\n')) >= 0) {
          const event = text.slice(0, end);
          text = text.slice(end + 2);
          if (/^data: ?changed$/m.test(event) && !event.includes('event:')) {
            this.changed.push(Date.now());
            this.onChanged(this);
          } else if (/^event: ?alive$/m.test(event)) this.alive.push(Date.now());
        }
        const { value, done } = await reader.read();
        if (done) break;
        text += value;
      }
    } catch {
      // 우리가 닫았거나 끊겼다
    }
    if (!this.stop.signal.aborted) {
      this.lost.push(Date.now());
      this.again();
    }
  }

  async again() {
    for (;;) {
      await sleep(RETRY);
      if (this.closed) return;
      try {
        return await this.open();
      } catch {
        this.failed++;
      }
    }
  }

  close() {
    this.closed = Date.now();
    this.stop?.abort();
  }
}

/** 단계에 맞춰 열고 닫는다 */
async function mix() {
  const START = Number(process.env.START);
  const reloads = [];
  const reload = async (live) => {
    const from = Date.now();
    let ok = false;
    try {
      const res = await live.member.send('GET', `/api/trips/${live.tripId}`, undefined, { signal: AbortSignal.timeout(30_000) });
      const body = await res.json();
      ok = res.status === 200 && body.id === live.tripId && body.places.length >= data.size;
    } catch {
      ok = false;
    }
    reloads.push({ from, ms: Date.now() - from, ok });
  };
  const people = [
    ...data.edits.map((trip, i) => ({ live: new Live(members[trip.owner], trip.id, 'edit', reload), ...shift(p, 'edit', i) })),
    ...data.watchers.map((w, i) => ({ live: new Live(members[w.member], data.edits[w.trip].id, 'watch', reload), ...shift(p, 'watch', i) })),
  ];
  const until = (seconds) => sleep(Math.max(0, START + seconds * 1000 - Date.now()));
  await Promise.all(people.map(async ({ live, from, to }) => {
    // 고치기 전에 연결돼 있어야 첫 알림부터 셀 수 있다
    await until(from - 1);
    await live.open().catch(() => { live.failed++; return live.again(); });
    // 마지막 수정의 알림까지 받고 닫는다
    await until(to + p.ramp - 1);
    live.close();
  }));
  return { connections: people.map(({ live }) => live), reloads };
}

async function alone() {
  const member = members[data.together.members[0]];
  const place = (await member.must('GET', `/api/trips/${data.together.id}`)).places[0].id;
  const places = new Map([[data.together.id, place]]);
  for (const t of data.apart) places.set(t.id, (await members[t.member].must('GET', `/api/trips/${t.id}`)).places[0].id);
  // 고친 것 하나의 알림을 모두 받을 때까지 기다린다. 여행마다 하나씩 고치므로 어느 수정의 알림인지 틀릴 수 없다
  const change = async (who, tripId, lives) => {
    const before = lives.map((l) => l.changed.length);
    const from = Date.now();
    const memo = `실시간 ${from}`;
    const res = await who.send('PATCH', `/api/trips/${tripId}/places/${places.get(tripId)}`, { memo });
    const ok = res.status === 200 && (await res.json()).memo === memo;
    const to = Date.now();
    while (Date.now() < from + 10_000 && lives.some((l, i) => l.changed.length === before[i])) await sleep(1);
    return { from, to, ok, got: lives.map((l, i) => l.changed[before[i]] ?? null) };
  };

  const groups = [];
  for (const size of mode === 'full' ? [10, 50] : [10]) {
    // 같은 여행: 한 번 고치면 size개에 보낸다. 일행은 열 명이고, 모자라면 한 사람이 여러 창을 연 것으로 한다
    const same = Array.from({ length: size }, (_, i) => new Live(members[data.together.members[i % data.together.members.length]], data.together.id));
    // 서로 다른 여행: size개의 여행을 같은 때에 고치면 여행마다 하나씩 보낸다
    const apart = Array.from({ length: size }, (_, i) => new Live(members[data.apart[i].member], data.apart[i].id));
    for (const [name, lives, round] of [
      ['same', same, async () => [await change(member, data.together.id, same)]],
      ['apart', apart, () => Promise.all(apart.map((l) => change(l.member, l.tripId, [l])))],
    ]) {
      await Promise.all(lives.map((l) => l.open()));
      const rounds = [];
      for (let i = 0; i < p.rounds; i++) {
        rounds.push(await round());
        await sleep(200 + Math.random() * 400);
      }
      await sleep(1000);
      // 고친 수보다 많이 왔으면 한 번 고친 것을 두 번 알린 것이다
      const extra = lives.reduce((sum, l) => sum + l.changed.length, 0) - rounds.flat().reduce((sum, r) => sum + r.got.filter(Boolean).length, 0);
      groups.push({ name, size, rounds, extra });
      lives.forEach((l) => l.close());
      await sleep(500);
    }
  }

  // 끊었다가 다시 연결한다. 끊긴 동안의 알림은 오지 않는 것이 맞고, 다시 연결한 뒤의 것은 모두 와야 한다
  const again = [];
  for (let i = 0; i < 5; i++) {
    const lives = data.apart.slice(0, 20).map((t) => new Live(members[t.member], t.id));
    await Promise.all(lives.map((l) => l.open()));
    const before = await Promise.all(lives.map((l) => change(l.member, l.tripId, [l])));
    lives.forEach((l) => l.close());
    await sleep(300);
    const counts = lives.map((l) => l.changed.length);
    await Promise.all(lives.map((l) => l.member.send('PATCH', `/api/trips/${l.tripId}/places/${places.get(l.tripId)}`, { memo: `끊긴 동안 ${i}` }).then((r) => r.text())));
    await sleep(500);
    const ghosts = lives.filter((l, n) => l.changed.length !== counts[n]).length;
    const back = lives.map((l) => new Live(l.member, l.tripId));
    await Promise.all(back.map((l) => l.open()));
    const after = await Promise.all(back.map((l) => change(l.member, l.tripId, [l])));
    again.push({ before, ghosts, openMs: back.map((l) => l.opens[0].to - l.opens[0].from), after });
    back.forEach((l) => l.close());
    await sleep(300);
  }
  return { groups, again, edits: groups.flatMap((g) => g.rounds.flat()).length + again.length * 60 };
}

const result = kind === 'mix' ? await mix() : await alone();
const clean = (key, value) => (['member', 'onChanged', 'stop'].includes(key) ? undefined : value);
writeFileSync(`/out/live-${kind}.json`, JSON.stringify(result, clean));
console.log(`${kind} 끝`);
process.exit(0);
