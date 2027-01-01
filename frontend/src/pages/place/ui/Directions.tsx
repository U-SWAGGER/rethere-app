import { useRef, useState } from 'react';
import { mapLinks, openApp, phoneOf } from '@/entities/place';
import type { MapTarget } from '@/entities/place';
import { Button, Dialog, Icon } from '@/shared/ui';
import styles from './Side.module.css';

// 길찾기 셋. 위치를 공개하는 곳에만 쓴다. 휴대폰의 네이버 지도는 앱을 연다
export function Directions({ place }: { place: MapTarget }) {
  const phone = phoneOf(navigator.userAgent);
  return (
    <nav className={styles.ways} aria-label="길찾기">
      {mapLinks(place, phone, window.location.origin).map((m) => (
        <a
          key={m.label}
          href={m.href}
          // 앱을 새 창에서 열면 빈 창이 남는다
          target={m.fallback ? undefined : '_blank'}
          rel="noopener noreferrer"
          onClick={(e) => {
            if (phone !== 'ios' || !m.fallback) return;
            e.preventDefault();
            openApp(m.href, m.fallback);
          }}
        >
          {m.label}
        </a>
      ))}
    </nav>
  );
}

// 좁은 화면의 "길찾기". 누르면 셋 가운데 고른다
export function DirectionsButton({ place }: { place: MapTarget }) {
  const ref = useRef<HTMLDialogElement>(null);
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button onClick={() => setOpen(true)}>
        <Icon name="map-pin" size={18} />
        길찾기
      </Button>
      {open && (
        <Dialog ref={ref} title="길찾기" sub="어느 지도로 볼까요?" onClose={() => setOpen(false)}>
          <Directions place={place} />
        </Dialog>
      )}
    </>
  );
}
