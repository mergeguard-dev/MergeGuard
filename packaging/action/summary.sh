#!/usr/bin/env bash
# GitHub Action이 PR에 남길 요약(Markdown)을 만든다. 표준 출력으로 낸다.
#   summary.sh <판정> <점검 출력 파일> [실행 기록 JSON]
# 판정: PASS, VIOLATION, TEXT_CONFLICT, ERROR
# 실행 기록 JSON은 서버의 GET /api/runs/<id> 응답이다. 없거나 읽을 수 없으면 점검 출력만 붙인다.
# 환경 변수(모두 선택):
#   MG_LANG        ko(기본) 또는 en. 제목과 표 머리글의 언어. 규칙 이름과 값, 점검 출력은 바꾸지 않는다
#   MG_ID          프로젝트 ID. 댓글을 다시 찾는 표시에 쓴다
#   MG_LABEL       제목에 붙일 이름. 한 PR에서 점검을 여러 개 돌릴 때 구분하려고 쓴다
#   MG_A, MG_B     점검한 두 브랜치
#   MG_RULES_NOTE  어느 규칙 파일을 썼는지 한 줄
#   MG_VERSION     MergeGuard 판
#   MG_NA_STEPS    판정 보류의 이유가 "이 단계들이 네 버전 모두에서 건너뛰어짐"뿐일 때 그 단계 이름(쉼표로 이음). 이 PR에는 맞지 않는 입력이다
#   MG_NA_GREEN    1이면 그때 Action 단계가 실패하지 않는다(fail-on-inconclusive가 true가 아님). 초록 표시가 통과가 아니라고 제목에 적는다
set -euo pipefail
VERDICT="${1:?판정}"
OUTPUT="${2:?점검 출력 파일}"
RUN="${3:-}"
LANG_="${MG_LANG:-ko}"
[ "$LANG_" = en ] || LANG_=ko
HAVE_RUN=""
if [ -n "$RUN" ] && [ -s "$RUN" ] && jq -e '.runId' "$RUN" >/dev/null 2>&1; then HAVE_RUN=1; fi

t() { # t <ko> <en>
  if [ "$LANG_" = en ]; then printf '%s' "$2"; else printf '%s' "$1"; fi
}

