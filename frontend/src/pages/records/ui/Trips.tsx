import { period } from '@/shared/lib';
import { Button, ButtonLink, Icon, Notice } from '@/shared/ui';
import { useMyTrips } from '../model/useMyTrips';
import styles from './Trips.module.css';

// 내 기록의 여행 일정
export function Trips() {
  const { data, failed, load, error, busy, restore } = useMyTrips();

  return (
    <>
      <div className={styles.top}>
        <ButtonLink look="ink" to="/trips/new">
          <Icon name="plus" size={18} />새 여행 만들기
        </ButtonLink>
      </div>
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
      {!data &&
        (failed ? (
          <Notice alert title="여행을 불러오지 못했어요" action={<Button onClick={load}>다시 불러오기</Button>}>
            잠시 뒤에 다시 시도해 주세요.
          </Notice>
        ) : (
          <p role="status" className={styles.wait}>
            불러오고 있어요.
          </p>
        ))}
      {data?.trips.length === 0 && (
        <Notice title="아직 만든 여행이 없어요">이름과 가는 날만 정하면 바로 시작할 수 있어요.</Notice>
      )}
      {data && data.trips.length > 0 && (
        <ul className={styles.list}>
          {data.trips.map((t) => (
            <li key={t.id}>
              <div>
                <h2>{t.title}</h2>
                <p>
                  {period(t.startDate, t.endDate)}, {t.placeCount}곳
                </p>
              </div>
              <ButtonLink to={`/trips/${t.id}`} aria-label={`${t.title} 여행 열기`}>
                여행 열기
              </ButtonLink>
            </li>
          ))}
        </ul>
      )}
      {data && data.deleted.length > 0 && (
        <section className={styles.deleted}>
          <h2>지운 여행</h2>
          <p>30일 안에 되살릴 수 있어요.</p>
          <ul>
            {data.deleted.map((t) => (
              <li key={t.id}>
                <strong>{t.title}</strong>
                <button type="button" aria-label={`${t.title} 되살리기`} disabled={busy} onClick={() => restore(t.id)}>
                  되살리기
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}
