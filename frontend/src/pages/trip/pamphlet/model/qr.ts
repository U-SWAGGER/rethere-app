// 주소를 QR 코드로 바꾼다(#230). 팜플렛의 짧은 주소만 넣어서 크기는 버전 4(33칸), 오류 보정은 L, 마스크는 0 하나로 정했다

export const QR_SIZE = 33;
const DATA = 80;
const CHECK = 20;
// shortcut: 78바이트까지만 담는다. 더 긴 주소가 필요하면 버전을 고르게 바꾼다
const BYTES_MAX = DATA - 2;
// 오류 보정 L과 마스크 0을 적는 정해진 값
const FORMAT = '111011111000100';

const EXP: number[] = [];
const LOG: number[] = [];
for (let i = 0, x = 1; i < 255; i++) {
  EXP[i] = x;
  LOG[x] = i;
  x = x < 128 ? x * 2 : (x * 2) ^ 0x11d;
}
const times = (a: number, b: number) => (a && b ? EXP[(LOG[a]! + LOG[b]!) % 255]! : 0);

/** 리드 솔로몬 오류 보정 값 */
function check(data: number[]) {
  let by = [1];
  for (let i = 0; i < CHECK; i++) by = [...by, 0].map((v, k) => v ^ (k ? times(by[k - 1]!, EXP[i]!) : 0));
  const rest = [...data, ...Array<number>(CHECK).fill(0)];
  for (let i = 0; i < data.length; i++) {
    const lead = rest[i]!;
    by.forEach((v, k) => (rest[i + k]! ^= times(v, lead)));
  }
  return rest.slice(data.length);
}

/** 줄마다 검은 칸이면 true다. 주소가 너무 길면 null이다 */
export function qr(text: string): boolean[][] | null {
  const bytes = [...new TextEncoder().encode(text)];
  if (bytes.length > BYTES_MAX) return null;

  // 방식(4) 4비트, 길이 8비트, 글자, 끝 4비트라서 반 바이트씩 밀린다
  const half = [4, bytes.length >> 4, bytes.length & 15, ...bytes.flatMap((b) => [b >> 4, b & 15]), 0];
  const data = Array.from({ length: half.length / 2 }, (_, i) => half[i * 2]! * 16 + half[i * 2 + 1]!);
  for (let i = 0; data.length < DATA; i++) data.push(i % 2 ? 0x11 : 0xec);
  const bits = [...data, ...check(data)].map((b) => b.toString(2).padStart(8, '0')).join('');

  // 자리를 찾는 무늬. 세 모서리의 큰 네모, 오른쪽 아래의 작은 네모, 점선이다
  const last = QR_SIZE - 7;
  const mark = (r: number, c: number): boolean | undefined => {
    for (const [y, x] of [[0, 0], [0, last], [last, 0]] as const) {
      const far = Math.max(Math.abs(r - y - 3), Math.abs(c - x - 3));
      if (far <= 4) return far !== 2 && far !== 4;
    }
    const far = Math.max(Math.abs(r - 26), Math.abs(c - 26));
    if (far <= 2) return far !== 1;
    if (r === 6 || c === 6) return (r + c) % 2 === 0;
    return undefined;
  };
  const grid = Array.from({ length: QR_SIZE }, (_, r) => Array.from({ length: QR_SIZE }, (_, c) => mark(r, c)));

  [...FORMAT].forEach((bit, i) => {
    const on = bit === '1';
    const near = i < 6 ? i : i < 8 ? i + 1 : 0;
    if (i < 8) grid[8]![near] = on;
    else grid[i === 8 ? 7 : 14 - i]![8] = on;
    if (i < 7) grid[QR_SIZE - 1 - i]![8] = on;
    else grid[8]![QR_SIZE - 15 + i] = on;
  });
  grid[QR_SIZE - 8]![8] = true;

  // 오른쪽 아래부터 두 칸씩 위아래로 오가며 채운다. 6번 세로줄은 점선이라 건너뛴다
  let n = 0;
  let up = true;
  for (let right = QR_SIZE - 1; right > 0; right -= 2) {
    if (right === 6) right--;
    for (let i = 0; i < QR_SIZE; i++) {
      const r = up ? QR_SIZE - 1 - i : i;
      for (const c of [right, right - 1]) {
        if (grid[r]![c] === undefined) grid[r]![c] = (bits[n++] === '1') !== ((r + c) % 2 === 0);
      }
    }
    up = !up;
  }
  return grid as boolean[][];
}
