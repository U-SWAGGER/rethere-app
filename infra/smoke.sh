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
export VITE_SITE_URL=$HTTP
# web 컨테이너 안에서 보낸 요청만 CloudFront가 보낸 것으로 본다. 밖에서 보낸 것은 믿지 않는 요청이다
export TRUSTED_PROXIES=127.0.0.1/32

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
image="$HTTP/assets/share.png"
for path in / /works/1 /shared/none /logs/none; do has "$path" "<meta property=\"og:image\" content=\"$image\""; done
for path in / /shared/none /logs/none; do has "$path" '<meta property="og:title" content="Re:There 다시 그곳에"'; done
has /works/1 '촬영지 | Re:There" />'
[ "$(get -o /dev/null -w '%{http_code} %{content_type}' "$image")" = "200 image/png" ] || fail "공유 이미지가 열리지 않는다"
ok "주소를 보냈을 때 나올 제목과 이미지"
expect "없는 작품" 404 "$HTTP/works/999999999"
expect "없는 장소" 404 "$HTTP/places/999999999"
expect "없는 주소" 404 "$HTTP/none"
get -D - -o /dev/null "$HTTP/shared/none" | grep -qi '^x-robots-tag: noindex' || fail "보기 링크가 검색엔진에 나올 수 있다"
ok "보기 링크는 검색엔진에 나오지 않는다"
expect "없는 화면 파일" 404 "$HTTP/assets/none.js"
guarded() { # 언제, 주소들. 백엔드도 붙이는 머리말이라 두 번 붙지 않았는지도 본다
  local when=$1 path got
  shift
  for path in "$@"; do
    got=$(get -D - -o /dev/null "$HTTP$path" | tr -d '\r' | grep -iE '^(x-frame-options|x-content-type-options):' | tr 'A-Z' 'a-z' | sort | tr '\n' ' ') || true
    [ "$got" = "x-content-type-options: nosniff x-frame-options: deny " ] || fail "$when: $path 의 보안 머리말이 다르다: $got"
  done
  ok "$when: 화면과 API에 보안 머리말이 한 번씩 있다"
}
guarded "백엔드가 켜졌을 때" / /map /works /works/1 /places/999999999 /none /assets/share.png /assets/none.js /robots.txt /sitemap.xml /api/works /api/me /actuator/health
get "$HTTP/actuator/health" | grep -q '"status":"UP"' || fail "서버가 UP이 아니다"
ok "서버 UP"
expect "다른 관리용 주소는 닫혀 있다" 404 "$HTTP/actuator/env"
expect "백엔드의 안쪽 상태 주소는 밖에서 열리지 않는다" 404 "$HTTP/healthz"
expect "메트릭은 밖에서 열리지 않는다" 404 "$HTTP/actuator/prometheus"
dc exec -T web wget -qO- http://backend:8082/actuator/prometheus | grep '^rethere_login_failures_total{company="kakao"} 0' >/dev/null || fail "관리 포트에 메트릭이 없다"
ok "메트릭은 컨테이너끼리만 본다"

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

# CloudFront는 https로 받아 http로 넘긴다. 그래도 사용자가 https로 연 것으로 알아야 한다 (#72)
viewer=203.0.113.7 # 지어낸 사용자의 IP. 그 앞의 것은 사용자가 지어낸 값이다
from_cloudfront() { # 주소, 사용자가 연 방식
  dc exec -T web sh -c "{ printf 'GET $1 HTTP/1.1\r\nHost: localhost\r\nCloudFront-Forwarded-Proto: $2\r\nX-Forwarded-For: 198.51.100.1,$viewer\r\nX-Forwarded-Host: evil.example\r\nX-Forwarded-Proto: ftp\r\nX-Forwarded-Port: 9999\r\nConnection: close\r\n\r\n'; sleep 1; } | nc -w 10 127.0.0.1 80" | tr -d '\r'
}
callback() { grep -i '^location: ' | grep -o 'redirect_uri=[^&]*' | sed 's/%3A/:/g; s/%2F/\//g'; }
for path in /api/me /works/1; do # 백엔드로 넘기는 곳이 Caddyfile에 두 군데다
  from_cloudfront $path https | grep -i '^set-cookie: XSRF-TOKEN=.*; *secure' >/dev/null || fail "CloudFront를 거친 $path 의 쿠키에 Secure가 없다"
