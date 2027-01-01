import type { OpenMap } from '@/features/show-map';
import type { MapPin } from '@/shared/api';
import type { NaverMarker } from '@/shared/lib';
import styles from './Pin.module.css';

export type Pin = Pick<MapPin, 'placeId' | 'name' | 'latitude' | 'longitude' | 'visitState' | 'access'>;

// 끝이 좌표를 가리키는 물방울과 카메라. 디자인 데모의 그림이다
const DROP = `<svg width="44" height="54" viewBox="0 0 44 54" aria-hidden="true">
<path d="M22 50C17 42 5 33 5 20a17 17 0 0 1 34 0c0 13-12 22-17 30z" stroke-width="3" stroke-linejoin="round"/>
<path transform="translate(10 7.5)" d="M8.2 8.3a2.3 2.3 0 1 0-.1 0zM13.9 8.3a2.3 2.3 0 1 0-.1 0zM6 9.2h9.2a1 1 0 0 1 1 1v1.3l2.6-1.4v5l-2.6-1.4v1.1a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-4.6a1 1 0 0 1 1-1z"/>
</svg>`;

/** 핀 하나의 단추. 여러 곳을 묶었으면 badge에 수를 적고, 이름이 있으면 마우스를 올리거나 고를 때 나온다 */
export function pinButton(label: string, { name, badge }: { name?: string; badge?: number }) {
  const el = document.createElement('button');
  el.type = 'button';
  el.className = styles.pin;
  el.innerHTML = DROP;
  el.setAttribute('aria-label', label);
  if (name) {
    const text = document.createElement('span');
    text.textContent = name;
    el.append(text);
  }
  if (badge) {
    const count = document.createElement('b');
    count.textContent = String(badge);
    el.append(count);
  }
  return el;
}

/** 마우스, 손가락, 키보드로 누른 것을 모두 받는다 */
export function onPress({ maps }: OpenMap, marker: NaverMarker, el: HTMLElement, run: () => void) {
  maps.Event.addListener(marker, 'click', run);
  // 키보드로 누른 클릭에는 마우스 자리가 없어서 지도 안에서 오류가 난다. 클릭이 되기 전에 여기서 끝낸다
  el.addEventListener('keydown', (e) => {
    if (e.key !== 'Enter' && e.key !== ' ') return;
    e.preventDefault();
    e.stopPropagation();
    run();
  });
}
