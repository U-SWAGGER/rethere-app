import { useEffect, useRef, useState } from 'react';
import type { FormEvent, KeyboardEvent } from 'react';
import { Link } from 'react-router';
import { area } from '@/entities/place';
import { Icon } from '@/shared/ui';
import { useHint } from '../model/useHint';
import styles from './SearchBox.module.css';

type Props = {
  value: string;
  onSubmit: (q: string) => void;
  label: string;
  placeholder: string;
  autoFocus?: boolean;
};

// 찾기 칸. 적는 동안 작품 3편과 장소 4곳을 추천한다
export function SearchBox({ value, onSubmit, label, placeholder, autoFocus }: Props) {
  const [text, setText] = useState(value);
  const [open, setOpen] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLInputElement>(null);
  const hints = useRef<HTMLDivElement>(null);

  // 뒤로 가거나 추천 말을 고르면 칸도 따라 바뀐다
  useEffect(() => {
    setText(value);
    setOpen(false);
  }, [value]);

  const word = text.trim();
  const hint = useHint(open && word !== value.trim() ? word : '');

  const submit = (e: FormEvent) => {
    e.preventDefault();
    setOpen(false);
    if (word) onSubmit(word);
  };
  // 아래 화살표로 추천에 들어가고, Esc로 닫는다
  const keys = (e: KeyboardEvent) => {
    if (e.key === 'Escape') {
      // 추천에 있었으면 칸으로 돌아온다. 닫히면서 자리를 잃지 않게 한다
      if (hints.current?.contains(document.activeElement)) input.current?.focus();
      setOpen(false);
    }
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      const links = [...(hints.current?.querySelectorAll('a') ?? [])];
      if (links.length === 0) return;
      e.preventDefault();
      const at = links.indexOf(document.activeElement as HTMLAnchorElement);
      const next = e.key === 'ArrowDown' ? at + 1 : at < 0 ? links.length - 1 : at - 1;
      if (next < 0) input.current?.focus();
      else links[Math.min(next, links.length - 1)].focus();
    }
  };

  return (
    <div
      className={styles.find}
      ref={box}
      onKeyDown={keys}
      // 칸과 추천 밖으로 나가면 닫는다
      onBlur={(e) => !box.current?.contains(e.relatedTarget) && setOpen(false)}
    >
      <form className={styles.box} role="search" onSubmit={submit}>
        <Icon name="search" size={22} />
        <input
          ref={input}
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
            className={styles.clear}
            aria-label="지우기"
            onClick={() => {
              setText('');
              input.current?.focus();
            }}
          >
            <Icon name="x" size={20} />
          </button>
        )}
        <button type="submit" className={styles.go} aria-label="찾기">
          <Icon name="arrow-right" size={20} />
        </button>
      </form>
      {hint && (
        <div className={styles.hints} ref={hints} role="group" aria-label="추천">
          {hint.works.slice(0, 3).map((w) => (
            <Link key={`w${w.id}`} to={`/works/${w.id}`}>
              <strong>{w.title}</strong>
              <span>
                {w.type}
                {w.year && ` ${w.year}`}
              </span>
            </Link>
          ))}
          {hint.places.slice(0, 4).map((p) => (
            <Link key={`p${p.placeId}`} to={`/places/${p.placeId}`}>
              <strong>{p.name}</strong>
              <span>{area(p.address) ?? p.works[0]?.title}</span>
            </Link>
          ))}
          {hint.works.length + hint.places.length === 0 && <p>등록된 곳이 없어요</p>}
        </div>
      )}
    </div>
  );
}
