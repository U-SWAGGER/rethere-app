import { Link, useParams } from 'react-router';
import { checkedAgo, CheckMark, closedDaysText, STATE_TONE, stateText } from '@/entities/place';
import { AddToTrip } from '@/features/add-to-trip';
import { useReport } from '@/features/report';
import { SaveButton, SaveNote, useSaved } from '@/features/save-place';
import { MapBox } from '@/features/show-map';
import type { PlaceDetail } from '@/shared/api';
import { useNarrow } from '@/shared/lib';
import { Button, Crumb, Icon, NotFound, Notice } from '@/shared/ui';
import { GroupedPins } from '@/widgets/place-map';
import { accessText, can } from '../model/placeView';
import { usePlace } from '../model/usePlace';
import { Directions, DirectionsButton } from './Directions';
import Evidence from './Evidence';
import Nearby from './Nearby';
import Parking from './Parking';
import styles from './Place.module.css';
import Reviews from './Reviews';
import type { ReviewParts } from './Reviews';
import side from './Side.module.css';
import Works from './Works';

/** 이 폭부터는 한 줄로 놓고, 담기와 길찾기를 화면 아래에 붙인다. Place.module.css의 폭과 같아야 한다 */
const ONE_COLUMN = 960;

// 장소 상세. 검색엔진에 나와야 하는 화면이다
export function Place({ review }: { review: ReviewParts }) {
  const { placeId } = useParams();
  // 다른 장소로 옮기면 앞의 내용을 비우고 새로 시작한다
  return <Load key={placeId} placeId={placeId!} review={review} />;
}

function Load({ placeId, review }: { placeId: string; review: ReviewParts }) {
  const { place, failure, retry } = usePlace(placeId);

  if (failure === 'missing') return <NotFound />;
  if (place) return <Detail place={place} review={review} />;
  return (
    <div className={styles.page}>
      <title>장소 | Re:There</title>
      <Crumb />
      {failure ? (
        <Notice alert title="장소를 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      ) : (
        <p className={styles.wait} role="status">
          불러오고 있어요.
        </p>
      )}
    </div>
  );
}

function Detail({ place, review }: { place: PlaceDetail; review: ReviewParts }) {
  const saved = useSaved();
  const [report, reportDialog] = useReport();
  const narrow = useNarrow(ONE_COLUMN);
  const { add, visit } = can(place);
  const { status, locationOpen, latitude, longitude } = place;
  const gone = place.visitState === 'GONE';

  return (
    <div className={styles.page}>
      <title>{`${place.name} | Re:There`}</title>
      <Crumb here={place.name} />
      <header className={styles.top}>
        <div>
          <div className={styles.name}>
            <h1>{place.name}</h1>
            {place.check && <CheckMark check={place.check} />}
          </div>
          <p className={styles.address}>
            {place.address ?? (locationOpen ? '주소 확인 중' : '주소를 공개하지 않아요')}
            {place.addressOld && ' (옛 행정구역 이름)'}
          </p>
          <p className={styles.state}>
            <strong data-s={STATE_TONE[place.visitState]}>
              {stateText({ visitState: place.visitState, access: status.access })}
            </strong>
            {status.lastCheckedOn && <span title={status.lastCheckedOn}>{checkedAgo(status.lastCheckedOn)}</span>}
            {locationOpen && <Link to="#pl-src">근거 보기</Link>}
          </p>
        </div>
        <div className={styles.actions}>
          {/* 위치를 공개하지 않는 곳은 글로 위치가 드러날 수 있어서 서버가 받지 않는다 */}
          {locationOpen && (
            <button type="button" onClick={() => report({ placeId: place.id })}>
              <Icon name="flag" size={18} />
              정보가 달라요 · 수정 요청
            </button>
          )}
          <SaveButton place={place} saved={saved} text />
          <SaveNote placeId={place.id} saved={saved} />
        </div>
      </header>

      <div className={styles.columns}>
        <div className={styles.main}>
          {(!locationOpen || place.notice || gone) && (
            <div className={styles.notice}>
              {!locationOpen && <p>정확한 위치를 공개하지 않는 곳이에요.</p>}
              {(place.notice || gone) && <p>{place.notice || '지금은 없어진 곳이에요.'}</p>}
            </div>
          )}
          {(visit || place.type || place.aliases.length > 0) && (
            <dl className={styles.facts}>
              {visit && (
                <>
                  <div>
                    <dt>쉬는 날</dt>
                    <dd>{place.closedDays ? closedDaysText(place.closedDays) : '휴무일 정보 없음'}</dd>
                  </div>
                  <div>
                    <dt>출입</dt>
                    <dd>{accessText(status)}</dd>
                  </div>
                </>
              )}
              {place.type && (
                <div>
                  <dt>장소 유형</dt>
                  <dd>{place.type}</dd>
                </div>
              )}
              {place.aliases.length > 0 && (
                <div>
                  <dt>다른 이름</dt>
                  <dd>{place.aliases.join(', ')}</dd>
                </div>
              )}
            </dl>
          )}
          {place.visitState === 'OPEN' && <p className={styles.small}>방문 가능은 영업 중이라는 뜻이 아니에요.</p>}
          <Works works={place.works} />
          {visit && <Reviews placeId={place.id} name={place.name} onReport={report} parts={review} />}
        </div>

        <aside className={styles.side} aria-label="이곳에 가기">
          {!narrow && (add || visit) && (
            <section className={side.card}>
              <h2>이곳에 가려면</h2>
              {add && <AddToTrip place={place} />}
              {visit && <Directions place={place} />}
            </section>
          )}
          {latitude !== null && longitude !== null && (
            <MapBox className={styles.map} center={{ latitude, longitude }} zoom={15} small>
              {(open) => (
                <GroupedPins
                  open={open}
                  pins={[{ placeId: place.id, name: place.name, latitude, longitude, visitState: place.visitState, access: status.access }]}
                  selected={place.id}
                  onSelect={() => {}}
                />
              )}
            </MapBox>
          )}
          {visit && <Parking placeId={place.id} name={place.name} />}
          {locationOpen && <Nearby placeId={place.id} />}
          {locationOpen && <Evidence works={place.works} lastCheckedOn={status.lastCheckedOn} />}
        </aside>
      </div>

      {narrow && (add || visit) && (
        <div className={styles.bar}>
          {visit && <DirectionsButton place={place} />}
          {add && <AddToTrip place={place} />}
        </div>
      )}
      {reportDialog}
    </div>
  );
}
