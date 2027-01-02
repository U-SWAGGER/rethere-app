import type { WorkItem } from '@/shared/api';
import { aimAt, far, FRAME, front, HOLE, NEAR, near, REEL, sceneAt, wrap } from './filmPath';
import type { Cut } from './filmPath';

// 첫 자리의 필름을 canvas에 그린다 (#380). 움직임은 디자인 데모의 src/lib/film.js와 같다.
// 필름은 릴에서 풀려 고리를 돌아 앞으로 흐르고, 릴도 같은 만큼 돈다. 데모의 사진은 쓰지 않고 릴과 장면을 여기서 그린다
type Ctx = CanvasRenderingContext2D;
type Stop = [number, number];

const W = 1536;
const H = 900;
const TALL = 336; // 띠 한 장의 높이
const BACK = 200; // 뒷면 한 장의 높이
const SPEED = 0.06; // 1밀리초에 흐르는 길이
const REST = 2600; // 단추로 넘긴 뒤 쉬는 시간
const GAP = 30; // 그리는 간격
const FONT = '"Pretendard Variable", Pretendard, sans-serif';
const INK = '#3d2f29';
const PALE = '#efe6dd';
// 장면 자리의 색. 왼쪽 위와 오른쪽 아래
const TONES = [
  ['#85776b', '#473a32'],
  ['#8a7a63', '#4a3d30'],
  ['#7c7770', '#3f3a36'],
  ['#8d7264', '#4b372f'],
  ['#77796b', '#3e3d33'],
];
const BROWN = ['#b58d6e', '#a27c60', '#c09a7b'];

function sheet(width: number, height: number): Ctx {
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  return canvas.getContext('2d')!;
}

function box(x: Ctx, left: number, top: number, width: number, height: number, round: number) {
  x.beginPath();
  // 옛 사파리에는 roundRect가 없다
  if (x.roundRect) x.roundRect(left, top, width, height, round);
  else x.rect(left, top, width, height);
  x.fill();
}

const shade = (x: Ctx, x0: number, y0: number, x1: number, y1: number, stops: [number, string][]) => {
  const g = x.createLinearGradient(x0, y0, x1, y1);
  stops.forEach(([at, color]) => g.addColorStop(at, color));
  return g;
};

/** 글자를 칸에 맞는 크기로 정한다. 그래도 길면 자른다 */
function fit(x: Ctx, text: string, size: number, least: number, width: number): string {
  for (let s = size; s >= least; s -= 2) {
    x.font = `700 ${s}px ${FONT}`;
    if (x.measureText(text).width <= width) return text;
  }
  let short = text;
  while (short && x.measureText(`${short}…`).width > width) short = short.slice(0, -1);
  return `${short}…`;
}

/** 앞면. 장면을 한 줄로 이어 그린 띠다. 끝에는 처음 장면을 한 번 더 이어 둔다 */
function strip(works: WorkItem[], loop: number): HTMLCanvasElement {
  const x = sheet(loop + 200, TALL);
  const long = loop + 200;
  x.fillStyle = INK;
  x.fillRect(0, 0, long, TALL);
  for (let i = 0; i * FRAME < long; i++) {
    const left = i * FRAME + 11;
    const width = FRAME - 22;
    const work = works[i % works.length] as WorkItem | undefined;
    const [lit, dark] = TONES[(i % (loop / FRAME)) % TONES.length];
    x.fillStyle = shade(x, left, 48, left + width, 278, [
      [0, lit],
      [1, dark],
    ]);
    box(x, left, 48, width, 230, 4);
    // 창으로 들어온 듯한 빛
    const light = x.createRadialGradient(left + width * 0.72, 92, 10, left + width * 0.72, 92, 240);
    light.addColorStop(0, 'rgba(255,240,220,.3)');
    light.addColorStop(1, 'rgba(255,240,220,0)');
    x.fillStyle = light;
    x.fillRect(left, 48, width, 230);
    if (!work) continue;
    x.textAlign = 'center';
    x.lineJoin = 'round';
    x.font = `700 118px ${FONT}`;
    x.lineWidth = 2.6;
    x.strokeStyle = 'rgba(251,246,239,.9)';
    x.strokeText(String(work.year ?? '?'), left + width / 2, 186);
    x.fillStyle = '#fbf6ef';
    x.fillText(fit(x, work.title, 42, 26, width - 48), left + width / 2, 246);
  }
  for (let i = 0; i * HOLE < long; i++) {
    x.fillStyle = PALE;
    box(x, i * HOLE + 12, 15, 23, 23, 4);
    x.fillStyle = '#d5c7bc';
    box(x, i * HOLE + 12, 297, 23, 23, 4);
  }
  return x.canvas;
}

