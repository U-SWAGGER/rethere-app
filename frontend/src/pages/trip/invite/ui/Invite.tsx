import type { ReactNode } from 'react';
import { useParams } from 'react-router';
import { useMember } from '@/entities/user';
import { until } from '@/shared/lib';
import { Button, ButtonLink, Notice } from '@/shared/ui';
import { useInvite } from '../model/useInvite';
import styles from './Invite.module.css';

// 전에 보낸 초대 링크. 링크로 들어오는 것은 없앴고(#224) 안내만 한다
export function OldInvite() {
  return (
    <Page>
      <h1>쓸 수 없는 초대예요</h1>
      <p>이제 링크로는 초대하지 않아요. 보낸 사람에게 내 친구 코드를 알려 주고 다시 초대해 달라고 해 주세요.</p>
      <div className={styles.actions}>
        <ButtonLink to="/friends">내 친구 코드 보기</ButtonLink>
      </div>
    </Page>
  );
}

/** 일행 초대 수락. 초대받은 사람만 볼 수 있어서 로그인해야 한다 */
export function Invite() {
  const { tripId } = useParams();
  const me = useMember();
  return me && <Accept key={`${me.id}-${tripId}`} tripId={tripId!} />;
}

// 수락하기 전에는 여행 제목, 초대한 사람, 끝나는 때만 보인다
function Accept({ tripId }: { tripId: string }) {
  const { invite, failure, error, busy, accept, retry } = useInvite(tripId);

  if (failure === 'ended')
    return (
      <Page>
        <h1>쓸 수 없는 초대예요</h1>
        <p>기간이 끝났거나 초대가 취소됐어요. 함께 가려면 다시 초대해 달라고 해 주세요.</p>
        <div className={styles.actions}>
          <ButtonLink to="/">첫 화면으로</ButtonLink>
        </div>
      </Page>
    );
  if (!invite)
    return (
      <Page>
        {failure ? (
          <Notice alert title="초대를 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
            잠시 뒤에 다시 시도해 주세요.
          </Notice>
        ) : (
          <p role="status">불러오고 있어요.</p>
        )}
      </Page>
    );
  return (
    <Page>
      <p>{invite.inviterName} 님이 함께 가자고 해요</p>
      <h1>{invite.title}</h1>
      <p>수락하면 일정을 함께 수정하고 정산과 메모를 같이 쓸 수 있어요.</p>
      <div className={styles.actions}>
        {/* 보내는 동안 단추를 끄면 키보드의 위치가 사라져서 aria-disabled로 둔다 */}
        <Button look="ink" aria-disabled={busy} onClick={accept}>
          수락하기
        </Button>
        <ButtonLink to="/">다음에 할게요</ButtonLink>
      </div>
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
      {invite.expiresAt && <small>이 초대는 {until(invite.expiresAt)}까지 쓸 수 있어요.</small>}
    </Page>
  );
}

function Page({ children }: { children: ReactNode }) {
  return (
    <section className={styles.page}>
      <title>일행 초대 | Re:There</title>
      <meta name="robots" content="noindex" />
      {children}
    </section>
  );
}
