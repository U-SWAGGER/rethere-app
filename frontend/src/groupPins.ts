type Spot = { placeId: number; latitude: number; longitude: number };

// 이보다 가까우면 핀이 겹쳐서 누르기 어렵다
const NEAR = 40;

/** 지도의 확대 정도에서 화면에 찍히는 자리. 웹 메르카토르다 */
function point({ latitude, longitude }: Spot, zoom: number) {
  const size = 256 * 2 ** zoom;
  const s = Math.sin((latitude * Math.PI) / 180);
  return { x: ((longitude + 180) / 360) * size, y: (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * size };
}

/** 화면에서 겹치는 핀을 묶는다. 고른 장소는 묶지 않고 따로 둔다. 하나뿐인 묶음은 보통 핀이다 */
export function groupPins<T extends Spot>(pins: T[], zoom: number, selected?: number): T[][] {
  const groups: { at: { x: number; y: number }; pins: T[] }[] = [];
  const alone: T[][] = [];
  for (const pin of pins) {
    if (pin.placeId === selected) {
      alone.push([pin]);
      continue;
    }
    const at = point(pin, zoom);
    const near = groups.find((g) => Math.hypot(g.at.x - at.x, g.at.y - at.y) < NEAR);
    if (near) near.pins.push(pin);
    else groups.push({ at, pins: [pin] });
  }
  return [...groups.map((g) => g.pins), ...alone];
}
