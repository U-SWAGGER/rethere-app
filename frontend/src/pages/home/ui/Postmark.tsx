import styles from './Postmark.module.css';

// 우표 도장 장식. 새로 그렸다 (#380)
export default function Postmark({ id, className }: { id: string; className: string }) {
  return (
    <svg className={`${styles.mark} ${className}`} width="440" height="220" viewBox="0 0 440 220" aria-hidden="true">
      <defs>
        <path id={`${id}-ring`} d="M100 110m-71 0a71 71 0 1 1 142 0a71 71 0 1 1 -142 0" />
        {/* 잉크가 고르지 않게 찍힌 모양 */}
        <filter id={`${id}-ink`} x="-5%" y="-5%" width="110%" height="110%">
          <feTurbulence type="fractalNoise" baseFrequency="0.8" numOctaves="2" seed="7" result="noise" />
          <feDisplacementMap in="SourceGraphic" in2="noise" scale="2" result="rough" />
          <feColorMatrix in="noise" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 -5 3.2" result="gaps" />
          <feComposite in="rough" in2="gaps" operator="in" />
        </filter>
      </defs>
      <g filter={`url(#${id}-ink)`}>
        <circle cx="100" cy="110" r="95" strokeWidth="2.4" />
        <circle cx="100" cy="110" r="89" />
        <circle cx="100" cy="110" r="58" />
        <text>
          <textPath href={`#${id}-ring`} textLength="436">
            RE:THERE · FILM TRAVEL · KOREA ·
          </textPath>
        </text>
        <path
          className={styles.plane}
          transform="translate(100 108) rotate(58) scale(2.9)"
          d="M0 -13C1.3 -13 1.9 -10.5 1.9 -8V-3.5L13 4V6.6L1.9 3V9.5L5.2 12V14L0 12.6 -5.2 14V12L-1.9 9.5V3L-13 6.6V4L-1.9 -3.5V-8C-1.9 -10.5 -1.3 -13 0 -13Z"
        />
        {[0, 1, 2, 3].map((i) => (
          <path key={i} d={`M196 ${92 + i * 17}c40 -12 66 -28 104 -30s68 -22 130 -28`} />
        ))}
      </g>
    </svg>
  );
}
