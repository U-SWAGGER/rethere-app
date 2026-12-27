import { useEffect, useRef, useState } from 'react';

type Props = { label: string; placeholder: string; value: string; onChange: (text: string) => void; className?: string };

// 이름으로 거르는 칸. 글자를 다 적을 때까지 잠깐 기다렸다가 찾는다
export default function FilterInput({ label, placeholder, value, onChange, className }: Props) {
  const [text, setText] = useState(value);
  const sent = useRef(value);

  // 뒤로 가거나 조건을 지우면 칸도 따라 바뀐다. 내가 적어서 바뀐 것이면 그대로 둔다
  useEffect(() => {
    if (value === sent.current) return;
    sent.current = value;
    setText(value);
  }, [value]);

  const latest = useRef(onChange);
  latest.current = onChange;
  useEffect(() => {
    if (text === sent.current) return;
    const timer = setTimeout(() => {
      // 빈칸만 적으면 주소에는 남지 않는다
      sent.current = text.trim() ? text : '';
      latest.current(text);
    }, 300);
    return () => clearTimeout(timer);
  }, [text]);

  return (
    <input
      type="text"
      className={className}
      aria-label={label}
      placeholder={placeholder}
      maxLength={50}
      value={text}
      onChange={(e) => setText(e.target.value)}
    />
  );
}
