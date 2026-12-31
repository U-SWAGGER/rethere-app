import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import type { TripDetail } from '../api';
import EditedBy from '../components/EditedBy';
import InviteDialog from '../components/InviteDialog';
import ItineraryImageDialog from '../components/ItineraryImageDialog';
import JustJoined from '../components/JustJoined';
import LoadTrip from '../components/LoadTrip';
import { NEW_WRITING } from '../components/MessageComposer';
import ShareTrip from '../components/ShareTrip';
import TripChanges from '../components/TripChanges';
import TripCosts from '../components/TripCosts';
import TripCrumb from '../components/TripCrumb';
import TripMembers from '../components/TripMembers';
import TripMemos from '../components/TripMemos';
import TripPlan from '../components/TripPlan';
import { period } from '../dates';
import { EditRequests } from '@/features/edit-request';

const TABS = [
  { id: 'plan', label: '일정' },
  { id: 'cost', label: '정산과 메시지' },
  { id: 'mem', label: '일행과 메모' },
];

// 여행 화면의 틀. 일정, 정산, 일행, 메모는 서로 다른 컴포넌트다. 고칠 때는 맡은 컴포넌트만 고친다
export default function Trip() {
  // 새로고침해도 보던 탭이 남게 주소에 적는다
  const [params, setParams] = useSearchParams();
  const tab = TABS.find((t) => t.id === params.get('tab'))?.id ?? 'plan';
  const [dialog, setDialog] = useState<'share' | 'image' | 'invite'>();
  // 친구를 부르거나 내 이름을 연동하면 뒤에 있는 일행 목록을 새로 불러온다
  const [invited, setInvited] = useState(0);
  // 메모를 바꾸면 아래의 변경 로그를 새로 불러온다
  const [memoChanged, setMemoChanged] = useState(0);

  return (
    <LoadTrip>
      {(trip, reload) => (
        <>
          <title>{`${trip.title} | Re:There`}</title>
          <meta name="robots" content="noindex" />
          <TripCrumb here={trip.title} />
          <section className="wrap">
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '16px 24px',
              }}
            >
              <div>
                <h1 className="h1">{trip.title}</h1>
                <p className="sub" style={{ marginTop: '6px' }}>
                  {period(trip.startDate, trip.endDate)}, {trip.placeCount}곳
                </p>
                <EditedBy edited={trip.edited} />
              </div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
                <Link to={`/trips/${trip.id}/edit`} className="btn sec2">
                  여행 수정
                </Link>
                {trip.owner && (
                  <button type="button" className="btn sec2" onClick={() => setDialog('share')}>
                    <svg
                      width="18"
                      height="18"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="1.8"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      aria-hidden="true"
                    >
                      <path d="M12 15V3.800M7.800 7.800 12 3.600l4.200 4.200M6.500 11.500h-1v8.500h13v-8.500h-1" />
                    </svg>
                    여행 공유
                  </button>
                )}
              </div>
            </div>
            {dialog === 'share' && (
              <ShareTrip
                tripId={trip.id}
                onImage={() => setDialog('image')}
                onInvite={() => setDialog('invite')}
                onClose={() => setDialog(undefined)}
              />
            )}
            {dialog === 'image' && <ItineraryImageDialog trip={trip} onClose={() => setDialog(undefined)} />}
            {dialog === 'invite' && (
              <InviteDialog
                tripId={trip.id}
                onInvited={() => setInvited((n) => n + 1)}
                onClose={() => setDialog(undefined)}
              />
            )}
            <JustJoined key={`joined-${trip.id}`} tripId={trip.id} onDone={() => setInvited((n) => n + 1)} />
            <div className="tabs">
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
              <Link to={`/logs/${trip.logKey}`} style={{ display: 'flex', alignItems: 'center', textDecoration: 'none' }}>
                기록
              </Link>
            </div>
            {tab === 'plan' && <TripPlan key={trip.id} trip={trip} reload={reload} />}
            <CostTab key={`cost-${trip.id}`} trip={trip} open={tab === 'cost'} />
            {tab === 'mem' && trip.owner && (
              <EditRequests key={`requests-${trip.id}`} tripId={trip.id} onApproved={() => setInvited((n) => n + 1)} />
            )}
            {tab === 'mem' && (
              <div className="tpg">
                <TripMembers
                  key={`members-${trip.id}`}
                  tripId={trip.id}
                  owner={trip.owner}
                  invited={invited}
                  onInvite={() => setDialog('invite')}
                />
                <TripMemos key={trip.id} tripId={trip.id} onChange={() => setMemoChanged((n) => n + 1)} />
                <TripChanges key={`changes-${trip.id}`} tripId={trip.id} changed={memoChanged} />
              </div>
            )}
          </section>
        </>
      )}
    </LoadTrip>
  );
}

// 다른 탭에 다녀와도 고치던 메시지가 남게 탭 밖에서 들고 있다. 여행이나 로그인한 사람이 바뀌면 지워진다
function CostTab({ trip, open }: { trip: TripDetail; open: boolean }) {
  const [writing, setWriting] = useState(NEW_WRITING);
  return open && <TripCosts trip={trip} writing={writing} onWrite={setWriting} />;
}
