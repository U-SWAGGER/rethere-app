import type { FormEvent, ReactNode } from 'react';
import { PlaceStat } from '@/entities/place';
import { ANSWERS, checkedNote, TAGS, WORKS_SHOWN } from '@/entities/review';
import type { Answer, MyReview, PlaceDetail, Tag } from '@/shared/api';
import { dayOf } from '@/shared/lib';
import { Button, ButtonLink, Icon } from '@/shared/ui';
import { useReviewForm } from '../model/useReviewForm';
import Done from './Done';
import styles from './Form.module.css';
import PhotoPicker from './PhotoPicker';

const CONTENT_MAX = 500;

export default function Form({ place, review }: { place: PlaceDetail; review?: MyReview }) {
  const r = useReviewForm(place, review);
  const { today, visitedOn, late, status } = r;

  if (r.done) return <Done place={place} tripId={r.tripId} waiting={r.waiting} saving={r.saving} onResend={r.resend} />;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    // 단추는 화면 아래에 붙어 있어서, 눌러도 안 되는 까닭이 보이게 올려 준다
    if (late) document.getElementById('visited-late')?.scrollIntoView({ block: 'center' });
    void r.save();
  };

  return (
    <form className={styles.form} onSubmit={submit} noValidate>
      <header className={styles.top}>
        <h1>
          {place.name},<br />
          어땠나요?
        </h1>
        <p>날짜, 작품, 만족도, 지금 모습만 고르면 남길 수 있어요.</p>
      </header>

      <div className={styles.fields}>
        <fieldset>
          <legend>언제 다녀왔나요?</legend>
          <div className={styles.picks}>
            <Pick one on={visitedOn === today} onPick={() => r.setVisitedOn(today)}>
              오늘
            </Pick>
            <Pick one on={visitedOn === dayOf(today, 0)} onPick={() => r.setVisitedOn(dayOf(today, 0))}>
              어제
            </Pick>
            <input
              type="date"
              className={styles.date}
              aria-label="다녀온 날짜"
              aria-invalid={late}
              aria-describedby="visited-late"
              max={today}
              value={visitedOn}
              onChange={(e) => r.setVisitedOn(e.target.value)}
            />
          </div>
          <p id="visited-late" role="alert" className={styles.late}>
            {late && '오늘까지의 날짜만 고를 수 있어요.'}
          </p>
        </fieldset>

        <fieldset>
          <legend>어떤 작품을 보고 갔나요?</legend>
          {place.works.length > WORKS_SHOWN && (
            <input
              type="text"
              className={styles.find}
              aria-label="작품 찾기"
              placeholder={`작품 ${place.works.length}편에서 찾기`}
              maxLength={50}
              autoComplete="off"
              value={r.q}
              onChange={(e) => r.setQ(e.target.value)}
              // 찾다가 Enter를 눌러도 리뷰를 보내지 않는다
              onKeyDown={(e) => e.key === 'Enter' && e.preventDefault()}
            />
          )}
          <div className={styles.picks}>
            {r.shown.map((w) => (
              <Pick key={w.id} on={r.workIds.includes(w.id)} onPick={() => r.pickWork(w.id)}>
                {w.title}
              </Pick>
            ))}
            <Pick on={r.noWork} onPick={r.pickNoWork}>
              작품은 안 봤어요
            </Pick>
          </div>
          <p className={styles.note} role="status">
            {r.q.trim() && r.shown.every((w) => r.workIds.includes(w.id)) && '더 찾은 작품이 없어요.'}
          </p>
        </fieldset>

        <fieldset>
          <legend>얼마나 만족했나요?</legend>
          <div className={styles.stars}>
            {[1, 2, 3, 4, 5].map((n) => (
              <button
                key={n}
                type="button"
                aria-pressed={r.rating === n}
                aria-label={`5점 중 ${n}점`}
                data-on={n <= r.rating}
                onClick={() => r.setRating(n)}
              >
                <Icon name="star" size={32} stroke={1.5} />
              </button>
            ))}
            <strong>{r.rating > 0 && `${r.rating}점`}</strong>
          </div>
        </fieldset>

        <fieldset>
          <legend>지금은 어떤 모습인가요?</legend>
          <div className={styles.picks}>
            {(Object.keys(ANSWERS) as Answer[]).map((a) => (
              <Pick key={a} one on={status === a} onPick={() => r.setStatus(a)}>
                {ANSWERS[a]}
              </Pick>
            ))}
          </div>
          {status === 'OTHER' && (
            <div className={styles.other}>
              <label htmlFor="note">어떤 모습이었나요?</label>
              <input
                id="note"
                maxLength={50}
                autoComplete="off"
                aria-invalid={r.tried && !r.statusNote.trim()}
                placeholder="예: 공사 중이라 가까이 갈 수 없었어요"
                value={r.statusNote}
                onChange={(e) => r.setStatusNote(e.target.value)}
              />
            </div>
          )}
          <p className={styles.note} aria-live="polite">
            {status === 'SAME' && review
              ? '고친 날짜로 마지막 확인일을 다시 정해요.'
              : status && checkedNote(status, visitedOn, place.status.lastCheckedOn, today)}
          </p>
        </fieldset>

        <fieldset>
          <legend>
            더 남기고 싶은 이야기 <small>비워 두어도 돼요</small>
          </legend>
          <div className={styles.picks}>
            {(Object.keys(TAGS) as Tag[]).map((t) => (
              <Pick key={t} on={r.tags.includes(t)} onPick={() => r.pickTag(t)}>
                {TAGS[t]}
              </Pick>
            ))}
          </div>
          <textarea
            aria-label="글로 남기기"
            maxLength={CONTENT_MAX}
            placeholder="다음에 갈 사람에게 알려 주고 싶은 것"
            value={r.content}
            onChange={(e) => r.setContent(e.target.value)}
          />
          <p className={styles.count}>
            {r.content.length} / {CONTENT_MAX}
          </p>
          <PhotoPicker photos={r.photos} disabled={r.saving} onAdd={r.addPhotos} onRemove={r.removePhoto} />
        </fieldset>
      </div>

      <aside className={styles.side}>
        <section className={styles.place}>
          <h2>{place.name}</h2>
          {place.address && <p>{place.address}</p>}
          <PlaceStat
            place={{
              visitState: place.visitState,
              access: place.status.access,
              lastCheckedOn: place.status.lastCheckedOn,
            }}
          />
        </section>
        <div className={styles.send}>
          {r.problem && <p role="alert">{r.problem}</p>}
          <div>
            <Button look="ink" type="submit" aria-disabled={r.saving || late}>
              {r.saving ? '저장하는 중' : review ? '고친 내용 저장' : '기록 남기기'}
            </Button>
            <ButtonLink to={review ? '/records' : `/places/${place.id}`}>그만두기</ButtonLink>
          </div>
        </div>
        <p className={styles.policy}>
          리뷰는 모두에게 공개돼요. 실제로 방문하지 않고 작성한 리뷰는 운영정책 위반으로 삭제될 수 있습니다.
        </p>
      </aside>
    </form>
  );
}

/** 고르는 단추. one이면 하나만 고르는 것이라 동그라미로, 아니면 네모로 보인다 */
function Pick({ one, on, onPick, children }: { one?: boolean; on: boolean; onPick: () => void; children: ReactNode }) {
  return (
    <button type="button" aria-pressed={on} onClick={onPick}>
      <i data-one={one}>{on && !one && <Icon name="check" size={12} stroke={3} />}</i>
      {children}
    </button>
  );
}
