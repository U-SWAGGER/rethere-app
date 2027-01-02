import styles from './HomeBody.module.css';

// 맨 아래의 필름. 해 질 녘의 산과 탑이 비친다. 꼬리말까지 이어진다. 새로 그렸다 (#380)
export default function Dusk() {
  return (
    <svg className={styles.dusk} viewBox="0 0 1440 130" preserveAspectRatio="xMaxYMid slice" aria-hidden="true">
      <defs>
        <linearGradient id="dusk-sky" gradientUnits="userSpaceOnUse" x1="0" x2="1440">
          <stop offset="0.12" className={styles.night} />
          <stop offset="0.5" className={styles.evening} />
          <stop offset="1" className={styles.glow} />
        </linearGradient>
        <clipPath id="dusk-film">
          <path d="M-1000 -60C-300 -20 120 22 700 26S1200 28 1440 26V130H-1000Z" />
        </clipPath>
      </defs>
      <g clipPath="url(#dusk-film)">
        <rect x="-1000" width="2440" height="130" fill="url(#dusk-sky)" />
        <g className={styles.hill} transform="translate(0 15.6) scale(1 0.65)">
          <path d="M-1000 176V150H300C420 146 520 150 620 138s96-22 160-14 120 20 200 6 104-40 148-36 96 26 160 30 110-10 152-4V176Z" />
          <path d="M1104 100h10l-2-30h4V58h-4L1109 26l-3 32h-4v12h4zM780 126h6l-1-18h3v-7h-3l-2-20-2 20h-3v7h3z" />
        </g>
        <path d="M-1000 -40C-300 0 120 42 700 46S1200 48 1440 46" className={styles.holes} />
      </g>
    </svg>
  );
}
