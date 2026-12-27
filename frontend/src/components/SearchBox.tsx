import { useEffect, useRef, useState } from 'react';
import type { FormEvent, KeyboardEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api';
import type { SearchResult } from '../api';
import { area } from '../area';

type Props = {
  value: string;
  onSubmit: (q: string) => void;
  label: string;
  placeholder: string;
  id: string;
  autoFocus?: boolean;
};

// 찾기 칸. 적는 동안 작품 3편과 장소 4곳을 추천한다. 첫 화면(#17)도 이것을 쓴다
export default function SearchBox({ value, onSubmit, label, placeholder, id, autoFocus }: Props) {
  const [text, setText] = useState(value);
  const [open, setOpen] = useState(false);
  const [hint, setHint] = useState<{ text: string; result: SearchResult }>();
  const box = useRef<HTMLDivElement>(null);

  // 뒤로 가거나 추천 말을 고르면 칸도 따라 바뀐다
  useEffect(() => {
    setText(value);
    setOpen(false);
  }, [value]);

  const word = text.trim();
  useEffect(() => {
    if (!open || !word || word === value.trim()) return;
    let old = false;
    // 글자를 다 적을 때까지 잠깐 기다린다
    const timer = setTimeout(() => {
      api<SearchResult>(`/api/search?q=${encodeURIComponent(word)}`)
        .then((result) => !old && setHint({ text: word, result }))
        .catch(() => {});
    }, 200);
    return () => {
      old = true;
      clearTimeout(timer);
    };
  }, [word, open]);

  const shown = open && word && word !== value.trim() && hint?.text === word ? hint.result : undefined;
  const submit = (e: FormEvent) => {
    e.preventDefault();
    setOpen(false);
    if (word) onSubmit(word);
  };
  // 아래 화살표로 추천에 들어가고, Esc로 닫는다
  const keys = (e: KeyboardEvent) => {
    if (e.key === 'Escape') setOpen(false);
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      const links = [...(box.current?.querySelectorAll<HTMLElement>('.sug a') ?? [])];
      if (links.length === 0) return;
      e.preventDefault();
      const at = links.indexOf(document.activeElement as HTMLElement);
      const next = e.key === 'ArrowDown' ? at + 1 : at < 0 ? links.length - 1 : at - 1;
      if (next < 0) document.getElementById(id)?.focus();
      else links[Math.min(next, links.length - 1)].focus();
    }
  };

  return (
    <div
      className="find"
      ref={box}
      onKeyDown={keys}
      // 칸과 추천 밖으로 나가면 닫는다
      onBlur={(e) => !box.current?.contains(e.relatedTarget) && setOpen(false)}
    >
      <form className="sbox" role="search" onSubmit={submit}>
        <svg className="sbox-i" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M11 18.200a7.200 7.200 0 1 0 0-14.400 7.200 7.200 0 0 0 0 14.400M16.300 16.300 20.500 20.500" />
        </svg>
        <input
          id={id}
          type="text"
          aria-label={label}
          placeholder={placeholder}
          autoComplete="off"
          autoFocus={autoFocus}
          maxLength={50}
          value={text}
          onChange={(e) => {
            setText(e.target.value);
            setOpen(true);
          }}
        />
        {text && (
          <button
            type="button"
            className="ib"
            aria-label="지우기"
            onClick={() => {
              setText('');
              document.getElementById(id)?.focus();
            }}
          >
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" aria-hidden="true">
              <path d="M6 6l12 12M18 6 6 18" />
            </svg>
          </button>
        )}
        <button type="submit" className="go" aria-label="찾기">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M4 12h15M13 6l6 6-6 6" />
          </svg>
        </button>
      </form>
      {shown && (
        <div className="sug" aria-label="추천">
          {shown.works.slice(0, 3).map((w) => (
            <Link key={`w${w.id}`} to={`/works/${w.id}`}>
              <strong>{w.title}</strong>
              <span className="cap">
                {w.type}
                {w.year && ` ${w.year}`}
              </span>
            </Link>
          ))}
          {shown.places.slice(0, 4).map((p) => (
            <Link key={`p${p.placeId}`} to={`/places/${p.placeId}`}>
              <strong>{p.name}</strong>
              <span className="cap">{area(p.address) ?? p.works[0]?.title}</span>
            </Link>
          ))}
          {shown.works.length + shown.places.length === 0 && <p className="sug-0">등록된 곳이 없어요</p>}
        </div>
      )}
    </div>
  );
}
