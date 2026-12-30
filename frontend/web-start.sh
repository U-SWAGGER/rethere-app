#!/bin/sh
# web 컨테이너를 켠다. Caddy와 함께, 90일이 지난 접속 기록을 지우는 일을 돌린다. 까닭은 docs/22의 5장에 있다.
#   web-start         켜기
#   web-start clean   한 번 지우기
#   web-start check   지우는 일이 잘 돌고 있는지. compose의 healthcheck가 부른다
set -u
umask 077

# 지우는 범위를 바꿀 수 없게 폴더와 기간은 설정으로 받지 않는다
DIR=/var/log/caddy
CURRENT=$DIR/access.log
KEEP=$((90 * 86400))
STATE=/run/access-log
EVERY=${ACCESS_LOG_EVERY:-3600} # 초. 시험할 때만 줄인다

# 파일 이름만 적는다. 기록의 내용과 IP를 적지 않는다
say() { printf '{"level":"%s","logger":"access-log","msg":"%s"}\n' "$1" "$2" >&2; }

seconds() { date -u -d "$1" +%s 2>/dev/null; }

# 파일에서 가장 오래된 줄의 시각. 파일을 고친 시각은 복사하거나 이어 쓰면 바뀌어서 믿지 않는다
first_line() {
  case $1 in *.gz | *.gz.tmp) zcat "$1" ;; *) cat "$1" ;; esac 2>/dev/null |
    grep -m1 '^{"time":"[0-9-]\{10\}T[0-9:]\{8\}' | cut -c10-28 | tr T ' '
}

# access-2026-12-30T00-00-00.000-time.log -> 2026-12-30 00:00:00. 나눈 때이므로 안의 줄보다 늦다
name_time() {
  n=${1##*/access-}
  t=${n#*T}
  echo "${n%%T*} $(echo "${t%%.*}" | tr - :)"
}

# 둘 가운데 이른 것. 서버의 시계가 틀렸거나 줄을 읽지 못해도 오래 남지 않는 쪽을 고른다
oldest() {
  named=$(seconds "$(name_time "$1")") || return 1
  written=$(seconds "$(first_line "$1")") || written=$named
  [ "$written" -lt "$named" ] && echo "$written" || echo "$named"
}

# Caddy가 나눈 파일과 우리가 옮긴 파일만 다룬다. 지금 쓰는 access.log는 여기에 맞지 않는다
is_old_log() {
  [ -f "$1" ] && [ ! -L "$1" ] || return 1
  n=${1##*/}
  n=${n%.tmp}
  case ${n%.gz} in
    access-[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]-[0-9][0-9]-[0-9][0-9].[0-9][0-9][0-9]-time.log) ;;
    access-[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]-[0-9][0-9]-[0-9][0-9].[0-9][0-9][0-9]-size.log) ;;
    access-[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]-[0-9][0-9]-[0-9][0-9].[0-9][0-9][0-9]-start.log) ;;
    *) return 1 ;;
  esac
}

clean() {
  result=ok
  now=$(date +%s)
  if [ ! -d "$DIR" ] || [ -L "$DIR" ]; then
    say error "접속 기록 폴더가 없거나 링크다"
    echo failed >"$STATE"
    return 1
  fi
  for f in "$DIR"/*; do
    [ -e "$f" ] || [ -L "$f" ] || continue
    [ "$f" = "$CURRENT" ] && continue
    if ! is_old_log "$f"; then
      say warn "모르는 파일이라 지우지 않는다: $(echo "${f##*/}" | tr -cd 'A-Za-z0-9._-')"
      continue
    fi
    if ! from=$(oldest "$f"); then
      say error "날짜를 읽지 못했다: ${f##*/}"
      result=failed
      continue
    fi
    [ $((now - from)) -ge "$KEEP" ] || continue
    if rm -f -- "$f" 2>/dev/null && [ ! -e "$f" ]; then
      say info "90일이 지나 지웠다: ${f##*/}"
    else
      say error "90일이 지났는데 지우지 못했다: ${f##*/}"
      result=failed
    fi
  done
  # 지금 쓰는 파일은 날마다 나뉜다. 이틀이 지난 줄이 있으면 나누기가 멈춘 것이다
  if from=$(seconds "$(first_line "$CURRENT")") && [ $((now - from)) -ge $((2 * 86400)) ]; then
    say error "지금 쓰는 접속 기록이 이틀 넘게 나뉘지 않았다"
    result=failed
  fi
  echo "$result" >"$STATE"
  [ "$result" = ok ]
}

check() {
  if ! grep -qx ok "$STATE" 2>/dev/null; then
    echo "접속 기록을 지우지 못했다. 로그의 access-log를 본다"
    return 1
  fi
  if [ $(($(date +%s) - $(stat -c %Y "$STATE"))) -ge $((EVERY + 600)) ]; then
    echo "접속 기록을 지우는 일이 멈췄다"
    return 1
  fi
}

# 꺼지기 전에 쓰던 파일을 따로 둔다. 그대로 두면 Caddy가 이어 써서 옛 줄이 오늘의 파일로 넘어간다
set_aside() {
  [ -s "$CURRENT" ] || return 0
  from=$(seconds "$(first_line "$CURRENT")") || from=$(stat -c %Y "$CURRENT")
  i=0
  while [ $i -lt 1000 ]; do
    to=$DIR/access-$(date -u -d "@$from" +%Y-%m-%dT%H-%M-%S).$(printf %03d $i)-start.log
    if [ ! -e "$to" ] && [ ! -L "$to" ]; then
      mv "$CURRENT" "$to" && return 0
      break
    fi
    i=$((i + 1))
  done
  say error "꺼지기 전에 쓰던 접속 기록을 옮기지 못했다"
}

keep_cleaning() {
  nap=
  trap 'kill $nap 2>/dev/null; exit 0' TERM # 지우던 파일 하나는 끝내고 멈춘다
  while :; do
    sleep "$EVERY" &
    nap=$!
    wait $nap
    clean
  done
}

start() {
  if [ -L "$DIR" ] || [ -L "$CURRENT" ]; then
    say error "접속 기록의 자리가 링크다. 다른 파일에 적을 수 있어 켜지 않는다"
    exit 1
  fi
  # 전에 만든 볼륨이어도 root만 읽게 한다
  mkdir -p "$DIR" && chmod 700 "$DIR" || say error "접속 기록 폴더의 권한을 바꾸지 못했다"
  set_aside
  clean

  caddy=
  cleaner=
  trap 'kill -TERM $caddy $cleaner 2>/dev/null' TERM INT
  caddy run --config /etc/caddy/Caddyfile --adapter caddyfile &
  caddy=$!
  keep_cleaning &
  cleaner=$!
  wait $caddy
  code=$?
  # 신호를 받으면 wait가 먼저 끝난다. Caddy가 정말 끝날 때까지 다시 기다린다
  while kill -0 $caddy 2>/dev/null; do
    wait $caddy
    code=$?
  done
  kill -TERM $cleaner 2>/dev/null
  wait $cleaner
  exit $code
}

case ${1:-start} in
  start) start ;;
  clean) clean ;;
  check) check ;;
  *) echo "web-start [start|clean|check]" >&2 && exit 2 ;;
esac
