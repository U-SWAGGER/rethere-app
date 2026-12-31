import { useCallback, useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { withTag } from '@/shared/lib';
import { api, ApiError } from '../api';
import type { TripMember } from '../api';
import { useAuth } from '../auth';
import ConfirmDialog from './ConfirmDialog';
import LinkMemberDialog from './LinkMemberDialog';
import LinkMyselfDialog from './LinkMyselfDialog';

const MAX = 12;

const label = (m: TripMember) =>
  m.owner
    ? '여행을 만든 사람'
    : {
        JOINED: '일행',
        INVITED: '아직 수락하지 않은 사람',
        NAME_ONLY: '이름만 적은 사람',
        LEFT: m.reinvited ? '나간 사람. 다시 초대했어요' : '나간 사람. 정산에는 남아 있어요',
      }[m.status];

// 정산에서도 뺀 사람은 보이지 않는다. 서버에는 줄이 남아 있다
const visible = (m: TripMember) => m.inSettlement || m.status === 'JOINED' || m.status === 'INVITED';

// invited가 바뀌면 목록을 새로 불러온다
type Props = { tripId: number; owner: boolean; invited: number; onInvite: () => void };

// 여행 화면의 "함께 가는 사람". 여행이 바뀌면 섞이지 않게 key에 여행 번호를 준다
export default function TripMembers({ tripId, owner, invited, onInvite }: Props) {
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [members, setMembers] = useState<TripMember[]>();
  const [name, setName] = useState('');
  const [asking, setAsking] = useState<TripMember>();
  const [linking, setLinking] = useState<{ name: TripMember; asked?: number }>();
  const [myself, setMyself] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  const busy = useRef(false);
  const title = useRef<HTMLHeadingElement>(null);
  const url = `/api/trips/${tripId}/members`;

  const load = useCallback(async () => {
    const list = (await api<TripMember[]>(url)).filter(visible);
    setMembers(list);
    return list;
  }, [url]);
  const fail = (text: string) => setMessage({ text, error: true });

  useEffect(() => {
    // 새로 부르면 "내보냈어요" 같은 전의 안내를 지운다
    setMessage(undefined);
    load().catch(() => fail('일행을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'));
  }, [load, invited]);

  // conflict는 409일 때의 글이다
  const save = async (request: () => Promise<void>, conflict: string) => {
    if (busy.current) return;
    busy.current = true;
    setMessage(undefined);
    try {
      await request();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 409) fail(conflict);
      else if (status === 400 || status === 403 || status === 404)
        // 그사이 다른 사람이 나갔거나 들어왔거나, 내가 더는 일행이 아니다
        await load().then(
          () => fail('저장하지 못했어요. 일행을 새로 불러왔으니 확인하고 다시 해 주세요.'),
          () => {
            setMembers(undefined);
            fail('이 여행의 일행을 볼 수 없어요.');
          },
        );
      else fail('저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      busy.current = false;
    }
  };

  const add = (e: FormEvent) => {
    e.preventDefault();
    const n = name.trim();
    if (!n) return;
    void save(async () => {
      const saved = await api<TripMember>(url, 'POST', { name: n });
      setMembers((list) => [...(list ?? []), saved]);
      setName('');
    }, '같은 이름이 있어요. 다르게 적어 주세요.');
  };

  // 참여한 사람은 나가거나 내보내고, 부른 사람은 초대를 취소하고, 나간 사람과 이름만 적은 사람은 정산에서 뺀다
  const waiting = (m: TripMember) => m.status === 'INVITED' || !!m.reinvited;
  const out = (m: TripMember) => m.status === 'JOINED' || waiting(m);
  const remove = (m: TripMember) =>
    save(
      async () => {
        await api(`${url}/${m.id}${out(m) ? '' : '/settlement'}`, 'DELETE');
        if (m.me) return navigate('/records/trips', { replace: true });
        // 바꾸기는 끝났다. 목록만 불러오지 못했으면 이 줄만 뺀다
        const list = await load().catch(() => {
          setMembers((old) => old?.filter((x) => x.id !== m.id));
          return [];
        });
        const stays = list.some((x) => x.id === m.id);
        setMessage({
          text:
            waiting(m)
              ? `${m.name} 님의 초대를 취소했어요.`
              : out(m)
                ? `${m.name} 님을 내보냈어요.${stays ? ' 정산에서는 계속 나눠요.' : ''}`
                : `${m.name} 님을 정산에서 뺐어요.`,
        });
        title.current?.focus();
      },
      `${m.name} 님이 낸 지출이 있어요. 낸 사람을 먼저 바꿔 주세요.`,
    );

  // 이름만 적은 사람과 이을 수 있는 일행
  const joined = members?.filter((m) => m.status === 'JOINED' && !m.owner) ?? [];
  const link = (m: TripMember, to: TripMember) =>
    save(async () => {
      await api(`${url}/${m.id}/link`, 'POST', { memberId: to.id });
      await load().catch(() => setMembers((old) => old?.filter((x) => x.id !== m.id)));
      setMessage({ text: `${m.name}, ${to.name} 님을 이었어요.` });
      title.current?.focus();
    }, '');

  // 본인이 자기라고 한 이름. 그 이름으로 낸 지출이 있어서 만든 사람의 확인을 기다린다
  const me = members?.find((m) => m.me);
  const names = members?.filter((m) => m.status === 'NAME_ONLY') ?? [];
  const requests = (members ?? []).flatMap((from) => {
    const name = names.find((m) => m.id === from.linkToId);
    return name && (owner || from.me) ? [{ from, name }] : [];
  });
  const cancel = (from: TripMember) =>
    save(async () => {
      await api(`${url}/${from.id}/link-request`, 'DELETE');
      await load().catch(() => setMembers((old) => old?.map((x) => (x.id === from.id ? { ...x, linkToId: undefined } : x))));
      setMessage({ text: from.me ? '연동을 취소했어요.' : `${from.name} 님의 연동을 거절했어요.` });
      title.current?.focus();
    }, '');

  const ask = (m: TripMember) =>
    m.me
      ? {
          title: '이 여행에서 나갈까요?',
          text: '바로 여행을 볼 수 없게 돼요. 지출이 있으면 정산에서는 계속 나눠요. 다시 들어오려면 초대를 받아야 해요.',
          action: '나가기',
        }
      : waiting(m)
        ? {
            title: `${withTag(m.name, m.tag)} 님의 초대를 취소할까요?`,
            text: '더는 수락할 수 없게 돼요.',
            action: '초대 취소',
          }
        : out(m)
          ? {
              title: `${withTag(m.name, m.tag)} 님을 내보낼까요?`,
              text: '바로 여행을 볼 수 없게 돼요. 지출이 있으면 정산에서는 계속 나눠요. 다시 부르려면 새로 초대해야 해요.',
              action: '내보내기',
            }
          : {
              title: `${withTag(m.name, m.tag)} 님을 정산에서 뺄까요?`,
              text: '남은 사람끼리 다시 나눠서 한 사람당 금액이 바뀌어요.',
              action: '정산에서 빼기',
            };

  return (
    <section className="tpb" aria-labelledby="member-title">
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '12px',
          marginBottom: owner ? '18px' : undefined,
        }}
      >
        <h2 className="h2" id="member-title" ref={title} tabIndex={-1}>
          함께 가는 사람
        </h2>
        {owner && (
          // 단추가 높아서 옆 칸의 제목과 어긋나지 않게 한다
          <button type="button" className="btn sec2" style={{ margin: '-8px 0' }} onClick={onInvite}>
            일행 초대
          </button>
        )}
      </div>
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? 'bad' : 'sub'} style={{ marginTop: '10px' }}>
          {message.text}
        </p>
      )}
      {members && (
        <>
          {requests.map(({ from, name }) => (
            <div key={from.id} className="box" style={{ marginTop: '14px', padding: '14px 16px', overflowWrap: 'anywhere' }}>
              <p>
                {from.me
                  ? `‘${name.name}’ 이름으로 낸 지출이 있어서, 여행을 만든 사람의 확인을 기다리고 있어요.`
                  : `${withTag(from.name, from.tag)} 님이 ‘${name.name}’ 이름이 본인이라고 해요.`}
              </p>
              <div style={{ marginTop: '10px', display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
                <button type="button" className="btn sec2" onClick={() => cancel(from)}>
                  {from.me ? '연동 취소' : '아니에요'}
                </button>
                {!from.me && (
                  <button type="button" className="btn pri" onClick={() => setLinking({ name, asked: from.id })}>
                    확인하기
                  </button>
                )}
              </div>
            </div>
          ))}
          <ul className="xl">
            {members.map((m) => (
              <li key={m.id} className="xr">
                <span className="av" data-g={m.status !== 'JOINED'} aria-hidden="true">
                  {[...m.name][0]}
                </span>
                <div style={{ paddingLeft: '12px' }}>
                  <strong style={{ fontWeight: '600' }}>{withTag(m.name, m.tag)}</strong>
                  <span className="cap" style={{ display: 'block' }}>
                    {label(m)}
                    {m.me && ', 나'}
                  </span>
                </div>
                {m.me && !m.owner && (
                  <button type="button" className="txt" style={{ fontSize: '15px' }} onClick={() => setAsking(m)}>
                    나가기
                  </button>
                )}
                {owner && m.status === 'NAME_ONLY' && joined.length > 0 && (
                  <button
                    type="button"
                    className="txt"
                    style={{ fontSize: '15px' }}
                    aria-label={`${m.name}, 가입한 사람과 잇기`}
                    onClick={() => setLinking({ name: m })}
                  >
                    가입한 사람과 잇기
                  </button>
                )}
                {owner && !m.me && (
                  <button
                    type="button"
                    className="ib"
                    aria-label={`${withTag(m.name, m.tag)} ${waiting(m) ? '초대 취소' : out(m) ? '내보내기' : '정산에서 빼기'}`}
                    onClick={() => setAsking(m)}
                  >
                    <svg
                      width="20"
                      height="20"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="1.8"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      aria-hidden="true"
                    >
                      <path d="M6 6l12 12M18 6 6 18" />
                    </svg>
                  </button>
                )}
              </li>
            ))}
          </ul>
          {!owner && names.length > 0 && !requests.length && (
            <div style={{ marginTop: '10px', display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
              <p className="cap">이름만 적은 사람 가운데 내가 있나요?</p>
              <button type="button" className="txt" style={{ flex: 'none', fontSize: '15px' }} onClick={() => setMyself(true)}>
                내 이름 연동하기
              </button>
            </div>
          )}
          <form style={{ marginTop: '16px' }} onSubmit={add}>
            <label className="lab" htmlFor="member-name">
              가입하지 않은 사람
            </label>
            <div style={{ display: 'flex', gap: '8px' }}>
              <input
                id="member-name"
                className="fld"
                maxLength={MAX}
                autoComplete="off"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="이름만 적기"
              />
              <button type="submit" className="btn sec2" style={{ flex: 'none' }}>
                더하기
              </button>
            </div>
            <p className="cap" style={{ marginTop: '8px' }}>
              정산할 때 인원으로 함께 세요. 이 사람은 여행을 볼 수 없어요.
            </p>
          </form>
        </>
      )}
      {asking && <ConfirmDialog {...ask(asking)} onConfirm={() => remove(asking)} onClose={() => setAsking(undefined)} />}
      {linking && (
        <LinkMemberDialog
          tripId={tripId}
          target={linking.name}
          asked={linking.asked}
          joined={joined}
          load={load}
          onLink={(to) => link(linking.name, to)}
          onClose={() => setLinking(undefined)}
        />
      )}
      {myself && me && (
        <LinkMyselfDialog
          tripId={tripId}
          me={me}
          names={names}
          onDone={() => load().catch(() => fail('일행을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'))}
          onClose={() => setMyself(false)}
        />
      )}
    </section>
  );
}
