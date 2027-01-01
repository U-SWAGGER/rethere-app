import { useSyncExternalStore } from 'react';

/** 화면이 이 폭보다 좁거나 같은지. 모양만 다르면 CSS로 바꾸고, 그릴 내용이 다를 때만 쓴다 */
export function useNarrow(maxWidth: number) {
  const query = `(max-width: ${maxWidth}px)`;
  return useSyncExternalStore(
    (changed) => {
      const media = window.matchMedia(query);
      media.addEventListener('change', changed);
      return () => media.removeEventListener('change', changed);
    },
    () => window.matchMedia(query).matches,
  );
}
