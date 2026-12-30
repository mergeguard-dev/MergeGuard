#!/usr/bin/env bash
# 점검이 도는 동안 MergeGuard가 띄운 컨테이너가 어떤 권한으로 떴는지 적어 둔다(CI에서 점검 옆에 띄워 둔다).
# 1초마다 이름이 mergeguard-로 시작하는 컨테이너를 찾아, 처음 보는 것마다 한 줄을 남긴다:
#   <이름> user=<실행 계정> capdrop=<뺀 권한> capadd=<더한 권한> secopt=<보안 옵션> readonly=<루트 읽기 전용>
# 컨테이너는 금방 사라지므로 놓치는 것이 있을 수 있다. 본 것만 적는다.
#
# 사용법: tools/e2e/watch-containers.sh <적을 파일> &      (끝낼 때는 그 프로세스를 kill)
#         tools/e2e/watch-containers.sh --check <적은 파일>  (앱 컨테이너가 하나 이상 있고, 모두 권한을 줄여 떴는지 본다)
set -uo pipefail

if [ "${1:-}" = "--check" ]; then
  f="${2:?적은 파일}"
  [ -s "$f" ] || { echo "::error::점검 중에 본 컨테이너가 없습니다"; exit 1; }
  cat "$f"
  bad=0
  apps=0
  while read -r line; do
    name="${line%% *}"
    case "$line" in *"capdrop=[ALL]"*) ;; *) echo "::error::$name: 권한을 모두 빼지 않았습니다"; bad=1 ;; esac
    case "$line" in *"secopt=["*"no-new-privileges"*) ;; *) echo "::error::$name: no-new-privileges가 없습니다"; bad=1 ;; esac
    # 앱 컨테이너(더한 권한이 없는 것)는 root가 아닌 계정으로 돈다. DB 같은 서비스 컨테이너는 이미지가 정한 계정으로 시작한다.
    case "$line" in
      *"capadd=[]"*)
        apps=$((apps + 1))
        case "$line" in *" user= "* | *" user=0 "* | *" user=0:"* | *" user=root "*) echo "::error::$name: root로 돌았습니다"; bad=1 ;; esac
        ;;
    esac
  done < "$f"
  [ "$apps" -gt 0 ] || { echo "::error::앱 컨테이너를 하나도 보지 못했습니다"; bad=1; }
  [ "$bad" = 0 ] && echo "본 컨테이너 $(wc -l < "$f" | tr -d ' ')개(앱 $apps개) 모두 권한을 줄여 떴습니다"
  exit "$bad"
fi

OUT="${1:?적을 파일}"
: > "$OUT"
FORMAT='{{.Name}} user={{.Config.User}} capdrop={{.HostConfig.CapDrop}} capadd={{.HostConfig.CapAdd}} secopt={{.HostConfig.SecurityOpt}} readonly={{.HostConfig.ReadonlyRootfs}}'
while :; do
  for c in $(docker ps --filter name=mergeguard- --format '{{.Names}}' 2>/dev/null | tr -d '\r'); do
    grep -q "^$c " "$OUT" && continue
    docker inspect --format "$FORMAT" "$c" 2>/dev/null | tr -d '\r' | sed 's|^/||' >> "$OUT"
  done
  sleep 1
done
