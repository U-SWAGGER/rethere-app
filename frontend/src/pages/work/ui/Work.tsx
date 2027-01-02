import { useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { useSaved } from '@/features/save-place';
import { MapBox } from '@/features/show-map';
import type { WorkDetail } from '@/shared/api';
import { Button, ButtonLink, Chips, Crumb, Icon, NotFound, Notice } from '@/shared/ui';
import { GroupedPins } from '@/widgets/place-map';
import { pickPlaces, pinsOf, stateChips } from '../model/placeGroups';
import type { Picked } from '../model/placeGroups';
import { useWork } from '../model/useWork';
import MakeTrip from './MakeTrip';
import SceneCard from './SceneCard';
import styles from './Work.module.css';

// 작품 상세. 검색엔진에 나와야 하는 화면이다
export function Work() {
  const { workId } = useParams();
  // 다른 작품으로 옮기면 거르기와 앞의 내용을 비우고 새로 시작한다
  return <Load key={workId} workId={workId!} />;
}

function Load({ workId }: { workId: string }) {
  const { work, failure, retry } = useWork(workId);

  if (failure === 'missing') return <NotFound />;
  if (work) return <Detail work={work} />;
  return (
    <div className={styles.wait}>
      <title>작품 | Re:There</title>
      <Crumb />
      {failure ? (
        <Notice alert title="작품을 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      ) : (
        <p role="status">불러오고 있어요.</p>
      )}
    </div>
  );
}

function Detail({ work }: { work: WorkDetail }) {
  const [picked, setPicked] = useState<Picked>('');
  const navigate = useNavigate();
  const saved = useSaved();
  const pins = useMemo(() => pinsOf(work.places), [work]);
  const shown = pickPlaces(work.places, picked);

  return (
    <div className={styles.page} data-map={pins.length > 0}>
      <title>{`${work.title} 촬영지 | Re:There`}</title>
      <div className={styles.main}>
        <Crumb here={work.title} />
        <h1>{work.title}</h1>
        <p className={styles.lead}>
          {work.type}, {work.year ?? '공개 연도 확인 중'}
        </p>
        {/* 그림 자리를 정할 때까지 작품 목록처럼 공개 연도를 윤곽선으로 보여준다 */}
        <figure className={styles.year}>
          <span aria-hidden="true">{work.year ?? '?'}</span>
          <figcaption>장면 사진 준비 중</figcaption>
        </figure>

        <section>
          <div className={styles.head}>
            <h2>촬영지 {work.places.length}곳</h2>
            <div className={styles.links}>
              {pins.length > 0 && (
                <ButtonLink to={`/map?work=${work.id}`}>
                  <Icon name="map" size={19} stroke={1.6} />
                  지도에서 모두 보기
                </ButtonLink>
              )}
              <MakeTrip work={work} />
            </div>
          </div>
          <Chips label="상태로 거르기" options={stateChips(work.places)} value={picked} onChange={setPicked} />
          <ul className={styles.list}>
            {shown.map((p) => (
              <li key={p.id}>
                <SceneCard place={p} saved={saved} />
              </li>
            ))}
          </ul>
          {shown.length === 0 && <p className={styles.empty}>여기에 맞는 촬영지가 아직 없어요.</p>}
        </section>
      </div>

      {pins.length > 0 && (
        <aside className={styles.side} aria-label="촬영지 지도">
          <MapBox className={styles.map} center={pins[0]} zoom={14} fit={pins} pad={64} small>
            {(open) => <GroupedPins open={open} pins={pins} onSelect={(id) => navigate(`/places/${id}`)} />}
          </MapBox>
        </aside>
      )}
    </div>
  );
}
