#!/usr/bin/env bash
# 접속 기록이 석 달을 채운 뒤에 지워지는지, Caddy의 로그에 비밀값이 없는지 본다 (docs/22의 5장). 1분 남짓 걸린다: bash infra/access-log-test.sh
# 화면과 백엔드를 만들지 않고 web 이미지의 Caddy, Caddyfile, web-start.sh만 쓴다. Caddy의 버전이나 이 세 파일을 고치면 다시 돌린다.
# 볼륨, 컨테이너, 네트워크는 모두 이름이 rethere-log-test로 시작하고 끝나면 지운다. 값은 모두 지어낸 것이다
set -euo pipefail
export MSYS_NO_PATHCONV=1 # Git Bash가 컨테이너 안의 경로를 바꾸지 않게 한다
cd "$(dirname "$0")"

P=rethere-log-test
BAD=JIEONAEN # 로그에 나오면 안 되는 값에 모두 들어 있다
tmp=$(mktemp -d)
cleanup() {
  code=$?
  trap - EXIT
  docker ps -aq --filter "label=$P" | xargs -r docker rm -f >/dev/null 2>&1 || true
  docker volume ls -q --filter "label=$P" | xargs -r docker volume rm >/dev/null 2>&1 || true
  docker network ls -q --filter "label=$P" | xargs -r docker network rm >/dev/null 2>&1 || true
  docker image rm "$P" >/dev/null 2>&1 || true
  echo "자세한 기록: $tmp"
  exit "$code"
}
trap cleanup EXIT

fail() { echo "실패: $1" >&2; exit 1; }
ok() { echo "통과: $1"; }
run() { docker run --label "$P" "$@"; }
until_ok() { # 몇 초까지, 명령
  local end=$((SECONDS + $1))
  shift
  until "$@" >/dev/null 2>&1; do [ $SECONDS -lt $end ] || return 1; sleep 0.5; done
}

docker build -q --target server -t "$P" ../frontend >/dev/null

# ---------------------------------------------------------------- 보관 기간
# 컨테이너 안에서 쓰는 함수. file <이름의 때> <첫 줄의 때> <까닭> [끝] : 며칠 전인지로 적는다
PLANT='
L=/var/log/caddy; now=$(date +%s)
at() { date -u -d "@$((now - $1 * 86400 / 100))" "+$2"; } # 하루의 100분의 1
line() { echo "{\"time\":\"$(at $1 %Y-%m-%dT%H:%M:%S).123456789Z\",\"request\":{\"client_ip\":\"192.0.2.1\"},\"mark\":\"$1\"}"; }
file() { f=$L/access-$(at $1 %Y-%m-%dT%H-%M-%S).${4:-000}-$3.log; { line $2; line $1; } >$f; echo $f; }
'
volume() { docker volume create --label "$P" "$P-$1" >/dev/null; }
plant() { run --rm -v "$P-$1:/var/log/caddy" "$P" sh -euc "$PLANT$2"; }
listing() { run --rm -v "$P-$1:/var/log/caddy:ro" "$P" sh -c 'cd /var/log/caddy && for f in *; do echo "$f"; done'; }