done
if from_cloudfront /api/me http | grep -qi '^set-cookie: .*; *secure'; then fail "CloudFront에 http로 연 쿠키에 Secure가 있다"; fi
got=$(from_cloudfront /api/login/kakao https | callback) || true
[ "$got" = "redirect_uri=https://localhost/api/login/callback/kakao" ] || fail "CloudFront를 거쳐 로그인하고 돌아올 주소가 틀렸다: $got"
from_cloudfront /sitemap.xml https | grep -F '<loc>https://localhost/works/1</loc>' >/dev/null || fail "CloudFront를 거친 sitemap.xml의 주소가 틀렸다"
from_cloudfront /robots.txt https | grep -F 'Sitemap: https://localhost/sitemap.xml' >/dev/null || fail "CloudFront를 거친 robots.txt의 주소가 틀렸다"
ok "CloudFront를 거쳐도 돌아올 주소와 Secure 쿠키가 맞고, 사용자가 지어낸 주소를 쓰지 않는다"
fake=(-H 'CloudFront-Forwarded-Proto: https' -H 'X-Forwarded-Proto: https' -H 'X-Forwarded-Host: evil.example' -H "X-Forwarded-For: 198.51.100.2")
if get "${fake[@]}" -D - -o /dev/null "$HTTP/api/me" | grep -qi '^set-cookie: .*; *secure'; then fail "CloudFront가 아닌 곳에서 https라고 한 것을 믿었다"; fi
comes_back "$HTTP" "${fake[@]}" "$HTTP/api/login/kakao"
ok "CloudFront가 아닌 곳에서 보낸 같은 머리말은 믿지 않는다"

published=$(docker ps --filter label=com.docker.compose.project=rethere-smoke --format '{{.Label "com.docker.compose.service"}} {{.Ports}}' | grep -e '->' | cut -d' ' -f1)
[ "$published" = web ] || fail "web이 아닌 것도 포트를 열었다: $published"
ok "포트는 web만 연다"
if dc logs 2>&1 | grep -qF "$POSTGRES_PASSWORD"; then fail "로그에 비밀번호가 있다"; fi
ok "로그에 비밀번호가 없다"

# 로그 한 줄이 JSON 하나이고, 답에 적힌 요청 번호로 찾을 수 있고, 주소의 열쇠는 없다 (docs/22)
key="smoke-key-$(openssl rand -hex 8)"
theirs=123e4567-e89b-42d3-a456-426614174000 # 밖에서 보낸 번호는 쓰지 않는다
id=$(get -D - -o /dev/null -H "X-Request-Id: $theirs" -H "x-request-id: $key" "$HTTP/api/shared/$key" | tr -d '\r' | grep -i '^x-request-id: ' | cut -d' ' -f2) || true
[[ $id =~ ^[0-9a-f-]{36}$ ]] && [ "$id" != "$theirs" ] || fail "답의 요청 번호가 하나가 아니거나 밖에서 보낸 것이다: $id"
sleep 1 # 답을 보낸 뒤에 적는다
logs=$(dc logs --no-log-prefix --no-color backend 2>/dev/null | tr -d '\r')
if echo "$logs" | grep -v '^{.*}$' >/dev/null; then fail "백엔드 로그에 JSON이 아닌 줄이 있다"; fi
echo "$logs" | grep -F "\"requestId\":\"$id\"" | grep -F '"route":"/api/shared/{key}"' >/dev/null || fail "요청 번호로 로그를 찾을 수 없다"
if echo "$logs" | grep -F "$key" >/dev/null; then fail "백엔드 로그에 주소의 열쇠가 있다"; fi
# 모니터링이 읽는 파일도 같은 모양이어야 한다 (#239)
file=$(dc exec -T backend sh -c 'cat /logs/backend.json' | tr -d '\r')
if echo "$file" | grep -v '^{.*}$' >/dev/null; then fail "로그 파일에 JSON이 아닌 줄이 있다"; fi
echo "$file" | grep -F "\"requestId\":\"$id\"" >/dev/null || fail "로그 파일에 같은 요청이 없다"
if echo "$file" | grep -F "$key" >/dev/null; then fail "로그 파일에 주소의 열쇠가 있다"; fi
ok "백엔드 로그는 JSON이고 요청 번호가 있고 열쇠가 없다"

