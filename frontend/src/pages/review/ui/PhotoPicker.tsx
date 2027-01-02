import { useRef, useState } from 'react';
import { Icon } from '@/shared/ui';
import { PHOTO_MAX, shrink } from '../model/photos';
import type { Picked } from '../model/useReviewForm';
import styles from './PhotoPicker.module.css';

type Props = { photos: Picked[]; onAdd: (added: Picked[]) => void; onRemove: (photo: Picked) => void; disabled: boolean };

// 리뷰에 넣을 사진을 고른다. 올리는 일은 리뷰를 저장한 뒤에 한다
export default function PhotoPicker({ photos, onAdd, onRemove, disabled }: Props) {
  const input = useRef<HTMLInputElement>(null);
  const [message, setMessage] = useState('');
  const [reading, setReading] = useState(false);

  const pick = async (files: File[]) => {
    const room = PHOTO_MAX - photos.length;
    setReading(true);
    setMessage('');
    const added: Picked[] = [];
    let broken = 0;
    // 큰 사진을 한꺼번에 열면 휴대폰의 메모리가 모자랄 수 있다
    for (const file of files.slice(0, room)) {
      try {
        const blob = await shrink(file);
        added.push({ blob, url: URL.createObjectURL(blob) });
      } catch {
        broken++;
      }
    }
    onAdd(added);
    setReading(false);
    setMessage(
      [
        broken > 0 && `${broken}장은 열 수 없는 파일이에요. JPG나 PNG 사진을 골라 주세요.`,
        files.length > room && `사진은 ${PHOTO_MAX}장까지 넣을 수 있어요.`,
      ]
        .filter(Boolean)
        .join(' '),
    );
  };

  return (
    <div className={styles.picker}>
      <div className={styles.photos}>
        {photos.map((p, i) => (
          <span key={p.url}>
            <img src={p.url} alt={`고른 사진 ${i + 1}`} />
            <button
              type="button"
              aria-label={`고른 사진 ${i + 1} 빼기`}
              aria-disabled={disabled}
              onClick={() => {
                if (disabled) return;
                setMessage('');
                onRemove(p);
              }}
            >
              <Icon name="x" size={14} stroke={2.4} />
            </button>
          </span>
        ))}
        {photos.length < PHOTO_MAX && (
          <button
            type="button"
            className={styles.add}
            aria-disabled={disabled || reading}
            onClick={() => !disabled && !reading && input.current?.click()}
          >
            <Icon name="camera" size={22} />
            {reading ? '사진 여는 중' : '사진 추가'}
            <small>
              {photos.length} / {PHOTO_MAX}
            </small>
          </button>
        )}
        <input
          ref={input}
          type="file"
          accept="image/*"
          multiple
          hidden
          onChange={(e) => {
            const files = [...(e.target.files ?? [])];
            // 비워 두지 않으면 뺀 사진을 다시 골라도 아무 일도 없다
            e.target.value = '';
            if (files.length) void pick(files);
          }}
        />
      </div>
      <p role="status" className={styles.message}>
        {message}
      </p>
      <p className={styles.rule}>
        직접 찍은 사진만 {PHOTO_MAX}장까지 올려 주세요. 작품 장면이나 다른 사람 얼굴, 누군가 사는 집이 드러난 사진은 올릴 수 없어요.
        사진에 담긴 촬영 위치는 지우고 저장해요.
      </p>
    </div>
  );
}