retention() { # 전에 쓰던 볼륨을 오래 껐다 켜고, 요청은 보내지 않는다
  volume old
  plant old '
    chmod 755 $L
    gzip $(file 10000 10010 time)                  # 100일
    file 9201 9300 time                            # 마지막 줄까지 92일을 막 넘었다
    file 9300 9310 size 001; file 9300 9305 size 002; file 9300 9302 size 003 # 하루에 여러 번 나눴다
    f=$(file 9700 9710 time); mv $f $L/access-$(at -30000 %Y-%m-%dT%H-%M-%S).000-time.log # 시계가 틀려 이름이 앞날이다
    f=$(file 9900 9910 time); touch $f             # 복사해서 고친 시각이 지금이다
    f=$(file 9800 9810 time); gzip $f; mv $f.gz $f.gz.tmp # 압축하다 꺼졌다
    { line 10000; line 9900; } >$L/access.log      # 꺼지기 전에 쓰던 파일. 고친 시각은 지금이다
    mkdir -p /tmp/keep; cd $L
    file 9150 9250 time                            # 첫 줄은 92일을 넘었지만 마지막 줄은 아니다
    file 1000 9600 time                            # 석 달이 지난 줄과 새 줄이 섞였다
    file 500 510 size 001; file 500 505 size 002; file 500 502 size 003
    f=$(file 400 410 time); touch -d "@$((now - 200 * 86400))" $f # 고친 시각만 오래됐다
    echo 1 >notes.txt; echo 1 >access-old.log
    ln -s /etc/caddy/Caddyfile access-2020-01-01T00-00-00.000-time.log
    chmod 644 $L/*.log
  ' >/dev/null
  run -d --name "$P-old" -v "$P-old:/var/log/caddy" -e SITE_ADDRESS=http://localhost -e ACCESS_LOG_EVERY=2 "$P" >/dev/null
  until_ok 15 docker exec "$P-old" web-start check || fail "켜지지 않았다"
  listing old >"$tmp/old.txt"
  [ "$(grep -c '^access-2' "$tmp/old.txt")" = 7 ] && [ "$(grep -c -- '-size.log$' "$tmp/old.txt")" = 3 ] ||
    fail "남아야 할 것만 남지 않았다: $(tr '\n' ' ' <"$tmp/old.txt")"
  [ "$(docker exec "$P-old" sh -c 'cat /var/log/caddy/access-*-*.log 2>/dev/null | grep -cE "\"mark\":\"(9201|93[0-9]{2}|97[0-9]{2}|9[89][0-9]{2}|10[0-9]{3})\""' || true)" = 0 ] ||
    fail "석 달이 지난 파일이 남았다"
  ok "오래 껐다 켜면 요청이 없어도 석 달이 지난 파일이 없다. 압축한 것, 하루에 여러 번 나눈 것, 쓰던 파일도 같다"
  docker exec "$P-old" sh -c 'cat /var/log/caddy/access-*-time.log | grep -c -e "\"mark\":\"9150\"" -e "\"mark\":\"1000\""' | grep -qx 2 || fail "석 달을 채우지 못한 줄을 지웠다"
  docker logs "$P-old" 2>&1 | grep '섞여 있어' >/dev/null || fail "날짜가 섞인 파일을 알리지 않는다"
  ok "마지막 줄이 92일을 채우지 못했으면 지우지 않는다"
  grep -qx notes.txt "$tmp/old.txt" && grep -qx access-old.log "$tmp/old.txt" && grep -q '^access-2020' "$tmp/old.txt" &&
    docker exec "$P-old" test -s /etc/caddy/Caddyfile || fail "다른 파일이나 링크를 건드렸다"
  ok "다른 파일과 링크, 링크가 가리키는 파일은 지우지 않는다"

  # 켜져 있는 동안. 여기서도 요청은 보내지 않는다
  plant old 'file 9500 9510 time' >/dev/null
  gone() { ! listing old | grep "$(run --rm "$P" sh -c 'date -u -d "@$(($(date +%s) - 95 * 86400))" +%Y-%m-%d')" >/dev/null; }
  until_ok 12 gone || fail "켜져 있는 동안 지우지 않는다"
  ok "켜져 있는 동안에도 요청 없이 지운다"
  docker exec "$P-old" wget -qO /dev/null --header 'Host: localhost' http://127.0.0.1/robots.txt
  sleep 5
  [ "$(docker exec "$P-old" grep -c '"route":"/robots.txt"' /var/log/caddy/access.log)" = 1 ] || fail "지금 쓰는 기록이 사라졌다"
  [ "$(docker exec "$P-old" stat -c %a:%u /var/log/caddy /var/log/caddy/access.log | tr '\n' ' ')" = "700:0 600:0 " ] || fail "root가 아닌 사용자도 접속 기록을 읽을 수 있다"
  ok "지금 쓰는 파일은 지우지 않고, 폴더와 파일은 root만 읽는다"
  local began=$SECONDS
  docker stop -t 10 "$P-old" >/dev/null
  [ "$(docker inspect -f '{{.State.ExitCode}}' "$P-old")" = 0 ] && [ $((SECONDS - began)) -lt 8 ] || fail "스스로 꺼지지 않았다"
  ok "끄면 Caddy와 지우는 일이 함께 끝난다"
}

restart() { # 50일 동안 꺼 뒀다. 옛 줄이 오늘의 파일로 넘어가면 석 달을 더 산다
  volume off
  plant off '{ line 5010; line 5000; } >$L/access.log' >/dev/null
  run -d --name "$P-off" -v "$P-off:/var/log/caddy" -e SITE_ADDRESS=http://localhost "$P" >/dev/null
  until_ok 15 docker exec "$P-off" web-start check || fail "켜지지 않았다"
  docker exec "$P-off" wget -qO /dev/null --header 'Host: localhost' http://127.0.0.1/robots.txt
  sleep 1
  docker exec "$P-off" sh -c 'cd /var/log/caddy && [ "$(grep -c mark access.log)" = 0 ] && [ -s access.log ] &&
    [ "$(ls | grep -c "$(date -u -d "@$(($(date +%s) - 50 * 86400))" +%Y-%m-%d).*start.log")" = 1 ]' || fail "꺼지기 전의 줄이 오늘의 파일에 섞였다"
  ok "오래 껐다 켜도 옛 줄은 옛 날짜의 파일에 남는다"
}

broken() { # 지우지 못하는 볼륨
  volume broken
  plant broken 'file 9500 9510 time' >/dev/null
  local out
  out=$(run --rm -v "$P-broken:/var/log/caddy:ro" "$P" sh -c 'web-start clean; echo "clean=$?"; web-start check; echo "check=$?"' 2>&1)
  echo "$out" >"$tmp/broken.txt"
  grep -q '"level":"error".*지우지 못했다' "$tmp/broken.txt" && grep -qx clean=1 "$tmp/broken.txt" && grep -qx check=1 "$tmp/broken.txt" || fail "지우지 못한 것을 모른다"
  run --rm "$P" sh -c 'web-start clean && web-start check && touch -d "@$(($(date +%s) - 7200))" /run/access-log && ! web-start check' >/dev/null || fail "지우는 일이 멈춘 것을 모른다"
  ok "지우지 못하거나 지우는 일이 멈추면 ERROR를 남기고 상태가 나빠진다"
}

rolls() { # roll_at만 다음 1분으로 바꿔 자정을 흉내 낸다. 그 뒤로 요청은 없다
  run -d --name "$P-rolls" -e SITE_ADDRESS=http://localhost "$P" sh -c '
    now=$(date +%s); next=$((now + 60)); [ $((now % 60)) -lt 50 ] || next=$((next + 60))
    sed -i "s/roll_at 00:00/roll_at $(date -u -d "@$next" +%H:%M)/" /etc/caddy/Caddyfile
    exec web-start' >/dev/null
  until_ok 15 docker exec "$P-rolls" web-start check || fail "켜지지 않았다"
  docker exec "$P-rolls" wget -qO /dev/null --header 'Host: localhost' http://127.0.0.1/robots.txt
  until_ok 75 docker exec "$P-rolls" sh -c 'ls /var/log/caddy | grep "time.log.gz$"' || fail "정한 때에 파일을 나누지 않는다"
  docker exec "$P-rolls" sh -c 'cd /var/log/caddy && [ "$(stat -c %a access-*.gz)" = 600 ] && zcat access-*.gz | grep -q robots.txt &&
    [ ! -s access.log ] && ! web-start clean 2>&1 | grep .' || fail "Caddy가 나눈 파일을 지우는 일이 알아보지 못한다"
  ok "Caddy는 정한 때에 요청이 없어도 나누고, 나눈 파일은 지우는 일이 알아본다"
}

# ---------------------------------------------------------------- 비밀값
# 백엔드인 척한다. 받은 요청 번호를 적어 둔다
STUB='
IFS=" " read -r method path rest
while IFS= read -r h; do h=${h%"$(printf "\r")"}; [ -n "$h" ] || break; case $h in [Xx]-[Rr]equest-[Ii]d:*) echo "${h#*: }" >>/tmp/ids;; [Xx]-[Ff]orwarded-[Ff]or:*) echo "${h#*: }" >>/tmp/for;; esac; done
case $path in
  /api/trips/1/*) printf "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\n\r\ndata: 1\n\n"; sleep 20;;
  /api/trips/2/*) printf "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\n\r\n9\r\ndata: 1\n\n\r\n";; # 끝을 알리지 않고 끊는다
  */photos/*) printf "HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\nhalf";;
  /api/shared/*) printf "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok";;
  *) printf "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";;
esac'
# 이용자인 척한다. 지어낸 값을 여러 자리에 넣는다
VISIT='
hostname -i >/tmp/ip
get() { wget -q -T 2 -O /dev/null "$@" 2>/dev/null || true; }
raw() { { printf "$1\r\nConnection: close\r\n\r\n"; sleep 1; } | nc -w 2 web 80 >/dev/null 2>&1 & } # 입력을 바로 닫으면 화면을 닫은 것이 된다
for p in /shared/B /Shared/B /%73hared/B /shared%2FB /invites/B /logs/B /works/B /places/B /B "/search?q=B" /assets/B.js /api/shared/B /API/shared/B /api/invites/B \
  /api/logs/B "/api/search?q=B" "/api/login/callback/kakao?code=B&state=B" "/api/kakao/unlinked?user_id=B" /api/B "/api/trips/2/events?k=B" "/api/photos/1?k=B" \
  /.well-known/acme-challenge/B "/actuator/env?B"; do get "http://web$(echo "$p" | sed "s/B/$BAD/g")"; done
get --header "Referer: http://web/shared/$BAD" --header "Cookie: SESSION=$BAD" --header "User-Agent: $BAD" --header "Authorization: Bearer $BAD" \
  --header "X-Forwarded-For: $BAD" --header "X-Request-Id: $BAD" "http://web/api/shared/$BAD"
get -T 1 "http://web/api/trips/1/events?k=$BAD" # 보다가 화면을 닫는다
raw "$BAD /shared/$BAD HTTP/1.1\r\nHost: web"
raw "${BAD}LONGLONGLONGLONGLONGLONGLONGLONGLONG / HTTP/1.1\r\nHost: web"
raw "GET /shared/$BAD%%zz HTTP/1.1\r\nHost: web"
raw "GET /api/shared/$BAD%%0a%%00 HTTP/1.1\r\nHost: web"
raw "GET /../shared/$BAD HTTP/1.1\r\nHost: web"
raw "GET /shared/$BAD HTTP/1.1\r\nHost: $BAD.example"
raw "GET http://$BAD.example/shared/$BAD HTTP/1.1\r\nHost: $BAD.example"
raw "GET /api/shared/$BAD HTTP/1.1\r\nHost: web\r\nBad Header $BAD: 1"
raw "$BAD"
wait'

leaks() { # 이름, 백엔드(on|off), 주소, Caddyfile을 바꾸는 sed
  local n=$P-$1
  docker network create --internal --label "$P" "$n" >/dev/null
  if [ "$2" = on ]; then
    run -d --name "$n-b" --network "$n" --network-alias backend -e STUB="$STUB" "$P" sh -c 'echo "$STUB" >/stub.sh; exec nc -lk -p 8080 -e sh /stub.sh' >/dev/null
  else
    run -d --name "$n-b" --network "$n" --network-alias backend "$P" sleep 300 >/dev/null
  fi
  run -d --name "$n-w" --network "$n" --network-alias web -e SITE_ADDRESS="$3" -e EDIT="$4" "$P" sh -c 'sed -i "$EDIT" /etc/caddy/Caddyfile; echo 화면 >/srv/index.html; exec web-start' >/dev/null
  until_ok 15 docker exec "$n-w" sh -c 'wget -qO /dev/null http://127.0.0.1:2019/config/ && web-start check' || fail "$1: 켜지지 않았다"
  run --name "$n-v" --network "$n" -e BAD="$BAD" "$P" sh -c "$VISIT"$'\ncat /tmp/ip' | tr -d '\r' >"$tmp/$1.ip"
  sleep 1
  docker logs "$n-w" >"$tmp/$1.log" 2>&1
  docker exec "$n-w" sh -c 'cat /var/log/caddy/access.log 2>/dev/null || true' >"$tmp/$1.access"
  [ "$(cat "$tmp/$1.access" "$tmp/$1.log" | wc -l)" -ge 25 ] || fail "$1: 접속 기록이 모자란다"
}
UUID='[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}'
NUMBER='[0-9.e+-]+'
# 접속 기록에 있어도 되는 칸을 모두 적은 것이다. 새 칸이 하나라도 생기면 걸린다
SHAPE='^\{"time":"[0-9T:.-]+Z","request":\{"client_ip":"[0-9a-f.:]+"\},"duration":'$NUMBER',"size":[0-9]+,"status":[0-9]+(,"method":"[A-Z]+","route":"[a-z./-]+","requestId":"'$UUID'")?\}$'
ERRORS='^\{"level":"(warn|error)","ts":'$NUMBER',"logger":"http[a-z._]*"(,"(upstream|err_id|err_trace)":"[a-zA-Z0-9:. ()_]*"|,"(duration|status|read)":'$NUMBER')*\}$'
is_clean() { # 이름
  ! grep -i "$BAD" "$tmp/$1.log" "$tmp/$1.access" >/dev/null &&
    ! grep -F "$(cat "$tmp/$1.ip")" "$tmp/$1.log" >/dev/null &&
    ! grep -vE "$SHAPE" "$tmp/$1.access" >/dev/null &&
    ! sed '1,/"msg":"serving initial configuration"/d' "$tmp/$1.log" | grep '"logger":"http' | grep -vE "$ERRORS" >/dev/null
}
clean_case() { # 이름, 뜻, 백엔드, 주소, 바꿀 것
  leaks "$1" "$3" "$4" "${5:-}"
  is_clean "$1" || fail "$2: 있으면 안 되는 값이나 칸이 있다. $tmp/$1.*"
  ok "비밀값, IP, 모르는 칸이 없다: $2"
}
caught_case() { # 막는 장치를 풀면 이 시험이 잡는지
  leaks "$1" "$3" http://web "$4"
  if is_clean "$1"; then fail "$2: 막는 장치를 풀었는데 시험이 통과한다"; fi
  ok "막는 장치를 풀면 걸린다: $2"
}
request_ids() {
  local n=$P-on
  # 접속 기록, 백엔드가 받은 것이 같고 하나뿐이다
  docker exec "$n-b" sh -c ': >/tmp/ids'
  docker exec "$n-w" sh -c '{ printf "GET /api/shared/id HTTP/1.1\r\nHost: web\r\nX-Request-Id: 123e4567-e89b-42d3-a456-426614174000\r\nx-request-id: 123e4567-e89b-42d3-a456-426614174001\r\nConnection: close\r\n\r\n"; sleep 1; } | nc -w 2 127.0.0.1 80' |
    tr -d '\r' >"$tmp/id.answer"
  sleep 1
  local id
  id=$(grep -i '^x-request-id: ' "$tmp/id.answer" | cut -d' ' -f2)
  [[ $id =~ ^$UUID$ ]] && [[ $id != 123e4567* ]] || fail "밖에서 보낸 요청 번호를 썼다: $id"
  [ "$(docker exec "$n-b" cat /tmp/ids | tr -d '\r')" = "$id" ] || fail "백엔드가 받은 요청 번호가 다르다"
  [ "$(docker exec "$n-w" grep -c "$id" /var/log/caddy/access.log)" = 1 ] || fail "접속 기록의 요청 번호가 다르다"
  ok "밖에서 두 개를 보내도 Caddy가 만든 요청 번호 하나만 백엔드, 답, 접속 기록에 있다"
}
cloudfront() { # 앞에 CloudFront가 있을 때 누구의 IP가 남는지. 믿는 범위를 적은 것과 비운 것을 견준다 (#72)
  local n=$P-cf w ip
  docker network create --internal --label "$P" "$n" >/dev/null
  run -d --name "$n-yes" --network "$n" -e SITE_ADDRESS=http://web -e TRUSTED_PROXIES="192.0.2.0/24 private_ranges" "$P" >/dev/null
  run -d --name "$n-no" --network "$n" -e SITE_ADDRESS=http://web "$P" >/dev/null
  run -d --name "$n-b" --network "$n" --network-alias backend -e STUB="$STUB" "$P" sh -c 'echo "$STUB" >/stub.sh; exec nc -lk -p 8080 -e sh /stub.sh' >/dev/null
  for w in yes no; do until_ok 15 docker exec "$n-$w" web-start check || fail "켜지지 않았다"; done
  run --name "$n-v" --network "$n" -e BAD="$BAD" -e N="$n" "$P" sh -c '
    hostname -i
    for w in yes no; do for ip in "$BAD, 198.51.100.1, 203.0.113.7" "198.51.100.1,2001:db8::7" "$BAD"; do
      wget -q -T 5 -O /dev/null --header "Host: web" --header "X-Forwarded-For: $ip" --header "CloudFront-Viewer-Address: $BAD" "http://$N-$w/api/shared/1"
    done; done' | tr -d '\r' >"$tmp/cf.me"
  sleep 1
  ip=$(cat "$tmp/cf.me")
  for w in yes no; do
    docker logs "$n-$w" >"$tmp/cf-$w.log" 2>&1
    docker exec "$n-$w" cat /var/log/caddy/access.log >"$tmp/cf-$w.access"
    printf '%s\n' "$ip" 203.0.113.7 2001:db8::7 198.51.100.1 >"$tmp/cf-$w.ip"
    is_clean "cf-$w" || fail "CloudFront를 거칠 때 있으면 안 되는 값이나 칸이 있다. $tmp/cf-$w.*"
    grep -o '"client_ip":"[^"]*' "$tmp/cf-$w.access" | cut -d'"' -f4 | tr '\n' ' ' >"$tmp/cf-$w.seen"
  done
  [ "$(cat "$tmp/cf-yes.seen")" = "203.0.113.7 2001:db8::7 $ip " ] || fail "사용자의 IP가 남지 않는다: $(cat "$tmp/cf-yes.seen")"
  ok "앞에 CloudFront가 있으면 그것이 붙인 사용자의 IP가 남는다. 사용자가 지어낸 앞의 값은 쓰지 않는다"
  [ "$(cat "$tmp/cf-no.seen")" = "$ip $ip $ip " ] || fail "믿지 않는 곳에서 보낸 IP를 적었다: $(cat "$tmp/cf-no.seen")"
  ok "TRUSTED_PROXIES를 비우면 X-Forwarded-For를 믿지 않는다"
  # 관리자의 접속 기록에 남는 IP다 (#281)
  [ "$(docker exec "$n-b" cat /tmp/for | tr -d '\r' | tr '\n' ' ')" = "203.0.113.7 2001:db8::7 $ip $ip $ip $ip " ] || fail "백엔드가 받은 사용자의 IP가 다르다"
  ok "백엔드도 같은 IP 하나만 받는다"
}
has() { grep -E "$2" "$tmp/$1" >/dev/null || fail "시험하려던 일이 일어나지 않았다: $1 $2"; }
on() {
  clean_case on "백엔드가 켜졌을 때. 404, 실시간 연결과 답이 끊긴 것, 모르는 Host" on http://web
  has on.access '"status":404.*"route":"/api/login/callback"'
  has on.access '"status":200.*"route":"/shared"'
  has on.access '"route":"/api/kakao"'
  has on.access '"route":"unmatched"'
  has on.access '"method":"OTHER"'
  has on.access '"status":0\}$' # 모르는 Host
  [ "$(grep -c '"route":"/api/trips"' "$tmp/on.access")" = 2 ] || fail "실시간 연결 두 개가 기록에 없다"
  [ "$(grep -c '"logger":"http.handlers.reverse_proxy"' "$tmp/on.log")" -ge 2 ] || fail "답을 보내다 끊긴 것이 오류 로그에 없다"
  request_ids
}
off() {
  clean_case off "백엔드가 꺼졌을 때(502)" off http://web
  has off.access '"status":502.*"route":"/api/shared"'
}
raised() {
  clean_case raised "502를 오류 로그에 적을 때" off http://web '/^\thandle_errors {/,/^\t}/d'
  has raised.log '"logger":"http.log.error".*"status":502'
}

cases=(retention restart broken rolls on off raised cloudfront
  "clean_case domain '도메인 주소. http는 https로 보낸다' off site.example.com"
  "caught_case nofilter '오류 로그의 request' on '/^\t\t\trequest delete/d'"
  "caught_case nomsg '오류 로그의 msg' off '/^\thandle_errors {/,/^\t}/d; s/message_key \"\"/message_key msg/; /msg delete/d'"
  "caught_case nouri '접속 기록의 주소' on '/request>uri delete/d'"
  "caught_case noheaders '접속 기록의 머리말' on '/request>headers delete/d'"
  "caught_case nofile '접속 기록을 파일에만 적는 것(IP)' on '/^\t\toutput file/,/^\t\t}/d'")
pids=()
for i in "${!cases[@]}"; do
  (trap - EXIT; eval "${cases[$i]}") >"$tmp/case-$i.txt" 2>&1 &
  pids+=($!)
done
bad=0
for i in "${!cases[@]}"; do
  wait "${pids[$i]}" || { bad=1; echo "실패한 시험: ${cases[$i]}"; }
  cat "$tmp/case-$i.txt"
done
[ $bad = 0 ] || exit 1
echo "모두 통과"
