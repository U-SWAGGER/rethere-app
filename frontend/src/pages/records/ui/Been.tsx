import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { byMonth } from '@/entities/review';
import { MapBox } from '@/features/show-map';
import type { MyReview } from '@/shared/api';
import { Button, ButtonLink, ConfirmDialog, Notice } from '@/shared/ui';
import { GroupedPins } from '@/widgets/place-map';
import { pinsOf } from '../model/pinsOf';
import { useBeen } from '../model/useBeen';
import styles from './Been.module.css';
import Entry from './Entry';

// 내 기록의 다녀온 곳
export function Been() {
  const navigate = useNavigate();
  const { list, failed, load, works, workId, pick, shown, note, remove } = useBeen();
  const [asking, setAsking] = useState<MyReview>();
  const said = useRef<HTMLParagraphElement>(null);
  // 지우면 누른 단추가 사라지므로 키보드의 위치를 결과로 옮긴다
  useEffect(() => {
    if (note && !note.error) said.current?.focus();
  }, [note]);

  if (failed)
    return (
      <Notice alert title="다녀온 곳을 불러오지 못했어요" action={<Button onClick={load}>다시 불러오기</Button>}>
        잠시 뒤에 다시 시도해 주세요.
      </Notice>
    );
  if (!list)
    return (
      <p role="status" className={styles.wait}>
        불러오고 있어요.
      </p>
    );

  // 처음 맞춘 지도를 그대로 쓰므로 모든 핀으로 자리를 잡고, 거르면 핀만 줄어든다
  const all = pinsOf(list);
  return (
    <>
      <p ref={said} role="status" tabIndex={-1} className={styles.note} data-error={note?.error}>
        {note?.text}
      </p>
      {!list.length && (
        <Notice
          title="아직 다녀온 곳이 없어요"
          action={
            <ButtonLink look="ink" to="/map">
              촬영지 찾기
            </ButtonLink>
          }
        >
          다녀온 장소에서 리뷰를 쓰면 날짜와 지금 모습이 여기에 남아요.
        </Notice>
      )}
      <div className={styles.columns} data-map={all.length > 0}>
        <div>
          {works.length > 1 && (
            <label className={styles.filter}>
              작품
              <select value={workId} onChange={(e) => pick(Number(e.target.value))}>
                <option value={0}>전체</option>
                {works.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.title}
                  </option>
                ))}
              </select>
            </label>
          )}
          {byMonth(shown).map((g) => (
            <section key={g.month} className={styles.month}>
              <h2>{g.month}</h2>
              {g.items.map((r) => (
                <Entry key={r.id} review={r} onDelete={() => setAsking(r)} />
              ))}
            </section>
          ))}
        </div>
        {all.length > 0 && (
          <aside>
            <MapBox className={styles.map} center={all[0]} zoom={13} fit={all} pad={64} small>
              {(open) => <GroupedPins open={open} pins={pinsOf(shown)} onSelect={(id) => navigate(`/places/${id}`)} />}
            </MapBox>
            <p>다녀온 곳을 지도에 모았어요.</p>
          </aside>
        )}
      </div>
      {asking && (
        <ConfirmDialog
          title="리뷰를 지울까요?"
          text="장소와 여행 기록에서 바로 사라지고 되살릴 수 없어요. 확인한 날짜와 지금 모습은 누구인지 알 수 없게 남아요."
          action="지우기"
          onConfirm={() => remove(asking.id)}
          onClose={() => setAsking(undefined)}
        />
      )}
    </>
  );
}
