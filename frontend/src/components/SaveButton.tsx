import type { VisitState } from '../api';
import type { Saved } from '../useSaved';

type Props = { place: { id: number; name: string; visitState: VisitState }; saved: Saved; icon?: boolean };

// 장소를 "저장한 곳"에 넣고 뺀다. 없어진 촬영지는 새로 저장하지 않고, 이미 저장했으면 뺄 수 있다. icon이면 그림만 보인다
export default function SaveButton({ place: p, saved, icon }: Props) {
  const on = saved.has(p.id);
  const note = saved.note?.placeId === p.id ? saved.note : undefined;
  return (
    <>
      {(on || p.visitState !== 'GONE') && (
        <button
          type="button"
          className={icon ? 'wk-sv' : 'pl-line'}
          aria-pressed={on}
          aria-label={`${p.name} 저장`}
          disabled={!saved.ready}
          onClick={() => saved.save(p.id, !on)}
        >
          <svg
            width="19"
            height="19"
            viewBox="0 0 24 24"
            fill={on ? 'currentColor' : 'none'}
            stroke="currentColor"
            strokeWidth="1.5"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M6 3.500h12v17L12 16l-6 4.500Z" />
          </svg>
          {!icon && (on ? '저장됨' : '저장')}
        </button>
      )}
      <span role="status" className={note?.error ? 'sv-n bad' : 'sv-n'}>
        {note?.text}
      </span>
    </>
  );
}
