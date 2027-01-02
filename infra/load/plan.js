// 몇 명이 무엇을 얼마 동안 하는지. k6와 Node가 함께 읽는다. 그래서 둘 다 아는 문법만 쓴다
//
// 비율은 실제 이용 통계가 없어서 정한 처음의 가설이다: 구경하기 70%, 일정 고치기 20%, 함께 보기 10%
const split = (users) => {
  const edit = Math.round(users * 0.2);
  const watch = Math.max(1, Math.round(users * 0.1));
  return { users, edit, watch, browse: users - edit - watch };
};

// judge가 true인 단계만 합격을 판정한다. ramp는 사람 수를 바꾸는 시간이고 어느 단계에도 넣지 않는다
const MODES = {
  quick: { ramp: 10, rounds: 10, stages: [['warmup', 5, 20], ['10', 10, 60, true], ['30', 30, 60, true], ['50', 50, 60, true], ['100', 100, 60], ['recover', 10, 30]] },
  full: { ramp: 20, rounds: 40, stages: [['warmup', 5, 120], ['10', 10, 180, true], ['30', 30, 180, true], ['50', 50, 300, true], ['100', 100, 180], ['recover', 10, 120]] },
};

/** 단계마다 시작과 끝(초). 처음부터 센다 */
export function plan(mode) {
  const { ramp, rounds, stages } = MODES[mode];
  let at = 0;
  const all = stages.map(([name, users, seconds, judge = false]) => {
    const from = at + ramp;
    at = from + seconds;
    return { name, judge, seconds, rampFrom: from - ramp, from, to: at, ...split(users) };
  });
  return { mode, ramp, rounds, stages: all, seconds: at, maxEdit: Math.max(...all.map((s) => s.edit)), maxWatch: Math.max(...all.map((s) => s.watch)) };
}

/** 시작한 뒤 몇 초인지로 단계를 안다. 사람 수를 바꾸는 중이면 ramp다 */
export const stageAt = (p, seconds) => p.stages.find((s) => seconds >= s.from && seconds < s.to)?.name ?? 'ramp';

/** n번째(0부터) 사람이 있는 동안. 사람이 늘 때는 차례로 들어오고, 줄 때는 바로 그만둔다 */
export function shift(p, kind, n) {
  const mine = p.stages.filter((s) => s[kind] > n);
  const first = mine[0];
  const last = mine[mine.length - 1];
  const before = p.stages[p.stages.indexOf(first) - 1]?.[kind] ?? 0;
  const from = first.rampFrom + (p.ramp * (n - before)) / (first[kind] - before);
  return { from: Math.round(from * 10) / 10, to: last.to };
}

/** 함께 보는 사람 n이 여는 여행. 반은 모두 첫 여행을, 나머지는 서로 다른 여행을 연다 */
export const watchedTrip = (n) => (n % 2 === 0 ? 0 : (n + 1) / 2);

/** 합격 기준 (밀리초, 비율). 50명까지의 단계에서 본다 */
export const LIMITS = { browse: 500, edit: 1000, event: 2000, failed: 0.01 };