/** 뒷면. 고리의 앞쪽(low)은 아래의 구멍도 보인다 */
function back(loop: number, rail: number, holeY: number, holeH: number, low: boolean): HTMLCanvasElement {
  const long = loop + 200;
  const x = sheet(long, BACK);
  x.fillStyle = '#2f2622';
  x.fillRect(0, 0, long, BACK);
  for (let i = 0; i * FRAME < long; i++) {
    const left = i * FRAME + 12;
    const width = FRAME - 24;
    const tone = BROWN[i % BROWN.length];
    x.fillStyle = shade(x, left, 0, left + width, 0, [
      [0, tone],
      [0.3, '#cfab8b'],
      [0.42, tone],
      [1, '#8d6c55'],
    ]);
    x.fillRect(left, rail * BACK, width, (low ? 0.76 : 1) * BACK - rail * BACK);
  }
  x.fillStyle = '#e6dad0';
  for (let i = 0; i * HOLE < long; i++) {
    box(x, i * HOLE + 13, (holeY - holeH / 2) * BACK, 23, holeH * BACK, 4);
    if (low) box(x, i * HOLE + 13, 0.815 * BACK, 23, 0.125 * BACK, 4);
  }
  return x.canvas;
}

/** 움직이지 않는 것. 그림자, 감긴 필름, 릴의 판 */
function still(f: number): HTMLCanvasElement {
  const x = sheet(W * f, H * f);
  const reset = () => x.setTransform(f, 0, 0, f, 0, 0);
  // 흐린 그림자만 남기려고 모양은 그림 밖에 그린다. filter는 사파리에 없다
  const cast = (blur: number, alpha: number, draw: () => void) => {
    x.save();
    x.setTransform(f, 0, 0, f, -4000, 0);
    x.shadowColor = `rgba(120,82,66,${alpha})`;
    x.shadowBlur = blur * f;
    x.shadowOffsetX = 4000;
    x.fillStyle = '#000';
    x.beginPath();
    draw();
    x.fill();
    x.restore();
  };
  // 바닥에 누운 띠의 그림자
  cast(30, 0.27, () => {
    x.moveTo(30, 730);
    x.bezierCurveTo(60, 690, 160, 640, 300, 640);
    x.lineTo(1380, 560);
    x.bezierCurveTo(1450, 590, 1440, 660, 1370, 670);
    x.bezierCurveTo(1000, 720, 560, 790, 300, 850);
    x.bezierCurveTo(140, 890, 20, 850, 30, 730);
  });
  // 고리와 릴의 그림자
  cast(22, 0.27, () => {
    x.ellipse(1120, 190, 104, 128, 0.5, 0, 7);
  });
  cast(40, 0.4, () => {
    x.ellipse(1560, 440, 190, 180, 0, 0, 7);
  });

  const plate = (drop: number, r: number) => {
    x.setTransform(REEL[0] * f, REEL[1] * f, REEL[2] * f, REEL[3] * f, REEL[4] * f, (REEL[5] + drop) * f);
    x.beginPath();
    x.arc(0, 0, r, 0, 7);
    reset();
  };
  // 릴로 들어가는 필름
  reset();
  x.fillStyle = shade(x, 1180, 0, 1330, 120, [
    [0, '#2c2420'],
    [0.5, '#4a3a31'],
    [1, '#1d1714'],
  ]);
  x.beginPath();
  x.moveTo(1226, 0);
  x.bezierCurveTo(1212, 60, 1196, 100, 1190, 160);
  x.lineTo(1330, 262);
  x.bezierCurveTo(1300, 180, 1246, 90, 1236, 0);
  x.fill();
  // 겹겹이 감긴 필름. 아래에서 위로 쌓는다
  for (let drop = 176; drop >= 8; drop -= 4) {
    plate(drop, 0.955);
    x.fillStyle = drop % 16 === 0 ? '#4a3429' : drop % 12 === 0 ? '#3a2c25' : '#201916';
    x.fill();
  }
  // 판의 두께와 윗면
  for (let drop = 13; drop > 0; drop -= 1) {
    plate(drop, 1);
    x.fillStyle = drop > 9 ? '#75685f' : '#b5a79c';
    x.fill();
  }
  plate(0, 1);
  x.fillStyle = shade(x, 1270, 20, 1536, 330, [
    [0, '#e9dfd6'],
    [0.35, '#cdc0b5'],
    [0.6, '#e2d7cd'],
    [1, '#b9aba0'],
  ]);
  x.fill();
  for (const [r, width, color] of [
    [0.985, 2.4, 'rgba(255,250,244,.75)'],
    [0.93, 1.6, 'rgba(110,92,80,.4)'],
    [0.915, 1.6, 'rgba(255,250,244,.6)'],
  ] as const) {
    plate(0, r);
    x.lineWidth = width;
    x.strokeStyle = color;
    x.stroke();
  }
  return x.canvas;
}

