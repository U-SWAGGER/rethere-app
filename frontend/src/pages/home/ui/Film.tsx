import { useEffect, useRef, useState } from 'react';
import type { WorkItem } from '@/shared/api';
import { Icon } from '@/shared/ui';
import { startFilm } from '../model/film';
import type { Film as Running } from '../model/film';
import styles from './Hero.module.css';

const MOST = 5;
// 움직임을 줄이도록 설정한 기기에서는 멈춘 채로 시작한다
const moves = () => !matchMedia('(prefers-reduced-motion: reduce)').matches;
const wide = () => innerWidth > 700;

/** no는 가운데에 있는 장면의 번호다. 바뀌면 onScene으로 알린다 */
type Props = { works?: WorkItem[]; no: number; onScene: (no: number) => void };

// 릴에서 풀려 나오는 필름과 넘기는 단추
export default function Film({ works, no, onScene }: Props) {
  const canvas = useRef<HTMLCanvasElement>(null);
  const film = useRef<Running>(null);
  const [on, setOn] = useState(moves);
  const playing = useRef(on);
  const [big] = useState(wide);
  const scenes = works?.slice(0, MOST) ?? [];

  useEffect(() => {
    const now = startFilm(canvas.current!, works?.slice(0, MOST) ?? [], () => playing.current, onScene);
    film.current = now;
    return now.stop;
  }, [works, onScene]);

  const flip = () => {
    playing.current = !on;
    setOn(!on);
  };

  return (
    <>
      <div className={styles.art}>
        {/* 같은 작품의 링크가 아래에 있어서 화면 낭독기에는 읽히지 않게 한다 */}
        <canvas ref={canvas} width={big ? 1536 : 1024} height={big ? 900 : 600} aria-hidden="true" />
      </div>
      {scenes.length > 0 && (
        <div className={styles.reel} role="group" aria-label="필름 장면">
          <span aria-label={`${scenes[no]?.title}, ${scenes.length}편 중 ${no + 1}번째`} role="img">
            {String(no + 1).padStart(2, '0')} / {String(scenes.length).padStart(2, '0')}
          </span>
          <button type="button" aria-label="앞 장면" onClick={() => film.current?.step(-1)}>
            <Icon name="chevron-left" size={20} stroke={1.6} />
          </button>
          <button type="button" aria-label="다음 장면" onClick={() => film.current?.step(1)}>
            <Icon name="chevron-right" size={20} stroke={1.6} />
          </button>
          <button type="button" aria-label={on ? '필름 멈추기' : '필름 움직이기'} onClick={flip}>
            <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true">
              {on ? (
                <path d="M8.5 5v14M15.5 5v14" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
              ) : (
                <path d="M8 5.2v13.6L19 12z" fill="currentColor" />
              )}
            </svg>
          </button>
        </div>
      )}
    </>
  );
}
