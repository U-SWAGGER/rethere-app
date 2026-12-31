import { useEffect, useRef, useState } from 'react';
import { fitSpots } from '@/features/show-map';
import type { OpenMap } from '@/features/show-map';
import { groupPins } from '../lib/groupPins';
import { onPress, pinButton } from './pin';
import type { Pin } from './pin';
import PinLayer from './PinLayer';

type Props = { open: OpenMap; pins: Pin[]; selected?: number; onSelect: (placeId: number) => void };

// 겹치는 핀을 묶어서 수를 보여준다. 누르면 묶인 곳이 다 보이게 확대한다
export default function GroupedPins({ open, pins, selected, onSelect }: Props) {
  const { map, maps } = open;
  const [zoom, setZoom] = useState(() => map.getZoom());

  useEffect(() => {
    const zoomed = maps.Event.addListener(map, 'zoom_changed', () => setZoom(map.getZoom()));
    return () => maps.Event.removeListener(zoomed);
  }, []);

  const groups = groupPins(pins, zoom, selected);
  return (
    <>
      <PinLayer open={open} pins={groups.filter((g) => g.length === 1).map((g) => g[0])} selected={selected} onSelect={onSelect} />
      {groups
        .filter((g) => g.length > 1)
        .map((g) => (
          <Group key={g.map((p) => p.placeId).join()} open={open} pins={g} onSelect={onSelect} />
        ))}
    </>
  );
}

function Group({ open, pins, onSelect }: Omit<Props, 'selected'>) {
  const pick = useRef(onSelect);
  pick.current = onSelect;

  useEffect(() => {
    const { map, maps } = open;
    const el = pinButton(`촬영지 ${pins.length}곳, 눌러서 크게 보기`, { badge: pins.length });
    const mean = (of: (p: Pin) => number) => pins.reduce((sum, p) => sum + of(p), 0) / pins.length;
    const marker = new maps.Marker({
      map,
      position: new maps.LatLng(mean((p) => p.latitude), mean((p) => p.longitude)),
      icon: { content: el },
    });
    marker.setZIndex(1);
    onPress(open, marker, el, () => {
      // 끝까지 확대해도 겹치면 하나씩 고른다. 고른 것은 묶음에서 빠지므로 다시 누르면 다음 것이다
      if (groupPins(pins, map.getZoom() >= 19 ? map.getZoom() : 19).length === 1) pick.current(pins[0].placeId);
      else fitSpots(open, pins, 19, 64);
    });
    return () => marker.setMap(null);
  }, []);

  return null;
}
