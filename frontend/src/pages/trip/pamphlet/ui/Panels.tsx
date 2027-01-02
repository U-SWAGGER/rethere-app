import type { ReactNode } from 'react';
import { pinSpots } from '../model/pamphlet';
import type { Row } from '../model/pamphlet';
import { qr, QR_SIZE } from '../model/qr';
import type { Works } from '../model/useWorks';
import styles from './Pamphlet.module.css';

// 칸을 넘지 않는 길이. 넘는 이름은 순서 그림에 번호로 적는다
const PIN_NAME_MAX = 16;
// 날마다 색이 다르다. 다섯 가지를 돌려 쓴다
const DAY_COLORS = [styles.day1, styles.day2, styles.day3, styles.day4, styles.day5];
const dayColor = (day: number) => DAY_COLORS[(day - 1) % DAY_COLORS.length];

// 바탕 그림은 디자인 시안에서 글자를 지운 것이다. 로고와 영문 제목은 그림에 들어 있다
export function Side({ label, art, children }: { label: string; art: string; children: ReactNode }) {
  return (
    <>
      <p className={`${styles.noPrint} ${styles.label}`}>{label}</p>
      <div className={styles.fit}>
        <div className={styles.side}>
          <img className={styles.art} src={art} alt="" />
          {children}
        </div>
      </div>
    </>
  );
}

export const Head = ({ title, text }: { title: string; text: string }) => (
  <>
    <p className={styles.spoken}>{title}</p>
    <p className={styles.sub}>{text}</p>
  </>
);

export function MemoPanel({ memo, contact, tripId }: { memo: string; contact: string; tripId: number }) {
  return (
    <div className={`${styles.panel} ${styles.memo}`}>
      <Head title="MEMO" text="여행의 순간을 기록해요." />
      <p className={styles.paper}>{memo.trim() && memo}</p>
      <TripCode tripId={tripId} />
      <p className={styles.contactHead}>비상 연락처</p>
      <p className={contact.length > 18 ? `${styles.contact} ${styles.small}` : styles.contact}>{contact}</p>
    </div>
  );
}

// 네 모서리가 안으로 파인 카드
const FRAME =
  'M10.5 .5H329.5A10 10 0 0 0 339.5 10.5V121.5A10 10 0 0 0 329.5 131.5H10.5A10 10 0 0 0 .5 121.5V10.5A10 10 0 0 0 10.5 .5z';

export function PickPanel({ rows, works }: { rows: Row[]; works: Works | undefined }) {
  return (
    <div className={`${styles.panel} ${styles.pick}`}>
      <Head title="RE:THERE PICK" text="지금, 이 순간을 더 특별하게." />
      {rows.map(({ no, place }) => {
        const work = works?.get(place!.placeId!);
        return (
          <div key={no} className={styles.card}>
            <svg viewBox="0 0 340 132" aria-hidden="true">
              <path className={styles.frame} d={FRAME} />
              <path fill="none" stroke="var(--color-pamphlet-rule)" d="M72.5 15V117" />
              <path fill="var(--color-pamphlet-star)" d="M316 20Q316.6 28.4 324 29Q316.6 29.6 316 38Q315.4 29.6 308 29Q315.4 28.4 316 20z" />
            </svg>
            <b className={styles.number} aria-hidden="true">
              {String(no).padStart(2, '0')}
            </b>
            <div className={styles.story}>
              <p className={place!.name.length > 9 ? styles.long : undefined}>{place!.name}</p>
              {work && <span className={styles.work}>{work.title}</span>}
              {work?.scene && <span className={styles.scene}>{work.scene}</span>}
            </div>
          </div>
        );
      })}
    </div>
  );
}

export function Day({ head: { day, date, free }, stops }: { head: Row; stops: Row[] }) {
  return (
    <div className={`${styles.day} ${dayColor(day)}`}>
      <p className={styles.dayHead}>
        Day {String(day).padStart(2, '0')} <span>{date}</span>
      </p>
      {free && <p className={`${styles.stop} ${styles.free}`}>자유 시간</p>}
      {stops.map(({ place }) => (
        <p key={place!.id} className={styles.stop} data-stop>
          {place!.name}
        </p>
      ))}
    </div>
  );
}

// 메모 칸 아래의 QR. 보기 링크가 아니라 일정 화면의 주소라서, 종이를 주운 사람은 볼 수 없다
function TripCode({ tripId }: { tripId: number }) {
  const cells = qr(`${location.origin}/trips/${tripId}`);
  if (!cells) return null;
  return (
    <div className={styles.qr}>
      <svg viewBox={`-4 -4 ${QR_SIZE + 8} ${QR_SIZE + 8}`} role="img" aria-label="일정으로 가는 QR 코드">
        <path
          fill="var(--color-ink)"
          d={cells.flatMap((row, y) => row.map((on, x) => (on ? `M${x} ${y}h1v1h-1z` : ''))).join('')}
        />
      </svg>
      <p>우리 일정 바로가기</p>
    </div>
  );
}

const PIN = 'M0 0c-1-2.1-2.7-3-2.7-4.5a2.7 2.7 0 0 1 5.4 0c0 1.5-1.7 2.4-2.7 4.5zm0-3.3a1.2 1.2 0 1 0 0-2.4 1.2 1.2 0 0 0 0 2.4z';

// 가는 순서를 그린 그림이다. 진짜 지도가 아니라서 좌표와 방위를 쓰지 않는다
export function MapPanel({ rows }: { rows: Row[] }) {
  const stops = rows.filter((r) => r.place);
  const spots = pinSpots(stops.length);
  return (
    <div className={`${styles.panel} ${styles.map}`}>
      <Head title="ROUTE MAP" text="지도를 따라, 여행을 떠나보세요." />
      <svg className={styles.art} viewBox="0 0 97 210" aria-hidden="true">
        {spots.slice(1).map((to, i) => {
          const from = spots[i]!;
          const top = to.y - 7.3;
          const bend = (top - from.y) * 0.9;
          return (
            <path
              key={i}
              fill="none"
              stroke="var(--color-pamphlet-ink)"
              strokeWidth=".35"
              strokeDasharray={stops[i]!.day === stops[i + 1]!.day ? undefined : '1.2 1'}
              d={`M${from.x} ${from.y}C${from.x} ${from.y + bend} ${to.x} ${top - bend} ${to.x} ${top}`}
            />
          );
        })}
        {spots.map(({ x, y }, i) => (
          <g key={y} className={dayColor(stops[i]!.day)} transform={`translate(${x} ${y})`}>
            <circle cy="-4.5" r="1.3" fill="var(--color-pamphlet-pill)" />
            <path fill="var(--day)" fillRule="evenodd" d={PIN} />
          </g>
        ))}
      </svg>
      {stops.map(({ no, place }, i) => (
        <p key={no} className={styles.pill} style={{ left: `${spots[i]!.x + 3.7}mm`, top: `${spots[i]!.y - 3.5}mm` }}>
          {place!.name.length <= PIN_NAME_MAX ? place!.name : `${no}번째 장소`}
        </p>
      ))}
      <p className={styles.foot}>순서만 그린 그림이에요</p>
    </div>
  );
}