# 앱의 결과 화면과 같은 기준이다. 통과여도 이 둘 가운데 하나면 "문제 없음"이라고 하지 않는다. 판정과 종료 코드는 그대로다.
#   1. 팀 테스트가 합친 결과에서만 실패했다
#   2. 브랜치에서 되던 요청이 합친 결과에서는 성공하지 못했다. 규칙이 이미 합친 결과에서만 생긴 위반으로 잡았거나, 사람이 정상적인 거절로 확인한 것은 뺀다
JQ_REFUSED='(.violations // [] | map(select(.classification == "MERGE_ONLY") | .rule)) as $caught
  | [(.record.failedAfterMerge // [])[] | select((.expectedBy // []) == []) | select(any((.rules // [])[]; IN($caught[])) | not)]'
TESTS_BROKE=""; REFUSED=0; CONFIRM=""; HELD=""
if [ -n "$HAVE_RUN" ]; then
  if jq -e '(.record.executions // {}) as $e | $e.MERGED.teamTests.status == "FAILED" and all("BASE","A","B"; $e[.].teamTests.status == "PASSED")' "$RUN" >/dev/null; then TESTS_BROKE=1; fi
  REFUSED="$(jq "$JQ_REFUSED | length" "$RUN")"
  # 점검 출력에 확인할 JSON이 나오는 것은 실행 기록에 confirm이 있을 때뿐이다(끝까지 관측했고 404나 5xx가 아닌 거절)
  if jq -e "$JQ_REFUSED | any(.[]; .confirm != null)" "$RUN" >/dev/null; then CONFIRM=1; fi
  if jq -e '.outcome == "INCONCLUSIVE" and ((.reasons // []) | length > 0 and all(.[]; test("^(MERGED|FIXED):REFUSED_AFTER_MERGE")))' "$RUN" >/dev/null; then HELD=1; fi
fi

COUNT=0
[ -z "$HAVE_RUN" ] || COUNT="$(jq -r '.violationCount // 0' "$RUN")"
case "$VERDICT" in
  PASS)
    if [ -n "$TESTS_BROKE" ]; then HEAD="⚠️ $(t '규칙 위반은 없지만 확인이 필요합니다. 합친 결과에서만 프로젝트의 테스트가 실패했습니다' 'No rule violation, but check needed. The project tests fail only in the merged result')"
    elif [ "$REFUSED" -gt 0 ]; then HEAD="⚠️ $(t '규칙 위반은 없지만 확인이 필요합니다. 브랜치에서 되던 요청이 합친 결과에서는 성공하지 못했습니다' 'No rule violation, but check needed. A request that worked on a branch does not succeed in the merged result')"
    else HEAD="✅ $(t '이 입력에서는 합쳐도 규칙을 지킵니다' 'The merged result keeps every rule for this input')"; fi ;;
  VIOLATION) HEAD="❌ $(t "지금 합치면 안 됩니다. 규칙 위반 ${COUNT}건" "Do not merge yet. ${COUNT} rule violation(s)")" ;;
  TEXT_CONFLICT) HEAD="⚠️ $(t 'Git 충돌입니다. 충돌을 먼저 풀어야 점검할 수 있습니다' 'Git conflict. Resolve it first, then the check can run')" ;;
  *) if [ -n "${MG_NA_STEPS:-}" ] && [ "${MG_NA_GREEN:-}" = 1 ]; then HEAD="⚠️ $(t '점검하지 못했습니다. 이 입력은 이 PR에 맞지 않습니다. 검사 표시가 초록이어도 통과가 아닙니다' 'Not checked. This input does not fit this pull request. The green check mark is not a pass')"
    elif [ -n "${MG_NA_STEPS:-}" ]; then HEAD="⚠️ $(t '점검하지 못했습니다. 이 입력은 이 PR에 맞지 않습니다. 문제 없음이 아닙니다' 'Not checked. This input does not fit this pull request. This is not a pass')"
    elif [ -n "$HELD" ]; then HEAD="⚠️ $(t '판정을 미뤘습니다. 브랜치에서 되던 요청이 합친 뒤에 거절됐습니다. 문제 없음이 아닙니다' 'No verdict yet. A request that worked on a branch is refused after the merge. This is not a pass')"
    else HEAD="⚠️ $(t '점검을 끝내지 못했습니다. 문제 없음이 아닙니다' 'The check did not finish. This is not a pass')"; fi ;;
esac

echo "<!-- mergeguard-check:${MG_ID:-project} -->"
echo "### MergeGuard${MG_LABEL:+ ($MG_LABEL)}: $HEAD"
echo
LINE=""
[ -z "${MG_A:-}" ] || LINE="\`${MG_A}\` + \`${MG_B:-}\`"
if [ -n "$HAVE_RUN" ]; then
  CASE="$(jq -r '.caseId // empty' "$RUN")"
  [ -z "$CASE" ] || LINE="${LINE:+$LINE · }$(t '입력' 'input') \`$CASE\`"
fi
[ -z "${MG_RULES_NOTE:-}" ] || LINE="${LINE:+$LINE · }${MG_RULES_NOTE}"
[ -z "$LINE" ] || { echo "$LINE"; echo; }

