const RETURN_TO = 'returnTo';
const SAVE_PLACE = 'savePlace';

// 로그인 회사에 다녀오면 화면이 새로 열리므로 보던 주소와 저장하려던 장소를 이 탭에 적어 둔다.
// 저장이 아닌 일로 로그인하면 전에 적어 둔 장소를 지운다. 누른 적 없는 때에 저장되지 않게 한다
export function rememberPage(savePlaceId?: number) {
  sessionStorage.setItem(RETURN_TO, location.pathname + location.search);
  if (savePlaceId) sessionStorage.setItem(SAVE_PLACE, String(savePlaceId));
  else sessionStorage.removeItem(SAVE_PLACE);
}

export function takeSavePlace(): number | undefined {
  const id = Number(sessionStorage.getItem(SAVE_PLACE));
  sessionStorage.removeItem(SAVE_PLACE);
  return id || undefined;
}

// 우리 사이트 안의 주소만 쓴다. //다른사이트.com 이나 /\다른사이트.com 은 밖으로 나가는 주소다
export function takeReturnTo() {
  const to = sessionStorage.getItem(RETURN_TO) ?? '/';
  sessionStorage.removeItem(RETURN_TO);
  return /^\/(?![/\\])/.test(to) ? to : '/';
}
