import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api, ApiError } from '../api';
import { area } from '../area';
import { useAuth } from '../auth';
import ConfirmDialog from '../components/ConfirmDialog';
import ListDialog from '../components/ListDialog';
import PlaceStat from '../components/PlaceStat';
import { pickList } from '../lists';
import type { Lists, SavedPlace } from '../lists';

// 내 기록의 저장한 곳. 고른 목록은 주소에만 둔다. 장소 사진이 아직 없어서 찾기처럼 줄로 보여준다
export default function Saved() {
  const { openLogin } = useAuth();
  const [params, setParams] = useSearchParams();
  const [data, setData] = useState<Lists>();
  const [failed, setFailed] = useState(false);
  // 목록에 넣을 장소. 'new'면 새 목록만 만든다
  const [dialog, setDialog] = useState<SavedPlace | 'new'>();
  const [asking, setAsking] = useState(false);
  const [note, setNote] = useState('');
  const [error, setError] = useState('');
  const queue = useRef(Promise.resolve());
  const status = useRef<HTMLParagraphElement>(null);

  const load = () => api<Lists>('/api/lists').then(setData);
  const first = () => {
    setFailed(false);
    load().catch(() => setFailed(true));
  };
  useEffect(first, []);

  if (failed)
    return (
      <div role="alert" style={{ paddingTop: '32px' }}>
        <p className="bad">저장한 곳을 불러오지 못했어요.</p>
        <button type="button" className="txt" onClick={first}>
          다시 불러오기
        </button>
      </div>
    );
  if (!data) return null;

  const [all, ...named] = data.lists;
  const { list, places } = pickList(data, Number(params.get('list')));
  const show = (id?: number) => {
    setNote('');
    setError('');
    setParams(id ? { list: String(id) } : {}, { replace: true, preventScrollReset: true });
  };

  // 여러 곳을 빨리 눌러도 하나씩 차례로 보낸다. 누른 단추가 사라지므로 키보드의 위치를 결과로 옮긴다
  const remove = (path: string, done: string) => {
    queue.current = queue.current.then(async () => {
      setNote('');
      setError('');
      try {
        await api(path, 'DELETE');
        setNote(done);
        status.current?.focus();
      } catch (e) {
        const code = e instanceof ApiError ? e.status : 0;
        if (code === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        // 다른 창에서 이미 지운 목록이다
        else if (code === 404) setNote(done);
        else setError('바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
      }
      await load().catch(() => {});
    });
  };

  return (
    <div style={{ paddingTop: '28px' }}>
      <div className="chips">
        <button type="button" className="chip" aria-pressed={!list} onClick={() => show()}>
          전체 <span className="chip-n">{all.placeIds.length}</span>
        </button>
        {named.map((l) => (
          <button key={l.id} type="button" className="chip" aria-pressed={l === list} onClick={() => show(l.id)}>
            {l.name} <span className="chip-n">{l.placeIds.length}</span>
          </button>
        ))}
        <button type="button" className="txt" style={{ marginLeft: '8px', fontSize: '15px' }} onClick={() => setDialog('new')}>
          <svg
            width="18"
            height="18"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            aria-hidden="true"
          >
            <path d="M12 5v14M5 12h14" />
          </svg>
          새 목록
        </button>
        {list && (
          <button type="button" className="txt" style={{ marginLeft: 'auto', fontSize: '15px' }} onClick={() => setAsking(true)}>
            이 목록 지우기
          </button>
        )}
      </div>
      <p ref={status} role="status" tabIndex={-1} className="sub" style={{ marginTop: '10px', outline: 'none' }}>
        {note}
      </p>
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
      {places.length > 0 ? (
        <ul className="srows" style={{ marginTop: '14px' }}>
          {places.map((p) => (
            <Row
              key={p.placeId}
              place={p}
              onList={() => setDialog(p)}
              onRemove={() =>
                remove(
                  `/api/lists/${all.id}/places/${p.placeId}`,
                  `저장한 곳${named.some((l) => l.placeIds.includes(p.placeId)) ? '과 목록' : ''}에서 뺐어요.`,
                )
              }
            />
          ))}
        </ul>
      ) : list ? (
        <div className="empty">
          <p className="h3">이 목록은 비어 있어요</p>
          <p className="sub">‘전체’에서 장소의 ‘목록에 넣기’를 누르면 여기에 모여요.</p>
        </div>
      ) : (
        <div className="empty">
          <p className="h3">저장한 곳이 없어요</p>
          <p className="sub">마음에 드는 장소에서 저장을 누르면 여기에 모여요.</p>
          <Link to="/works" className="btn pri">
            작품 둘러보기
          </Link>
        </div>
      )}
      {dialog && (
        <ListDialog
          place={dialog === 'new' ? undefined : dialog}
          lists={named}
          reload={load}
          onCreated={show}
          onClose={() => setDialog(undefined)}
        />
      )}
      {asking && list && (
        <ConfirmDialog
          title={`‘${list.name}’ 목록을 지울까요?`}
          text="목록만 지워지고 저장한 곳은 그대로 남아요."
          action="지우기"
          onConfirm={() => remove(`/api/lists/${list.id}`, '목록을 지웠어요. 저장한 곳은 그대로예요.')}
          onClose={() => setAsking(false)}
        />
      )}
    </div>
  );
}

function Row({ place: p, onList, onRemove }: { place: SavedPlace; onList: () => void; onRemove: () => void }) {
  const name = p.name ?? '볼 수 없는 장소';
  const where = area(p.address);
  return (
    <li className="svd">
      {p.name && p.visitState && p.access ? (
        <Link className="srow" to={`/places/${p.placeId}`}>
          <strong>{name}</strong>
          <span className="sub">
            {[where, p.works.map((w) => w.title).join(', ')].filter(Boolean).join(' · ')}
          </span>
          <PlaceStat place={{ visitState: p.visitState, access: p.access, lastCheckedOn: p.lastCheckedOn }} />
        </Link>
      ) : (
        <div className="srow">
          <strong>{name}</strong>
        </div>
      )}
      <div>
        {p.name && (
          <button type="button" className="txt" aria-label={`${name} 목록에 넣기`} onClick={onList}>
            목록에 넣기
          </button>
        )}
        <button type="button" className="txt" aria-label={`${name} 저장 빼기`} onClick={onRemove}>
          저장 빼기
        </button>
      </div>
    </li>
  );
}
