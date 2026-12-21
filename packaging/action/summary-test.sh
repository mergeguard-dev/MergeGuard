#!/usr/bin/env bash
# summary.sh 가 만드는 요약을 저장해 둔 실행 기록으로 확인한다. 필요한 것: bash, jq
#   packaging/action/summary-test.sh
set -euo pipefail
cd "$(dirname "$0")"
TMP="$(mktemp -d)"
trap 'rm -rf "${TMP:?}"' EXIT
printf '점검 R20261221-142120-c18a 시작\n결과: 규칙 위반 3건\n코드 ```울타리``` 가 든 줄\n자세히: http://127.0.0.1:8080/#/runs/R20261221-142120-c18a\n' > "$TMP/out.txt"
FAILED=0
has() { # has <이름> <글> <있어야 할 글자>
  if ! grep -qF -- "$3" <<< "$2"; then echo "실패: $1 — 없음: $3"; FAILED=1; fi
}
lacks() {
  if grep -qF -- "$3" <<< "$2"; then echo "실패: $1 — 있으면 안 됨: $3"; FAILED=1; fi
}

S="$(MG_ID=booking MG_A=feature/extend MG_B=main MG_VERSION=0.10.0 ./summary.sh VIOLATION "$TMP/out.txt" testdata/run-violation.json)"
has "위반" "$S" '<!-- mergeguard-check:booking -->'
has "위반" "$S" '규칙 위반 3건'
has "위반" "$S" '`feature/extend` + `main` · 입력 `booking-overlap`'
has "위반" "$S" '| MERGED (합친 결과) | `7291f6e` | OK | 8개 통과 |'
has "위반" "$S" '| `BOOKING_RESPONSE` | BOOK | REJECTED | ACCEPTED | **합친 결과에서만** |'
has "위반" "$S" 'MergeGuard 0.10.0'
lacks "위반" "$S" '127.0.0.1'
# 점검 출력에 든 코드 울타리가 요약의 울타리를 닫지 않아야 한다. 울타리는 여는 것과 닫는 것 둘뿐이다.
[ "$(grep -c '```' <<< "$S")" = 2 ] || { echo "실패: 위반 — 코드 울타리 수가 2가 아님"; FAILED=1; }
[ "$(head -1 <<< "$S")" = '<!-- mergeguard-check:booking -->' ] || { echo "실패: 위반 — 첫 줄이 표시가 아님"; FAILED=1; }

S="$(MG_LANG=en ./summary.sh VIOLATION "$TMP/out.txt" testdata/run-violation.json)"
has "영어" "$S" 'Do not merge yet. 3 rule violation(s)'
has "영어" "$S" '| MERGED (A + B) | `7291f6e` | OK | 8 passed |'
has "영어" "$S" '**only in the merged result**'
has "영어" "$S" '<!-- mergeguard-check:project -->'

S="$(./summary.sh TEXT_CONFLICT "$TMP/out.txt" testdata/run-conflict.json)"
has "충돌" "$S" 'Git 충돌입니다'
has "충돌" "$S" '- `src/main/java/lab/booking/RoomSchedule.java`'
lacks "충돌" "$S" '| 규칙 |'

S="$(MG_LABEL=stockroom ./summary.sh PASS "$TMP/out.txt" testdata/run-violation.json)"
has "통과" "$S" '### MergeGuard (stockroom): ✅ 이 입력에서는 합쳐도 규칙을 지킵니다'

# 실행 기록을 읽지 못해도 점검 출력은 붙는다. 통과로 보이면 안 된다.
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/없는-파일.json")"
has "기록 없음" "$S" '점검을 끝내지 못했습니다. 문제 없음이 아닙니다'
has "기록 없음" "$S" '결과: 규칙 위반 3건'
lacks "기록 없음" "$S" '| 버전 |'
echo '{' > "$TMP/broken.json"
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/broken.json")"
lacks "깨진 기록" "$S" '| 버전 |'

[ "$FAILED" = 0 ] && echo "summary-test: 모두 통과"
exit "$FAILED"
