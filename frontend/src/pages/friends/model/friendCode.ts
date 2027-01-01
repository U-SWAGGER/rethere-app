export const CODE_LENGTH = 8;

/** 붙여 넣은 글의 빈칸을 뺀 다음에 자른다 */
export const cleanCode = (text: string) => text.replace(/\s/g, '').toUpperCase().slice(0, CODE_LENGTH);

/** 요청할 수 없으면 까닭을 준다. 없는 코드인지는 서버가 안다 */
export function codeError(code: string, mine: string | undefined): string | undefined {
  if (code.length !== CODE_LENGTH) return '코드 여덟 자리를 모두 적어 주세요.';
  if (code === mine) return '내 코드예요. 친구의 코드를 적어 주세요.';
}
