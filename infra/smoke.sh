#!/usr/bin/env bash
# 배포용 구성을 빈 DB로 새로 켜서 확인하고 모두 지운다. 저장소 어디에서나 실행한다: bash infra/smoke.sh
# 프로젝트 이름과 포트가 달라 개발용 DB, 켜 둔 배포 구성과 섞이지 않는다
set -euo pipefail
cd "$(dirname "$0")"

# .env에 진짜 DB 주소가 있어도 쓰지 않게 모두 여기서 정한다. 비밀번호는 한 번 쓰고 버린다
export POSTGRES_DB=rethere POSTGRES_USER=rethere POSTGRES_PASSWORD
POSTGRES_PASSWORD=$(openssl rand -hex 16)
export SPRING_DATASOURCE_URL= KAKAO_CLIENT_ID= KAKAO_CLIENT_SECRET= WEB_BIND=127.0.0.1 HTTP_PORT=18080 HTTPS_PORT=18443
# https는 Caddy가 스스로 만든 시험용 인증서로 확인한다
export SITE_ADDRESS="http://localhost, https://localhost"
HTTP=http://localhost:$HTTP_PORT
HTTPS=https://localhost:$HTTPS_PORT

dc() { docker compose -p rethere-smoke -f compose.deploy.yaml --profile local-db "$@"; }
cleanup() {
  code=$?
  trap - EXIT
  if [ "$code" -ne 0 ]; then
    dc ps -a || true
    dc logs --tail 60 || true
  fi
  dc down -v --remove-orphans --rmi local >/dev/null 2>&1 || echo "정리하지 못했다: docker compose -p rethere-smoke down -v"
  exit "$code"
}
trap cleanup EXIT

fail() { echo "실패: $1" >&2; exit 1; }
ok() { echo "통과: $1"; }
get() { curl -sk --max-time 10 "$@"; }
status() { get -o /dev/null -w '%{http_code}' "$@"; }
expect() { # 이름, 바라는 상태, curl에 넘길 값
  local name=$1 want=$2 got
  shift 2
  got=$(status "$@") || true
  [ "$got" = "$want" ] || fail "$name: $want 이어야 하는데 $got"
  ok "$name ($got)"
}

dc down -v --remove-orphans >/dev/null 2>&1 || true # 지난번에 끊겨서 남은 것
dc build
dc up -d --wait --wait-timeout 180

files=$(ls ../backend/src/main/resources/db/migration/V*.sql | wc -l | tr -d ' ')
applied=$(dc exec -T db psql -U rethere -d rethere -tAc "SELECT count(*) FROM flyway_schema_history WHERE success" | tr -d '\r')
[ "$applied" = "$files" ] || fail "Flyway: 파일은 $files개인데 $applied개만 들어갔다"
ok "빈 DB에 Flyway $applied개"

for path in / /works; do
  expect "화면 $path" 200 "$HTTP$path"
  get "$HTTP$path" | grep -q 'id="root"' || fail "$path 가 화면이 아니다"
done
has() { get "$HTTP$1" | grep -F -- "$2" >/dev/null || fail "$1 에 없다: $2"; } # 자바스크립트를 켜지 않은 HTML
has /works/1 '촬영지 | Re:There</title>'
has /works/1 '<a href="/places/'
has /sitemap.xml "<loc>$HTTP/works/1</loc>"
has /robots.txt "Sitemap: $HTTP/sitemap.xml"
ok "검색엔진이 읽을 이름과 목록"
expect "없는 작품" 404 "$HTTP/works/999999999"
expect "없는 장소" 404 "$HTTP/places/999999999"
expect "없는 주소" 404 "$HTTP/none"
get -D - -o /dev/null "$HTTP/shared/none" | grep -qi '^x-robots-tag: noindex' || fail "보기 링크가 검색엔진에 나올 수 있다"
ok "보기 링크는 검색엔진에 나오지 않는다"
expect "없는 화면 파일" 404 "$HTTP/assets/none.js"
get "$HTTP/actuator/health" | grep -q '"status":"UP"' || fail "서버가 UP이 아니다"
ok "서버 UP"
expect "다른 관리용 주소는 닫혀 있다" 404 "$HTTP/actuator/env"

for path in /api /api/me; do
  expect "로그인하지 않은 $path" 401 "$HTTP$path"
  if get "$HTTP$path" | grep -q 'id="root"'; then fail "$path 의 오류가 화면으로 바뀌었다"; fi
done
expect "CSRF 토큰 없는 요청" 403 -X POST "$HTTP/api/logout"

