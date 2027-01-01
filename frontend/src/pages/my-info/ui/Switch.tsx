import { useId } from 'react';
import styles from './MyInfo.module.css';

type Props = { title: string; note: string; label: string; on: boolean; saving: boolean; onChange: () => void };

// 켜고 끄는 설정 한 줄
export default function Switch({ title, note, label, on, saving, onChange }: Props) {
  const id = useId();
  return (
    <div className={styles.row}>
      <div className={styles.text}>
        <strong>{title}</strong>
        <small id={id}>{note}</small>
      </div>
      <button
        type="button"
        className={styles.switch}
        role="switch"
        aria-checked={on}
        aria-label={label}
        aria-describedby={id}
        aria-disabled={saving}
        onClick={() => !saving && onChange()}
      >
        <i />
      </button>
    </div>
  );
}
