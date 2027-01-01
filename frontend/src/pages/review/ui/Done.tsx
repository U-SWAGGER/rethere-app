import type { PlaceDetail } from '@/shared/api';
import { Button, ButtonLink } from '@/shared/ui';
import styles from './Done.module.css';

type Props = { place: PlaceDetail; tripId: number | null; waiting: number; saving: boolean; onResend: () => void };

// 남긴 뒤의 안내. 사진이 실패해도 글은 남아 있다
export default function Done({ place, tripId, waiting, saving, onResend }: Props) {
  return (
    <div className={styles.done} role="status">
      <h1>기록을 남겼어요</h1>
      <p>{place.name}의 지금 모습을 알려 주셔서 고마워요.</p>
      {waiting > 0 && (
        <div role="alert" className={styles.failed}>
          <p>사진 {waiting}장을 올리지 못했어요. 글은 잘 남았어요.</p>
          <Button aria-disabled={saving} onClick={onResend}>
            사진 다시 올리기
          </Button>
        </div>
      )}
      <div className={styles.go}>
        <ButtonLink look="ink" to={tripId ? `/trips/${tripId}` : '/records'} replace>
          {tripId ? '여행으로 돌아가기' : '내 기록 보기'}
        </ButtonLink>
        <ButtonLink to={`/places/${place.id}`} replace>
          장소로 돌아가기
        </ButtonLink>
      </div>
    </div>
  );
}
