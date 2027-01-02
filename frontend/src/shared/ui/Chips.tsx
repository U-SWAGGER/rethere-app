import styles from './Chips.module.css';

type Props<V extends string> = {
  /** 무엇을 고르는지. 화면 낭독기가 읽는다 */
  label: string;
  options: { value: V; label: string }[];
  value: V;
  onChange: (value: V) => void;
};

// 하나만 고르는 둥근 단추 묶음. 값이 빈 글자인 것은 "전체"처럼 고르지 않은 것이라 옅게 보인다
export function Chips<V extends string>({ label, options, value, onChange }: Props<V>) {
  return (
    <div role="group" aria-label={label} className={styles.chips}>
      {options.map((o) => (
        <button key={o.value} type="button" aria-pressed={o.value === value} data-all={o.value === ''} onClick={() => onChange(o.value)}>
          {o.label}
        </button>
      ))}
    </div>
  );
}
