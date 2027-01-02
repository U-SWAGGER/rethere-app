import { useState } from 'react';
import { Link } from 'react-router';
import type { WorkPlace } from '@/shared/api';
import { Icon } from '@/shared/ui';
import styles from './DayPick.module.css';

const SEA = 2; // 영진해변
const MOUNTAIN = 5; // 월정사 전나무 숲길

const focus = (el: HTMLElement | null) => el?.focus();

// 오늘의 한 판. 데모는 커뮤니티의 투표로 가지만 우리는 투표를 받지 않는다. 고르면 그 장소로 간다 (#380)
export default function DayPick({ places }: { places: WorkPlace[] }) {
  const [open, setOpen] = useState(false);
  const mountain = places.find((p) => p.id === MOUNTAIN);
  const sea = places.find((p) => p.id === SEA);
  if (!mountain || !sea) return null;

  return (
    <section className={styles.band} aria-label="오늘의 한 판">
      {/* 영사기. 새로 그렸다 */}
      <svg className={styles.camera} viewBox="0 0 232 148" preserveAspectRatio="xMinYMax meet" aria-hidden="true">
        <g className={styles.body}>
          <circle cx="146" cy="44" r="22" />
          <circle cx="110" cy="58" r="15" />
          <path d="M98 74h66q5 0 5 5v34q0 5-5 5H98q-5 0-5-5V79q0-5 5-5zM93 84 64 76v34l29-8zM169 86h16v14h-16zM118 118h26l20 30H98z" />
        </g>
        <g className={styles.hole}>
          {[0, 72, 144, 216, 288].map((deg) => (
            <circle key={deg} cx="146" cy="32" r="4.5" transform={`rotate(${deg} 146 44)`} />
          ))}
          <circle cx="110" cy="58" r="4" />
        </g>
      </svg>
      <div className={styles.text}>
        <span>오늘의 한 판</span>
        <h2>하루만 떠난다면 어디로 갈래요?</h2>
        <p>산 vs 바다</p>
      </div>
      <div className={styles.choice}>
        {!open && (
          <button type="button" onClick={() => setOpen(true)}>
            골라 보기
            <Icon name="arrow-right" size={17} stroke={1.5} />
          </button>
        )}
        {open && (
          <>
            {/* 누른 단추가 사라지므로 첫 선택지로 초점을 옮긴다 */}
            <Link to={`/places/${mountain.id}`} ref={focus}>
              산, {mountain.name}
            </Link>
            <Link to={`/places/${sea.id}`}>바다, {sea.name}</Link>
          </>
        )}
      </div>
    </section>
  );
}