# 두 쿠키 모두 서버가 본 요청이 https일 때만 Secure가 붙는다. 로그인 쿠키는 로그인해야 생겨서 CSRF 쿠키로 본다
cookie() { get -D - -o /dev/null "$1/api/me" | grep -i '^set-cookie: XSRF-TOKEN=' || fail "$1 에 CSRF 쿠키가 없다"; }
plain=$(cookie "$HTTP")
secure=$(cookie "$HTTPS")
if echo "$plain" | grep -qi '; *secure'; then fail "http 쿠키에 Secure가 있다"; fi
echo "$secure" | grep -qi '; *secure' || fail "https 쿠키에 Secure가 없다"
ok "Secure 쿠키는 https에서만"

# 카카오로 보낼 때 돌아올 주소가 사용자가 연 주소와 같아야 한다. 카카오에는 접속하지 않는다
comes_back() { # 사용자가 연 주소, curl에 넘길 값
  local want="redirect_uri=$1/api/login/callback/kakao" got
  shift
  got=$(get -o /dev/null -w '%{redirect_url}' "$@" | grep -o 'redirect_uri=[^&]*' | sed 's/%3A/:/g; s/%2F/\//g') || true
  [ "$got" = "$want" ] || fail "로그인하고 돌아올 주소: $want 이어야 하는데 $got"
}
comes_back "$HTTP" "$HTTP/api/login/kakao"
comes_back "$HTTPS" "$HTTPS/api/login/kakao"
comes_back https://localhost -H 'Host: localhost' "$HTTPS/api/login/kakao" # 서버처럼 443으로 열었을 때
ok "로그인하고 돌아올 주소"

published=$(docker ps --filter label=com.docker.compose.project=rethere-smoke --format '{{.Label "com.docker.compose.service"}} {{.Ports}}' | grep -e '->' | cut -d' ' -f1)
[ "$published" = web ] || fail "web이 아닌 것도 포트를 열었다: $published"
ok "포트는 web만 연다"
if dc logs 2>&1 | grep -qF "$POSTGRES_PASSWORD"; then fail "로그에 비밀번호가 있다"; fi
ok "로그에 비밀번호가 없다"

# 로그 한 줄이 JSON 하나이고, 답에 적힌 요청 번호로 찾을 수 있고, 주소의 열쇠는 없다 (docs/22)
key="smoke-key-$(openssl rand -hex 8)"
id=$(get -D - -o /dev/null "$HTTP/api/shared/$key" | tr -d '\r' | grep -i '^x-request-id: ' | cut -d' ' -f2) || true
[ -n "$id" ] || fail "답에 요청 번호가 없다"
sleep 1 # 답을 보낸 뒤에 적는다
logs=$(dc logs --no-log-prefix --no-color backend 2>/dev/null | tr -d '\r')
if echo "$logs" | grep -v '^{.*}$' >/dev/null; then fail "백엔드 로그에 JSON이 아닌 줄이 있다"; fi
echo "$logs" | grep -F "\"requestId\":\"$id\"" | grep -F '"route":"/api/shared/{key}"' >/dev/null || fail "요청 번호로 로그를 찾을 수 없다"
if echo "$logs" | grep -F "$key" >/dev/null; then fail "백엔드 로그에 주소의 열쇠가 있다"; fi
ok "백엔드 로그는 JSON이고 요청 번호가 있고 열쇠가 없다"

# 사진 볼륨. 올리는 API(#36)가 없어 백엔드를 켠 사용자로 파일을 직접 넣어 본다
in_backend() { dc exec -T backend sh -c "$1"; }
in_backend '[ "$(id -u)" != 0 ]' || fail "백엔드가 root로 켜져 있다"
in_backend 'echo smoke > "$PHOTO_DIR/smoke"' || fail "백엔드가 사진 폴더에 쓸 수 없다"
dc exec -T web sh -c '[ ! -e /photos ]' || fail "web에서 사진 폴더가 보인다"
dc down >/dev/null 2>&1
dc up -d --wait --wait-timeout 180 >/dev/null 2>&1 || fail "껐다가 다시 켜지지 않는다"
[ "$(in_backend 'cat "$PHOTO_DIR/smoke"' | tr -d '\r')" = smoke ] || fail "껐다 켜니 사진이 사라졌다"
in_backend 'rm "$PHOTO_DIR/smoke" && [ ! -e "$PHOTO_DIR/smoke" ]' || fail "백엔드가 사진을 지울 수 없다"
ok "사진은 백엔드만 쓰고, 껐다 켜도 남는다"
echo "모두 통과"
