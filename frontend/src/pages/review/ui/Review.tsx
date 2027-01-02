import type { ReactNode } from 'react';
import { Link, useParams } from 'react-router';
import { useMember } from '@/entities/user';
import { Button, Icon, NotFound, Notice } from '@/shared/ui';
import { useLoad } from '../model/useLoad';
import Form from './Form';
import styles from './Review.module.css';

// 리뷰 쓰기
export function Review() {
  const { placeId } = useParams();
  const me = useMember();
  return me && <Load key={placeId} placeId={placeId} />;
}

// 내 리뷰 고치기
export function ReviewEdit() {
  const { reviewId } = useParams();
  const me = useMember();
  return me && <Load key={reviewId} reviewId={reviewId} />;
}

function Load({ placeId, reviewId }: { placeId?: string; reviewId?: string }) {
  const { found, failure, retry } = useLoad({ placeId, reviewId });
  const name = reviewId ? '리뷰 고치기' : '리뷰 쓰기';

  if (failure === 'missing') return <NotFound />;
  if (!found)
    return (
      <Page title={name} back={reviewId ? { to: '/records', name: '내 기록' } : { to: `/places/${placeId}`, name: '장소로 돌아가기' }}>
        {failure ? (
          <Notice alert title="불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
            잠시 뒤에 다시 시도해 주세요.
          </Notice>
        ) : (
          <p role="status" className={styles.wait}>
            불러오고 있어요.
          </p>
        )}
      </Page>
    );

  const { place, review } = found;
  return (
    <Page title={`${place.name} ${name}`} back={{ to: `/places/${place.id}`, name: place.name }}>
      {place.locationOpen ? (
        <Form place={place} review={review} />
      ) : (
        <p className={styles.wait}>정확한 위치를 공개하지 않는 곳이라 리뷰를 {review ? '고칠 수 없어요' : '받지 않아요'}.</p>
      )}
    </Page>
  );
}

type PageProps = { title: string; back: { to: string; name: string }; children: ReactNode };

// 불러오는 동안과 실패했을 때도 돌아갈 수 있게 틀을 함께 쓴다
function Page({ title, back, children }: PageProps) {
  return (
    <div className={styles.page}>
      <title>{`${title} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <Link to={back.to} className={styles.back}>
        <Icon name="chevron-left" size={18} />
        <span>{back.name}</span>
      </Link>
      {children}
    </div>
  );
}
