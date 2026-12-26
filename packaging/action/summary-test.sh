#!/usr/bin/env bash
# summary.sh 가 만드는 요약을 저장해 둔 실행 기록으로 확인한다. 필요한 것: bash, jq
#   packaging/action/summary-test.sh
set -euo pipefail
cd "$(dirname "$0")"
TMP="$(mktemp -d)"
trap 'rm -rf "${TMP:?}"' EXIT
printf '점검 R20261221-142120-c18a 시작\n결과: 규칙 위반 3건\n코드 ```울타리``` 가 든 줄\n서버가 켜져 있으면 화면에서도 볼 수 있습니다: http://127.0.0.1:8080/#/help/errors/ENVIRONMENT_ERROR\n결과는 화면에서 확인하세요: http://127.0.0.1:8080/#/runs/R1\n자세히: http://127.0.0.1:8080/#/runs/R20261221-142120-c18a\n' > "$TMP/out.txt"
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
lacks "위반" "$S" '화면에서도 볼 수 있습니다'
has "위반" "$S" '결과는 화면에서 확인하세요'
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

# 통과여도 합친 결과에서만 안 되는 것이 있으면 앱처럼 "확인 필요"로 말한다
note() { # note <failedAfterMerge 한 건에 더할 JSON> [실행 기록에 더할 jq]
  jq --argjson more "$1" '.outcome = "PASS" | .violations = [] | .violationCount = 0
    | .record.failedAfterMerge = [{step:"주문|둘째", before:{BASE:"SKIPPED",A:"201",B:"201"}, merged:"201,409", rules:[]} + $more]'"${2:-}" \
    testdata/run-violation.json > "$TMP/note.json"
}
note '{"confirm":{"id":"REFUSAL_OK_1"}}'
S="$(./summary.sh PASS "$TMP/out.txt" "$TMP/note.json")"
has "거절 알림" "$S" '### MergeGuard: ⚠️ 규칙 위반은 없지만 확인이 필요합니다. 브랜치에서 되던 요청이'
has "거절 알림" "$S" '| 주문\|둘째 | SKIPPED | 201 | 201 | **201,409** |'
lacks "거절 알림" "$S" '✅'
S="$(MG_LANG=en ./summary.sh PASS "$TMP/out.txt" "$TMP/note.json")"
has "거절 알림 영어" "$S" '⚠️ No rule violation, but check needed. A request that worked on a branch'
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/note.json")"
has "판정 보류의 거절 알림" "$S" '⚠️ 점검을 끝내지 못했습니다'
has "판정 보류의 거절 알림" "$S" '**201,409**'
has "확인할 수 있는 거절" "$S" '아래 점검 출력에 있는 JSON'
# 점검 출력에 확인할 JSON이 없으면(끝까지 돌지 못했거나 404, 5xx) 있다고 하지 않는다
note '{}'
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/note.json")"
has "확인할 수 없는 거절" "$S" '성공해야 하는 요청이면 규칙(succeeds)'
lacks "확인할 수 없는 거절" "$S" '아래 점검 출력에 있는'
# 설명되지 않은 거절 때문에 미룬 판정은 점검이 끝나지 않은 것과 다르게 말한다
note '{"confirm":{"id":"REFUSAL_OK_1"}}' ' | .outcome = "INCONCLUSIVE" | .reasons = ["MERGED:REFUSED_AFTER_MERGE(요청 \"주문\" 응답 409)"]'
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/note.json")"
has "미룬 판정" "$S" '⚠️ 판정을 미뤘습니다. 브랜치에서 되던 요청이 합친 뒤에 거절됐습니다'
lacks "미룬 판정" "$S" '판정을 바꾸지 않습니다'
S="$(MG_LANG=en ./summary.sh ERROR "$TMP/out.txt" "$TMP/note.json")"
has "미룬 판정 영어" "$S" '⚠️ No verdict yet. A request that worked on a branch is refused after the merge'

note '{"expectedBy":[{"id":"REFUSAL_OK_1","title":"재고는 하나뿐"}]}'
S="$(./summary.sh PASS "$TMP/out.txt" "$TMP/note.json")"
has "확인한 거절" "$S" '✅ 이 입력에서는 합쳐도 규칙을 지킵니다'
has "확인한 거절" "$S" '정상으로 확인해 둔 요청: 주문|둘째 (201,409), 재고는 하나뿐 (`REFUSAL_OK_1`)'
lacks "확인한 거절" "$S" '| 브랜치에서 되던 요청 |'
lacks "확인한 거절" "$S" '코드가 바뀌었습니다'
note '{"expectedBy":[{"id":"REFUSAL_OK_1","title":"재고는 하나뿐","changed":["main"]}]}'
S="$(./summary.sh PASS "$TMP/out.txt" "$TMP/note.json")"
has "확인한 뒤 새 커밋" "$S" '✅ 이 입력에서는 합쳐도 규칙을 지킵니다'
has "확인한 뒤 새 커밋" "$S" '(`REFUSAL_OK_1`). **확인한 뒤 코드가 바뀌었습니다**(새 커밋: `main`)'
S="$(MG_LANG=en ./summary.sh PASS "$TMP/out.txt" "$TMP/note.json")"
has "확인한 뒤 새 커밋 영어" "$S" '**The code has changed since this was confirmed** (new commits on `main`)'