/** 릴에서 도는 부분. 판에 뚫린 구멍 다섯과 가운데 축이다. 반지름 1이 200픽셀이다 */
function wheel(): HTMLCanvasElement {
  const R = 200;
  const x = sheet(R * 2, R * 2);
  const hole = (r: number, squash: number) => {
    x.beginPath();
    x.ellipse(0, 0, r, r * squash, 0, 0, 7);
  };
  for (let i = 0; i < 5; i++) {
    x.setTransform(1, 0, 0, 1, R, R);
    x.rotate((i * 2 * Math.PI) / 5);
    x.translate(112, 0);
    hole(54, 1.08);
    x.fillStyle = '#9c8d82';
    x.fill();
    x.lineWidth = 4;
    x.strokeStyle = '#f2e9e0';
    x.stroke();
    hole(47, 1.08);
    x.fillStyle = '#2b2420';
    x.fill();
    // 안에 보이는 감긴 필름의 결
    x.save();
    x.clip();
    x.lineWidth = 1.5;
    for (let r = 62; r < 170; r += 7) {
      x.beginPath();
      x.arc(-112, 0, r, 0, 7);
      x.strokeStyle = r % 3 ? 'rgba(150,122,104,.32)' : 'rgba(0,0,0,.4)';
      x.stroke();
    }
    x.restore();
  }
  x.setTransform(1, 0, 0, 1, R, R);
  hole(50, 1);
  x.fillStyle = '#9c8d82';
  x.fill();
  x.lineWidth = 3;
  x.strokeStyle = '#f2e9e0';
  x.stroke();
  hole(43, 1);
  x.fillStyle = '#1f1815';
  x.fill();
  return x.canvas;
}

/** 띠 한 장을 길의 조각마다 기울여 붙인다 */
function lay(x: Ctx, f: number, path: Cut[], tape: HTMLCanvasElement, off: number, loop: number, after?: (px: number, width: number) => void) {
  const tall = tape.height;
  for (const [px, py, qx, qy, s, nx, ny, ns] of path) {
    const width = (ns - s) * HOLE;
    const a = (nx - px) / width;
    const b = (ny - py) / width;
    x.setTransform(a * f, b * f, ((qx - px) / tall) * f, ((qy - py) / tall) * f, px * f, py * f);
    // 조각 사이에 실금이 보이지 않게 조금 겹친다
    const z = width + Math.min(5, 1.2 / Math.max(Math.hypot(a, b), 0.08));
    x.drawImage(tape, wrap(s * HOLE + off, loop), 0, z, tall, 0, 0, z, tall);
    after?.(px, width);
  }
}

export type Film = { step: (by: number) => void; stop: () => void };

