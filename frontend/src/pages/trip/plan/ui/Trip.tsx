import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { EditRequests } from '@/features/edit-request';
import type { TripDetail } from '@/shared/api';
import { period } from '@/shared/lib';
import { Button, ButtonLink, Icon } from '@/shared/ui';
import { LoadTrip } from '@/widgets/trip-frame';
import EditedBy from './EditedBy';
import InviteDialog from './InviteDialog';
import ItineraryImageDialog from './ItineraryImageDialog';
import JustJoined from './JustJoined';
import { NEW_WRITING } from './MessageComposer';
import ShareTrip from './ShareTrip';
import styles from './Trip.module.css';
import TripChanges from './TripChanges';
import TripCosts from './TripCosts';
import TripMembers from './TripMembers';
import TripMemos from './TripMemos';
import TripPlan from './TripPlan';

const TABS = [
  { id: 'plan', label: '일정' },
  { id: 'cost', label: '정산과 메시지' },
  { id: 'mem', label: '일행과 메모' },
];

// 여행 화면의 틀. 일정, 정산, 일행, 메모는 서로 다른 컴포넌트다. 고칠 때는 맡은 컴포넌트만 고친다
export function Trip() {
  // 여행이 바뀌면 적던 글과 안내가 섞이지 않게 처음부터 새로 그린다
  return <LoadTrip>{(trip, reload) => <Detail key={trip.id} trip={trip} reload={reload} />}</LoadTrip>;
}

function Detail({ trip, reload }: { trip: TripDetail; reload: () => Promise<void> }) {
  // 새로고침해도 보던 탭이 남게 주소에 적는다
  const [params, setParams] = useSearchParams();
  const tab = TABS.find((t) => t.id === params.get('tab'))?.id ?? 'plan';
  const [dialog, setDialog] = useState<'share' | 'image' | 'invite'>();
  // 친구를 부르거나 내 이름을 연동하면 뒤에 있는 일행 목록을 새로 불러온다
  const [invited, setInvited] = useState(0);
  const refreshMembers = () => setInvited((n) => n + 1);
  // 메모를 바꾸면 아래의 변경 로그를 새로 불러온다
  const [memoChanged, setMemoChanged] = useState(0);
  // 다른 탭에 다녀와도 고치던 메시지가 남게 여기에서 들고 있다
  const [writing, setWriting] = useState(NEW_WRITING);
  const close = () => setDialog(undefined);

  return (
    <div className={styles.page}>
      <title>{`${trip.title} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <Link to="/records/trips" className={styles.back}>
        <Icon name="chevron-left" size={18} />내 여행
      </Link>
      <header className={styles.top}>
        <div>
          <h1>{trip.title}</h1>
          <p>
            {period(trip.startDate, trip.endDate)}, {trip.placeCount}곳
          </p>
          <EditedBy edited={trip.edited} />
        </div>
        <div className={styles.actions}>
          <ButtonLink to={`/trips/${trip.id}/edit`}>
            <Icon name="pencil" size={17} />
            여행 수정
          </ButtonLink>
          <ButtonLink to={`/trips/${trip.id}/pamphlet`}>
            <Icon name="notebook-pen" size={17} />
            팜플렛
          </ButtonLink>
          {trip.owner && (
            <Button onClick={() => setDialog('share')}>
              <Icon name="share" size={17} />
              여행 공유
            </Button>
          )}
        </div>
      </header>

      {dialog === 'share' && (
        <ShareTrip tripId={trip.id} onImage={() => setDialog('image')} onInvite={() => setDialog('invite')} onClose={close} />
      )}
      {dialog === 'image' && <ItineraryImageDialog trip={trip} onClose={close} />}
      {dialog === 'invite' && <InviteDialog tripId={trip.id} onInvited={refreshMembers} onClose={close} />}
      <JustJoined tripId={trip.id} onDone={refreshMembers} />

      <div className={styles.tabs}>
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            aria-pressed={t.id === tab}
            onClick={() => setParams(t.id === 'plan' ? {} : { tab: t.id }, { replace: true })}
          >
            {t.label}
          </button>
        ))}
        {/* 기록은 링크를 받은 사람도 보는 화면이라 주소가 따로 있다 */}
        <Link to={`/logs/${trip.logKey}`}>기록</Link>
      </div>

      {tab === 'plan' && <TripPlan trip={trip} reload={reload} />}
      {tab === 'cost' && <TripCosts trip={trip} writing={writing} onWrite={setWriting} />}
      {tab === 'mem' && (
        <>
          {trip.owner && (
            <div className={styles.requests}>
              <EditRequests tripId={trip.id} onApproved={refreshMembers} />
            </div>
          )}
          <div className={styles.columns}>
            <TripMembers tripId={trip.id} owner={trip.owner} invited={invited} onInvite={() => setDialog('invite')} />
            <TripMemos tripId={trip.id} onChange={() => setMemoChanged((n) => n + 1)} />
            <TripChanges tripId={trip.id} changed={memoChanged} />
          </div>
        </>
      )}
    </div>
  );
}
