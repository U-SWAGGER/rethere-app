import { useLayoutEffect, useRef, useState } from 'react';
import { toSheets } from './pamphlet';
import type { PamphletDay, Row } from './pamphlet';

/** 글꼴을 받은 뒤 줄의 높이를 재서 장을 나눈다. 재기 전에는 undefined다 */
export function useSheets(days: PamphletDay[]) {
  const ref = useRef<HTMLDivElement>(null);
  const [sheets, setSheets] = useState<Row[][]>();
  // 부모가 다시 그려져도 일정이 같으면 다시 재지 않는다
  const content = JSON.stringify(days);

  useLayoutEffect(() => {
    let open = true;
    const box = ref.current!;
    // 자리를 한 번 셈해야 쓰는 글꼴을 받기 시작한다
    void box.offsetHeight;
    document.fonts.ready.then(() => {
      if (!open) return;
      // 소수점 아래는 버려져서 1을 더한다
      const stops = [...box.querySelectorAll<HTMLElement>('[data-stop]')].map((el) => el.offsetHeight + 1);
      const list: PamphletDay[] = JSON.parse(content);
      setSheets(
        toSheets(
          list,
          new Map(list.flatMap((d) => d.places).map((p, i) => [p.id, stops[i]!])),
          box.querySelector('[data-body]')!.clientHeight,
        ),
      );
    });
    return () => {
      open = false;
    };
  }, [content]);

  return [sheets, ref] as const;
}
