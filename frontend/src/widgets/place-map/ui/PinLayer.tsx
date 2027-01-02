import { useEffect, useRef } from 'react';
import { stateText } from '@/entities/place';
import type { OpenMap } from '@/features/show-map';
import type { NaverMarker } from '@/shared/lib';
import { onPress, pinButton } from './pin';
import type { Pin } from './pin';

type Props = { open: OpenMap; pins: Pin[]; selected?: number; onSelect: (placeId: number) => void };
type Shown = { marker: NaverMarker; el: HTMLElement };

// 핀을 지도에 찍는다. 지도를 움직여도 남아 있는 핀은 다시 만들지 않는다
export default function PinLayer({ open, pins, selected, onSelect }: Props) {
  const shown = useRef(new Map<number, Shown>());
  const pick = useRef(onSelect);
  pick.current = onSelect;

  useEffect(() => {
    const { map, maps } = open;
    const now = shown.current;
    const ids = new Set(pins.map((p) => p.placeId));
    for (const [id, { marker }] of now) {
      if (ids.has(id)) continue;
      marker.setMap(null);
      now.delete(id);
    }
    for (const p of pins) {
      if (now.has(p.placeId)) continue;
      const el = pinButton(`${p.name}, ${stateText(p)}`, { name: p.name });
      const marker = new maps.Marker({ map, position: new maps.LatLng(p.latitude, p.longitude), icon: { content: el } });
      // 이름이 옆의 핀에 가리지 않게 맨 위로 올린다
      const lift = () => marker.setZIndex(3);
      const drop = () => marker.setZIndex(el.dataset.on === 'true' ? 2 : 1);
      el.addEventListener('pointerenter', lift);
      el.addEventListener('focus', lift);
      el.addEventListener('pointerleave', drop);
      el.addEventListener('blur', drop);
      onPress(open, marker, el, () => pick.current(p.placeId));
      now.set(p.placeId, { marker, el });
    }
    for (const [id, { marker, el }] of now) {
      el.setAttribute('aria-pressed', String(id === selected));
      el.dataset.on = String(id === selected);
      marker.setZIndex(id === selected ? 2 : 1);
    }
  }, [pins, selected]);

  return null;
}
