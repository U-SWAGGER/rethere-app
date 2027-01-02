import { useRef, useState } from 'react';
import { Button } from '@/shared/ui';
import parts from './Parts.module.css';

// 링크 하나와 복사 단추. path가 없으면 아직 만드는 중이다
export default function CopyLink({ label, path }: { label: string; path?: string }) {
  const input = useRef<HTMLInputElement>(null);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  const copy = () =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(input.current!.value))
      .then(
        () => setMessage({ text: `${label}를 복사했어요.` }),
        () => {
          input.current?.select();
          setMessage({ text: '복사하지 못했어요. 링크를 직접 복사해 주세요.', error: true });
        },
      );

  return (
    <>
      <div className={parts.inline}>
        <input
          ref={input}
          className={parts.input}
          readOnly
          aria-label={label}
          value={path ? location.origin + path : ''}
          placeholder="링크를 만들고 있어요"
        />
        <Button look="ink" disabled={!path} onClick={copy}>
          복사
        </Button>
      </div>
      <p role={message?.error ? 'alert' : 'status'} className={message?.error ? parts.error : parts.sub}>
        {message?.text}
      </p>
    </>
  );
}
