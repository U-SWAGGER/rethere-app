import type { ReactNode } from 'react';
import { Link, useParams } from 'react-router';
import { cards, notice, won } from '@/entities/settlement';
import { useMember } from '@/entities/user';
import type { Settlement as SettlementData, Trip } from '@/shared/api';
import { Button, ButtonLink, Icon, NotFound, Notice } from '@/shared/ui';
import { useSettlement } from '../model/useSettlement';
import PersonCard from './PersonCard';
import styles from './Settlement.module.css';
import ShareKakao from './ShareKakao';

// 정산 상세: 누가 누구에게 얼마를 보내는지. 계산은 서버만 한다
export function Settlement() {
  const { tripId } = useParams();
  const me = useMember();
  // 여행이나 로그인한 사람이 바뀌면 앞의 금액과 안내를 비우고 새로 시작한다
  return me && <Load key={`${me.id}-${tripId}`} tripId={tripId!} />;
}

function Load({ tripId }: { tripId: string }) {
  const { found, failure, retry } = useSettlement(tripId);

  if (failure === 'missing') return <NotFound />;
  if (found) return <Detail {...found} />;
  return (
    <Page title="정산" tripId={tripId}>
      {failure === 'blocked' && (
        <Notice
          alert
          title="정산을 계산할 수 없어요"
          action={<ButtonLink to={`/trips/${tripId}?tab=cost`}>여행 정산으로 가기</ButtonLink>}
        >
          여행 정산에서 지출의 낸 사람을 확인해 주세요.
        </Notice>
      )}
      {failure === 'error' && (
        <Notice alert title="정산을 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      )}
      {!failure && (
        <p role="status" className={styles.wait}>
          불러오고 있어요.
        </p>
      )}
    </Page>
  );
}

function Detail({ trip, settlement }: { trip: Trip; settlement: SettlementData }) {
  const news = notice(settlement);

  return (
    <Page title={`${trip.title} 정산`} tripId={trip.id} tripTitle={trip.title}>
      <div className={styles.columns}>
        <dl className={styles.sums}>
          <div>
            <dt>총 지출</dt>
            <dd>{won(settlement.total)}</dd>
          </div>
          <div>
            <dt>한 사람당</dt>
            <dd>{won(settlement.perPerson)}</dd>
          </div>
          <div>
            <dt>함께한 사람</dt>
            <dd>{settlement.memberCount}명</dd>
          </div>
        </dl>
        <div className={styles.people}>
          {news && <p className={styles.news}>{news}</p>}
          {settlement.transfers.length > 0 &&
            cards(settlement).map((person) => <PersonCard key={person.id} person={person} />)}
        </div>
        <div className={styles.share}>
          <ShareKakao trip={trip} settlement={settlement} />
          <p>일행만 이 화면을 볼 수 있어요. 실제로 돈이 오갔는지는 확인하지 않아요.</p>
        </div>
      </div>
    </Page>
  );
}

type PageProps = { title: string; tripId: number | string; tripTitle?: string; children: ReactNode };

// 불러오는 동안과 실패했을 때도 여행으로 돌아갈 수 있게 틀을 함께 쓴다
function Page({ title, tripId, tripTitle = '여행으로 돌아가기', children }: PageProps) {
  return (
    <div className={styles.page}>
      <title>{`${title} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <Link to={`/trips/${tripId}`} className={styles.back}>
        <Icon name="chevron-left" size={18} />
        <span>{tripTitle}</span>
      </Link>
      <h1>정산</h1>
      {children}
    </div>
  );
}