# 접속 기록에는 정한 칸만 있고, 비밀값은 어디에도 없고, IP는 접속 기록에만 있다. 자세한 경우는 access-log-test.sh가 본다
in_web() { dc exec -T web sh -c "$1" | tr -d '\r'; }
visit() { # 비밀값이 들어가는 자리마다 넣어 본다
  local path
  for path in "/shared/$key" "/Shared/$key" "/%73hared/$key" "/invites/$key" "/logs/$key" "/$key" "/search?q=$key" "/works/$key" \
    "/api/shared/$key" "/api/invites/$key" "/api/logs/$key" "/api/search?q=$key" "/api/login/callback/kakao?code=$key&state=$key" "/api/kakao/unlinked?user_id=$key"; do
    status "$HTTP$path" >/dev/null || true
  done
  status -H "Referer: $HTTP/shared/$key" -H "Cookie: SESSION=$key" -A "$key" "$HTTPS/api/me" >/dev/null || true
  status -X "$key" "$HTTP/" >/dev/null || true
  status -H "Host: $key.example" "$HTTP/shared/$key" >/dev/null || true
}
uuid='[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}'
shape='^\{"time":"[0-9T:.-]+Z","request":\{"client_ip":"[0-9a-f.:]+"\},"duration":[0-9.e+-]+,"size":[0-9]+,"status":[0-9]+(,"method":"[A-Z]+","route":"[a-z./-]+","requestId":"'$uuid'")?\}$'
no_leak() { # 언제
  sleep 1
  local access all ip
  access=$(in_web 'cat /var/log/caddy/access.log')
  all=$(dc logs --no-log-prefix --no-color 2>&1 | tr -d '\r')
  if echo "$access" | grep -vE "$shape" >&2; then fail "$1: 접속 기록에 정하지 않은 칸이 있다"; fi
  if printf '%s\n' "$access" "$all" | grep -iF "$key" >&2; then fail "$1: 로그에 비밀값이 있다"; fi
  for ip in $(echo "$access" | grep -oE '"client_ip":"[^"]+' | cut -d'"' -f4 | sort -u); do
    [ "$ip" = 127.0.0.1 ] || ! echo "$all" | grep -wF "$ip" >&2 || fail "$1: 접속 기록이 아닌 로그에 IP가 있다"
  done
  ok "$1: 접속 기록은 정한 칸만 있고, 로그에 비밀값과 IP가 없다"
}
visit
no_leak "백엔드가 켜졌을 때"
[ "$(in_web "grep -c '\"status\":404,\"method\":\"GET\",\"route\":\"/api/shared\",\"requestId\":\"$id\"' /var/log/caddy/access.log")" = 1 ] || fail "접속 기록에 같은 요청 번호가 없다"
ok "답, 백엔드 로그, 접속 기록의 요청 번호가 같고 밖에서 보낸 것이 아니다"
if in_web 'cat /var/log/caddy/access.log' | grep -E '"route":"(/assets|/actuator)' >/dev/null; then fail "빼기로 한 주소가 접속 기록에 있다"; fi
in_web 'cat /var/log/caddy/access.log' | grep -F "\"client_ip\":\"$viewer\"" >/dev/null || fail "CloudFront를 거친 사용자의 IP가 접속 기록에 없다"
if in_web 'cat /var/log/caddy/access.log' | grep -F 198.51.100. >/dev/null; then fail "사용자가 지어낸 IP가 접속 기록에 있다"; fi
ok "접속 기록에 CloudFront를 거친 사용자의 IP가 남고, 지어낸 IP는 남지 않는다"
[ "$(in_web 'stat -c %a:%u /var/log/caddy /var/log/caddy/access.log | tr "\n" " "')" = "700:0 600:0 " ] || fail "root가 아닌 사용자도 접속 기록을 읽을 수 있다"
dc exec -T backend sh -c '[ ! -e /var/log/caddy ]' || fail "백엔드에서 접속 기록이 보인다"
ok "접속 기록은 web의 root만 읽는다"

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

[ "$(in_web "cat /var/log/caddy/access-*-start.log* | (zcat -f 2>/dev/null || cat) | grep -c $id")" = 1 ] || fail "껐다 켜니 접속 기록이 사라졌다"
ok "접속 기록은 껐다 켜도 남고, 새 파일과 나뉜다"
dc stop backend >/dev/null 2>&1
expect "백엔드가 꺼졌을 때의 API" 502 "$HTTP/api/shared/$key"
guarded "백엔드가 꺼졌을 때" / /works/1 /api/works
for path in /works/1 /api/works; do # 오류를 본 사람이 알려 준 번호로 접속 기록을 찾을 수 있어야 한다
  id=$(get -D - -o /dev/null -H "X-Request-Id: $theirs" "$HTTP$path" | tr -d '\r' | grep -i '^x-request-id: ' | cut -d' ' -f2) || true
  [[ $id =~ ^[0-9a-f-]{36}$ ]] && [ "$id" != "$theirs" ] || fail "백엔드가 꺼졌을 때 $path 의 요청 번호가 하나가 아니거나 밖에서 보낸 것이다: $id"
  sleep 1
  [ "$(in_web "grep -c '\"status\":502,.*\"requestId\":\"$id\"' /var/log/caddy/access.log")" = 1 ] || fail "백엔드가 꺼졌을 때 $path 의 요청 번호가 접속 기록에 없다"
done
ok "백엔드가 꺼졌을 때도 답과 접속 기록의 요청 번호가 같다"
visit
no_leak "백엔드가 꺼졌을 때"
echo "모두 통과"