/** 필름을 그리기 시작한다. playing이 참인 동안 저절로 흐르고, 가운데의 장면이 바뀌면 note를 부른다 */
export function startFilm(canvas: HTMLCanvasElement, works: WorkItem[], playing: () => boolean, note: (i: number) => void): Film {
  const g = canvas.getContext('2d')!;
  const f = canvas.width / W;
  const count = works.length || 3;
  const loop = FRAME * count;
  const calm = matchMedia('(prefers-reduced-motion: reduce)');
  const turned = sheet(canvas.width, canvas.height);
  let tapes: { front: HTMLCanvasElement; near: HTMLCanvasElement; far: HTMLCanvasElement } | undefined;
  let base: HTMLCanvasElement;
  let disc: HTMLCanvasElement;
  let off = 0;
  let aim: number | undefined;
  let rest = 0;
  let last = 0;
  let scene = -1;
  let raf = 0;

  // 고리는 따로 그린 뒤 어둡기를 입혀 얹는다
  const curl = (path: Cut[], tape: HTMLCanvasElement, x0: number, x1: number, stops: Stop[]) => {
    turned.setTransform(1, 0, 0, 1, 0, 0);
    turned.globalCompositeOperation = 'source-over';
    turned.clearRect(0, 0, canvas.width, canvas.height);
    lay(turned, f, path, tape, off, loop);
    turned.setTransform(f, 0, 0, f, 0, 0);
    turned.globalCompositeOperation = 'source-atop';
    turned.fillStyle = shade(turned, x0, 0, x1, 0, stops.map(([at, dark]) => [at, `rgba(34,24,20,${dark})`]));
    turned.fillRect(x0 - 40, 0, x1 - x0 + 80, 420);
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.drawImage(turned.canvas, 0, 0);
  };

  const draw = () => {
    if (!tapes) return;
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.clearRect(0, 0, canvas.width, canvas.height);
    g.drawImage(base, 0, 0);
    g.setTransform(REEL[0] * f, REEL[1] * f, REEL[2] * f, REEL[3] * f, REEL[4] * f, REEL[5] * f);
    g.rotate(off * 0.0034);
    g.drawImage(disc, -1, -1, 2, 2);
    curl(far, tapes.far, 1120, 1216, [[0, 0.55], [0.28, 0.16], [0.62, 0.06], [1, 0.6]]);
    curl(near, tapes.near, 1096, 1440, [[0, 0.62], [0.1, 0.3], [0.2, 0.06], [0.32, 0.05], [0.52, 0.42], [0.7, 0.74], [1, 0.84]]);
    g.setTransform(f, 0, 0, f, 0, 0);
    g.beginPath();
    NEAR.forEach((p) => g.lineTo(p[0], p[1]));
    g.lineWidth = 1.6;
    g.lineJoin = 'round';
    g.strokeStyle = 'rgba(176,160,150,.7)';
    g.stroke();
    // 양 끝은 둥글게 말려서 어둡다
    lay(g, f, front, tapes.front, off, loop, (px, width) => {
      const dark = Math.max(0, 1 - (px - 91) / 60, 1 - (1437 - px) / 46);
      if (!dark) return;
      g.fillStyle = `rgba(30,22,18,${dark * 0.55})`;
      g.fillRect(0, 0, width, TALL);
    });
  };

  const mark = () => {
    const now = sceneAt(off, count);
    if (now !== scene) note((scene = now));
  };

  const tick = (now: number) => {
    raf = requestAnimationFrame(tick);
    if (!tapes || now - last < GAP) return;
    const past = Math.min(80, now - last);
    last = now;
    if (aim !== undefined) {
      off = calm.matches || Math.abs(aim - off) < 0.6 ? aim : off + (aim - off) * Math.min(1, past * 0.0062);
      if (off === aim) {
        aim = undefined;
        rest = now + REST;
      }
    } else {
      // 화면 밖으로 지나간 동안은 쉰다
      if (!playing() || now < rest || canvas.getBoundingClientRect().bottom < 0) return;
      off += past * SPEED;
    }
    mark();
    draw();
  };

  const text = works.map((w) => w.title + (w.year ?? '?')).join('');
  // 글꼴을 받기 전에 그리면 다른 글꼴로 굳는다. 받지 못해도 그린다
  let dead = false;
  document.fonts
    .load(`700 42px ${FONT}`, text || ' ')
    .catch(() => {})
    .then(() => {
      if (dead) return;
      base = still(f);
      disc = wheel();
      tapes = { front: strip(works, loop), near: back(loop, 0.31, 0.155, 0.15, true), far: back(loop, 0.45, 0.27, 0.32, false) };
      mark();
      draw();
    });
  raf = requestAnimationFrame(tick);

  return {
    step: (by) => {
      aim = aimAt(aim ?? off, by);
    },
    stop: () => {
      dead = true;
      cancelAnimationFrame(raf);
    },
  };
}
