type Spot = { placeId: number; latitude: number; longitude: number };

// 이보다 가까우면 핀이 겹쳐서 누르기 어렵다
const NEAR = 40;

/** 지도의 확대 정도에서 화면에 찍히는 자리. 웹 메르카토르다 */
function point({ latitude, longitude }: Spot, zoom: number) {
  const size = 256 * 2 ** zoom;
  const s = Math.sin((latitude * Math.PI) / 180);
  return { x: ((longitude + 180) / 360) * size, y: (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * size };
}

type Group<T> = { x: number; y: number; pins: T[] };

/**
 * 화면에서 겹치는 핀을 묶는다. 고른 장소는 묶지 않고 따로 둔다. 하나뿐인 묶음은 보통 핀이다.
 * 묶음은 묶인 곳의 가운데에 찍으므로(GroupedPins), 거리도 가운데끼리 잰다. 묶고 나서 옮겨 간 자리가 다른 묶음과 가까우면 또 묶는다
 */
export function groupPins<T extends Spot>(pins: T[], zoom: number, selected?: number): T[][] {
  const groups: Group<T>[] = [];
  const put = (g: Group<T>) => {
    const i = groups.findIndex((o) => Math.hypot(o.x - g.x, o.y - g.y) < NEAR);
    if (i < 0) {
      groups.push(g);
      return;
    }
    const [o] = groups.splice(i, 1);
    const all = [...o.pins, ...g.pins];
    const mean = (a: number, b: number) => (a * o.pins.length + b * g.pins.length) / all.length;
    put({ x: mean(o.x, g.x), y: mean(o.y, g.y), pins: all });
  };
  for (const pin of pins) if (pin.placeId !== selected) put({ ...point(pin, zoom), pins: [pin] });
  return [...groups.map((g) => g.pins), ...pins.filter((p) => p.placeId === selected).map((p) => [p])];
}