note '{"rules":["READ"]}' ' | .violations = [{rule:"READ",subjectId:"주문",classification:"MERGE_ONLY"}]'
S="$(./summary.sh VIOLATION "$TMP/out.txt" "$TMP/note.json")"
lacks "규칙이 잡은 거절" "$S" '| 브랜치에서 되던 요청 |'

note '{"expectedBy":[{"id":"X","title":"x"}]}' ' | .record.executions.MERGED.teamTests = {status:"FAILED",tests:8,failed:1}'
S="$(./summary.sh PASS "$TMP/out.txt" "$TMP/note.json")"
has "합친 결과에서만 테스트 실패" "$S" '⚠️ 규칙 위반은 없지만 확인이 필요합니다. 합친 결과에서만 프로젝트의 테스트가 실패했습니다'

# 실행 기록을 읽지 못해도 점검 출력은 붙는다. 통과로 보이면 안 된다.
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/없는-파일.json")"
has "기록 없음" "$S" '점검을 끝내지 못했습니다. 문제 없음이 아닙니다'
has "기록 없음" "$S" '결과: 규칙 위반 3건'
lacks "기록 없음" "$S" '| 버전 |'
echo '{' > "$TMP/broken.json"
S="$(./summary.sh ERROR "$TMP/out.txt" "$TMP/broken.json")"
lacks "깨진 기록" "$S" '| 버전 |'

# 입력의 단계가 네 버전 모두에서 건너뛰어진 판정 보류(이 PR에는 맞지 않는 입력). 단계가 초록으로 끝나면 제목이 그 초록을 통과로 읽지 말라고 한다
S="$(MG_NA_STEPS=취소 MG_NA_GREEN=1 ./summary.sh ERROR "$TMP/out.txt" testdata/run-violation.json)"
has "해당 없음, 초록" "$S" '### MergeGuard: ⚠️ 점검하지 못했습니다. 이 입력은 이 PR에 맞지 않습니다. 검사 표시가 초록이어도 통과가 아닙니다'
lacks "해당 없음, 초록" "$S" '점검을 끝내지 못했습니다'
S="$(MG_LANG=en MG_NA_STEPS=cancel MG_NA_GREEN=1 ./summary.sh ERROR "$TMP/out.txt" testdata/run-violation.json)"
has "해당 없음, 초록, 영어" "$S" 'Not checked. This input does not fit this pull request. The green check mark is not a pass'
S="$(MG_NA_STEPS=취소 ./summary.sh ERROR "$TMP/out.txt" testdata/run-violation.json)"
has "해당 없음, 실패" "$S" '⚠️ 점검하지 못했습니다. 이 입력은 이 PR에 맞지 않습니다. 문제 없음이 아닙니다'
lacks "해당 없음, 실패" "$S" '초록'
S="$(MG_NA_GREEN=1 ./summary.sh ERROR "$TMP/out.txt" testdata/run-violation.json)"
has "단계 이름 없이" "$S" '⚠️ 점검을 끝내지 못했습니다'

# 모든 버전이 똑같이 거절한 요청은 판정을 바꾸지 않고 적는다
jq '.outcome = "PASS" | .violations = [] | .violationCount = 0 | .record.refusedEverywhere = [{"step":"주문","responses":"409,201","refused":1,"sent":2,"versions":["BASE","A","B","MERGED"],"answer":"{\"error\":\"재고 `부족`\"}"}]' testdata/run-violation.json > "$TMP/everywhere.json"
S="$(./summary.sh PASS "$TMP/out.txt" "$TMP/everywhere.json")"
has "똑같이 거절" "$S" '✅ 이 입력에서는 합쳐도 규칙을 지킵니다'
has "똑같이 거절" "$S" '받은 버전(BASE, A, B, MERGED) 모두가 똑같이 거절한 요청: 주문 (409,201, 2번 중 1번). 합쳐서 생긴 일이 아니므로 판정은 그대로입니다.'
has "똑같이 거절" "$S" "앱의 답: \`{\"error\":\"재고 '부족'\"}\`"
[ "$(grep -c '```' <<< "$S")" = 2 ] || { echo "실패: 똑같이 거절 — 코드 울타리 수가 2가 아님"; FAILED=1; }
S="$(MG_LANG=en ./summary.sh PASS "$TMP/out.txt" "$TMP/everywhere.json")"
has "똑같이 거절 영어" "$S" 'Refused the same way by every version that received it (BASE, A, B, MERGED): 주문 (409,201, 1 of 2 sends). The merge did not cause this, so the verdict is unchanged.'

[ "$FAILED" = 0 ] && echo "summary-test: 모두 통과"
exit "$FAILED"