if [ -n "$HAVE_RUN" ]; then
  # 네 버전을 각각 빌드해 같은 입력으로 돌린 결과. 팀 테스트가 모두 통과해도 합친 결과에서만 규칙이 깨질 수 있다.
  if jq -e '(.record.executions // {}) | length > 0' "$RUN" >/dev/null; then
    if [ "$LANG_" = en ]; then
      echo "| Version | Commit | Run | Project tests |"
    else
      echo "| 버전 | 커밋 | 실행 | 프로젝트의 테스트 |"
    fi
    echo "|---|---|---|---|"
    jq -r --arg lang "$LANG_" '
      def cell: tostring | gsub("\\|"; "\\|") | gsub("[\\r\\n]+"; " ");
      def name: if $lang == "en" then {BASE:"BASE (before both)", A:"A", B:"B", MERGED:"MERGED (A + B)", FIXED:"FIXED"}[.] // .
                else {BASE:"BASE (갈라지기 전)", A:"A", B:"B", MERGED:"MERGED (합친 결과)", FIXED:"FIXED (고친 브랜치)"}[.] // . end;
      def tests: if . == null then "-"
                 elif .status == "PASSED" then (if $lang == "en" then "\(.tests) passed" else "\(.tests)개 통과" end)
                 elif (.failed // 0) > 0 then (if $lang == "en" then "\(.failed) of \(.tests) failed" else "\(.tests)개 중 \(.failed)개 실패" end)
                 else (.status // "-") end;
      . as $r
      | ["BASE","A","B","MERGED","FIXED"][] as $v
      | ($r.record.executions[$v] // empty) as $e
      | "| \($v | name) | `\(($r.versions[$v] // $r.record.versions[$v] // "-") | .[0:7])` | \(($e.status // "-") | cell)\(if ($e.detail | type) == "string" then " " + ($e.detail | cell) else "" end) | \($e.teamTests | tests | cell) |"
    ' "$RUN"
    echo
  fi
  if jq -e '(.violations // []) | length > 0' "$RUN" >/dev/null; then
    if [ "$LANG_" = en ]; then
      echo "| Rule | Subject | Expected | Actual | Where |"
    else
      echo "| 규칙 | 대상 | 기대 | 실제 | 어디서 |"
    fi
    echo "|---|---|---|---|---|"
    jq -r --arg lang "$LANG_" '
      def cell: tostring | gsub("\\|"; "\\|") | gsub("[\\r\\n]+"; " ");
      def where: if .classification == "MERGE_ONLY" then (if $lang == "en" then "**only in the merged result**" else "**합친 결과에서만**" end)
                 else "\(.classification // "-") (\((.violatedIn // []) | join(", ")))" end;
      (.violations // [])[0:20][]
      | "| `\(.rule | cell)` | \(.subjectId // "-" | cell) | \(.expected // "-" | cell) | \(.actual // "-" | cell) | \(where) |"
    ' "$RUN"
    MORE="$(jq -r '((.violations // []) | length) - 20' "$RUN")"
    [ "$MORE" -le 0 ] || echo "| … | $(t "나머지 ${MORE}건은 아래 출력에" "${MORE} more in the output below") | | | |"
    echo
  fi
  if [ "$REFUSED" -gt 0 ]; then
    if [ "$LANG_" = en ]; then
      echo "| Request that worked on a branch | BASE | A | B | MERGED |"
    else
      echo "| 브랜치에서 되던 요청 | BASE | A | B | 합친 결과 |"
    fi
    echo "|---|---|---|---|---|"
    jq -r '
      def cell: tostring | gsub("\\|"; "\\|") | gsub("[\\r\\n]+"; " ");
      '"$JQ_REFUSED"'[]
      | "| \(.step | cell) | \(.before.BASE // "-") | \(.before.A // "-") | \(.before.B // "-") | **\(.merged | cell)** |"
    ' "$RUN"
    echo
    NOTE="$(t '합쳐서 생긴 문제일 수 있습니다. 성공해야 하는 요청이면 규칙(succeeds)으로 정합니다.' 'The merge may have caused this. If the request must succeed, add a succeeds rule.')"
    [ -z "$CONFIRM" ] || NOTE="$NOTE $(t '정상적인 거절이면 아래 점검 출력에 있는 JSON에 이유를 적어 대상 브랜치의 규칙 파일에 넣습니다.' 'If the refusal is expected, take the JSON in the check output below, write the reason in it and add it to the rule file on the base branch.')"
    [ -n "$HELD" ] || NOTE="$NOTE $(t '이 알림은 판정을 바꾸지 않습니다.' 'This notice does not change the verdict.')"
    echo "$NOTE"
    echo
  fi
  jq -r --arg lang "$LANG_" '
    def cell: tostring | gsub("[\\r\\n]+"; " ");
    def changed: (.changed // []) | if . == [] then ""
      elif $lang == "en" then ". **The code has changed since this was confirmed** (new commits on \(map("`\(cell)`") | join(", "))). Check that the reason still holds"
      else ". **확인한 뒤 코드가 바뀌었습니다**(새 커밋: \(map("`\(cell)`") | join(", "))). 거절된 이유가 그대로인지 확인하세요" end;
    (.record.failedAfterMerge // [])[] | . as $m | (.expectedBy // [])[]
    | if $lang == "en" then "Refused only in the merged result, recorded as expected: \($m.step | cell) (\($m.merged)), \(.title | cell) (`\(.id)`)\(changed)\n"
      else "합친 결과에서만 거절됐고 정상으로 확인해 둔 요청: \($m.step | cell) (\($m.merged)), \(.title | cell) (`\(.id)`)\(changed)\n" end
  ' "$RUN"
  # 그 요청을 받은 모든 버전이 똑같이 거절한 요청. 합쳐서 생긴 일이 아니라 판정은 그대로지만, 이 입력으로 보지 못한 것을 적는다
  jq -r --arg lang "$LANG_" '
    def cell: tostring | gsub("[\\r\\n]+"; " ");
    (.record.refusedEverywhere // [])[]
    | (if (.sent // 1) > 1 then (if $lang == "en" then ", \(.refused) of \(.sent) sends" else ", \(.sent)번 중 \(.refused)번" end) else "" end) as $count
    | (if (.answer // "") == "" then "" elif $lang == "en" then " The app answered: `\(.answer | cell | gsub("`"; "\u0027"))`" else " 앱의 답: `\(.answer | cell | gsub("`"; "\u0027"))`" end) as $answer
    | if $lang == "en" then "Refused the same way by every version that received it (\((.versions // []) | join(", "))): \(.step | cell) (\(.responses)\($count)). The merge did not cause this, so the verdict is unchanged. This input does not show what happens when the request succeeds.\($answer)\n"
      else "받은 버전(\((.versions // []) | join(", "))) 모두가 똑같이 거절한 요청: \(.step | cell) (\(.responses)\($count)). 합쳐서 생긴 일이 아니므로 판정은 그대로입니다. 이 요청이 성공했을 때의 결과는 이 입력으로 알 수 없습니다.\($answer)\n" end
  ' "$RUN"
  if [ "$VERDICT" = TEXT_CONFLICT ] && jq -e '(.record.merge.conflictFiles // []) | length > 0' "$RUN" >/dev/null; then
    echo "$(t '충돌한 파일' 'Conflicting files'):"
    jq -r '.record.merge.conflictFiles[0:30][] | "- `\(.)`"' "$RUN"
    echo
  fi
fi

echo "<details><summary>$(t '점검 출력' 'Check output')</summary>"
echo
echo '```text'
# 댓글은 65536자를 넘길 수 없다. 끝의 200줄만 붙이고, 닫는 표시와 겹치는 글자는 바꾼다.
# 화면 주소(http://127.0.0.1...)는 CI의 서버가 꺼지면 열 수 없으므로 뺀다. 주소만 알려 주는 줄은 통째로, 나머지는 주소만 지운다.
tail -200 "$OUTPUT" | sed -E -e '/^(자세히|서버가 켜져 있으면 화면에서도 볼 수 있습니다): http:\/\/127\.0\.0\.1/d' -e 's/:? *http:\/\/127\.0\.0\.1[^[:space:])]*//g' -e 's/```/` ` `/g'
echo '```'
echo
echo "</details>"
echo
FOOT="$(t '한 번에 입력 하나로 점검합니다. 이 입력에서 통과했다고 다른 입력까지 보장하지는 않습니다.' 'One input per check. Passing this input does not prove other inputs are safe.')"
echo "<sub>MergeGuard${MG_VERSION:+ $MG_VERSION} · $FOOT</sub>"
