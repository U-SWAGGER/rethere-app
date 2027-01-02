import { useId, useState } from 'react';
import { Link } from 'react-router';
import { canShare } from '@/entities/trip';
import type { TripDetail } from '@/shared/api';
import { countDays, dayOf, monthDay, period, weekday } from '@/shared/lib';
import { Button, Icon } from '@/shared/ui';
import { LoadTrip } from '@/widgets/trip-frame';
import { fitMemo, MEMO_MAX, pamphletDays } from '../model/pamphlet';
import { useSheets } from '../model/useSheets';
import { useWorks } from '../model/useWorks';
import { Day, Head, MapPanel, MemoPanel, PickPanel, Side } from './Panels';
import inside from './pamphlet-inside.svg';
import outside from './pamphlet-outside.svg';
import styles from './Pamphlet.module.css';

const PICKS = 3;
// 소개 칸을 넘지 않는 길이. 넘는 곳은 건너뛴다
const PICK_NAME_MAX = 24;
// 밑줄 위에 두 줄까지 들어간다
const CONTACT_MAX = 24;

// 일정을 3단으로 접는 A4 팜플렛으로 만든다 (#230). PDF는 브라우저의 인쇄로 만든다
export function Pamphlet() {
  return <LoadTrip>{(trip) => <Editor key={trip.id} trip={trip} />}</LoadTrip>;
}

function Editor({ trip }: { trip: TripDetail }) {
  const id = useId();
  const [memo, setMemo] = useState('');
  const [contact, setContact] = useState('');
  const [failed, setFailed] = useState(false);
  const dates = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => {
    const date = dayOf(trip.startDate, i + 1);
    return `${monthDay(date)} ${weekday(date)}`;
  });
  const days = pamphletDays(dates, trip.places, canShare);
  const [sheets, measureRef] = useSheets(days);
  const picks = sheets?.map((rows) =>
    rows.filter(({ place }) => place && place.name.length <= PICK_NAME_MAX).slice(0, PICKS),
  );
  const works = useWorks(picks?.flat().map((r) => r.place!));

  const save = async () => {
    // 방금 적은 글자의 글꼴까지 받은 뒤에 인쇄한다
    await document.fonts.ready;
    // 앱 안의 브라우저에는 인쇄가 없는 것이 있다
    if (typeof window.print !== 'function') return setFailed(true);
    window.print();
  };

  return (
    <div className={styles.page}>
      {/* PDF의 파일 이름이 된다 */}
      <title>{`${trip.title} 팜플렛`}</title>
      <meta name="robots" content="noindex" />
      {/* 다른 화면의 인쇄는 바꾸지 않게 이 화면에서만 종이를 정한다 */}
      <style>{'@page { size: A4 landscape; margin: 0; }'}</style>
      <Link to={`/trips/${trip.id}`} className={`${styles.back} ${styles.noPrint}`}>
        <Icon name="chevron-left" size={18} />
        <span>{trip.title}</span>
      </Link>
      <div className={styles.columns}>
        <div className={`${styles.form} ${styles.noPrint}`}>
          <h1>여행 팜플렛</h1>
          <p className={styles.lead}>A4 한 장을 세 칸으로 접어요. 갈 곳이 많으면 한 장을 더 써요.</p>
          <label htmlFor={`${id}-memo`}>
            <span>
              메모{' '}
              <small>
                {memo.length}/{MEMO_MAX}
              </small>
            </span>
            <textarea
              id={`${id}-memo`}
              maxLength={MEMO_MAX}
              value={memo}
              onChange={(e) => setMemo(fitMemo(e.target.value))}
              placeholder="비워 두면 손으로 적을 칸이 나와요"
            />
          </label>
          <label htmlFor={`${id}-contact`}>
            비상 연락처
            <input
              id={`${id}-contact`}
              maxLength={CONTACT_MAX}
              autoComplete="off"
              value={contact}
              onChange={(e) => setContact(e.target.value)}
              placeholder="예: 가족 010-0000-0000"
            />
          </label>
          <p className={styles.note}>
            메모와 연락처는 첫 장에만 나오고, 화면을 나가면 지워져요. 장소와 순서는{' '}
            <Link to={`/trips/${trip.id}`}>일정</Link>에서 바꿔요.
          </p>
          <Button look="ink" disabled={!sheets || !works} onClick={save}>
            PDF로 저장
          </Button>
          {failed && (
            <p role="alert" className={styles.error}>
              이 브라우저에서는 저장할 수 없어요. 크롬이나 사파리에서 열어 주세요.
            </p>
          )}
          <ul className={styles.tips}>
            <li>인쇄 창에서 “PDF로 저장”을 골라 주세요. 용지는 A4 가로예요.</li>
            <li>종이로 뽑을 때는 양면, 짧은 쪽으로 넘기기, 배율 100%로 해 주세요.</li>
            <li>숙소, 식사, 없어진 곳, 날짜를 안 정한 곳은 나오지 않아요.</li>
            <li>QR을 찍으면 이 일정이 열려요. 로그인한 일행만 볼 수 있어요.</li>
          </ul>
        </div>
        <div className={styles.view} role="group" aria-label="팜플렛 미리보기" tabIndex={0}>
          {sheets?.map((rows, i) => {
            const count = sheets.length > 1 ? `${i + 1} / ${sheets.length}` : '';
            return (
              <div key={i}>
                <Side label={`${count && `${i + 1}번째 장 `}바깥면`} art={outside}>
                  <MemoPanel memo={i === 0 ? memo : ''} contact={i === 0 ? contact : ''} tripId={trip.id} />
                  <div className={styles.panel}>
                    <p className={styles.words}>
                      그때, 그 장소를
                      <br />
                      다시 한 번.
                    </p>
                  </div>
                  <div className={`${styles.panel} ${styles.cover}`}>
                    <p className={styles.spoken}>Re:There. Travel, Film, Memory</p>
                    <div className={styles.title}>
                      <p>{trip.title}</p>
                    </div>
                    <p className={styles.date}>{period(trip.startDate, trip.endDate)}</p>
                  </div>
                </Side>
                <Side label={`${count && `${i + 1}번째 장 `}안쪽면`} art={inside}>
                  <PickPanel rows={picks![i]!} works={works} />
                  <div className={`${styles.panel} ${styles.route}`}>
                    <Head title="TRIP ROUTE" text="작품 속 그 장면을, 직접 걸어보세요." />
                    <div className={styles.body}>
                      {rows
                        .filter((r) => !r.place)
                        .map((r) => (
                          <Day key={r.day} head={r} stops={rows.filter((s) => s.place && s.day === r.day)} />
                        ))}
                    </div>
                    {count && <p className={styles.count}>{count}</p>}
                  </div>
                  <MapPanel rows={rows} />
                </Side>
              </div>
            );
          })}
        </div>
        {/* 장을 나누기 전에 줄마다 높이를 잰다 */}
        <div className={`${styles.measure} ${styles.noPrint}`} ref={measureRef} aria-hidden="true">
          <div className={`${styles.panel} ${styles.route}`}>
            <div className={styles.body} data-body />
          </div>
          <div className={`${styles.panel} ${styles.route}`}>
            <Day
              head={{ ...days[0]!, free: false, no: 0, place: null }}
              stops={days.flatMap((d) => d.places.map((place) => ({ ...d, free: false, no: 1, place })))}
            />
          </div>
        </div>
      </div>
    </div>
  );
}
