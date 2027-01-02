import { useParams } from 'react-router';
import { hasSpot } from '@/entities/trip';
import { useCopyTrip } from '@/features/copy-trip';
import { AskToEdit } from '@/features/edit-request';
import type { SharedTrip as Shared } from '@/shared/api';
import { countDays, dayOf, monthDay, period, useNarrow, weekday } from '@/shared/lib';
import { Button, NotFound, Notice } from '@/shared/ui';
import { TripRoute } from '@/widgets/trip-route';
import { useSharedTrip } from '../model/useSharedTrip';
import styles from './SharedTrip.module.css';
import Stops from './Stops';

/** 이 폭부터는 담기를 화면 아래에 붙인다. SharedTrip.module.css의 폭과 같아야 한다 */
const NARROW = 700;

// 보기 링크로 받은 여행. 로그인하지 않아도 본다. 누가 보냈는지는 응답에 없어서 적지 않는다
export function SharedTrip() {
  const { key } = useParams();
  const path = `/api/shared/${encodeURIComponent(key!)}`;
  const { trip, failure, retry } = useSharedTrip(path);

  if (failure === 'missing') return <NotFound />;
  if (trip) return <Detail key={path} trip={trip} shareKey={key!} path={path} />;
  return (
    <div className={styles.page}>
      <title>공유받은 여행 | Re:There</title>
      <meta name="robots" content="noindex" />
      {failure ? (
        <Notice alert title="여행을 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      ) : (
        <p role="status" className={styles.wait}>
          불러오고 있어요.
        </p>
      )}
    </div>
  );
}

function Detail({ trip, shareKey, path }: { trip: Shared; shareKey: string; path: string }) {
  const narrow = useNarrow(NARROW);
  const [copyButton, copyDialog] = useCopyTrip(path);
  const days = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => i + 1);
  const undated = trip.places.filter((p) => p.day === null);
  const map = trip.places.some(hasSpot);
  // 가져갈 촬영지가 없으면 빈 여행이 되므로 단추를 두지 않는다
  const copyable = trip.places.some((p) => p.kind === 'PLACE' && p.visitState !== 'GONE');

  return (
    <div className={styles.page}>
      <title>{`${trip.title} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <header className={styles.top}>
        <div>
          <p>공유받은 여행</p>
          <h1>{trip.title}</h1>
          <p>
            {period(trip.startDate, trip.endDate)}, {trip.places.filter((p) => p.kind === 'PLACE').length}곳
          </p>
        </div>
        {!narrow && copyable && copyButton}
      </header>
      <AskToEdit shareKey={shareKey} />

      <div className={styles.columns} data-map={map}>
        {map && (
          <div className={styles.side}>
            <TripRoute places={trip.places} days={days} />
          </div>
        )}
        <div className={styles.days}>
          {days.map((day) => {
            const date = dayOf(trip.startDate, day);
            const items = trip.places.filter((p) => p.day === day);
            return (
              <section key={day} aria-labelledby={`day-${day}`}>
                <h2 id={`day-${day}`}>
                  {day}일{' '}
                  <small>
                    {monthDay(date)} {weekday(date)}
                  </small>
                </h2>
                {items.length ? <Stops items={items} /> : <p className={styles.empty}>아직 비어 있어요.</p>}
              </section>
            );
          })}
          {undated.length > 0 && (
            <section aria-labelledby="day-none">
              <h2 id="day-none">날짜를 안 정한 곳</h2>
              <Stops items={undated} />
            </section>
          )}
          <p className={styles.note}>장소 상태는 지금 기준이에요. 여행을 만든 뒤에 바뀌었을 수 있어요.</p>
        </div>
      </div>

      {narrow && copyable && <div className={styles.bar}>{copyButton}</div>}
      {copyDialog}
    </div>
  );
}
