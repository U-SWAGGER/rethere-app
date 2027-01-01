export const EMPTY = { workTitle: '', episode: '', scene: '', link: '' };
export type Form = typeof EMPTY;

/** 꼭 적어야 하는 것이 비었으면 그 안내 */
export const missing = (form: Form) =>
  form.workTitle.trim() && form.scene.trim() ? undefined : '작품 이름과 기억나는 장면을 적어 주세요.';

/** 보낼 값. 서버는 장면을 한 줄만 받는다 */
export const toBody = (form: Form) => ({ ...form, scene: form.scene.replace(/\s+/g, ' ') });

/** 보내지 못했을 때의 안내. 401은 로그인 창이 알린다 */
export function failText(status: number): string {
  if (status === 429) return '하루에 보낼 수 있는 만큼 보냈어요. 내일 다시 보내 주세요.';
  if (status === 404) return '그사이 찾기가 끝난 요청이에요.';
  if (status === 400) return '쓸 수 없는 글자나 주소가 있어요. 링크는 https://로 시작해야 해요.';
  return '보내지 못했어요. 잠시 뒤에 다시 눌러 주세요.';
}
