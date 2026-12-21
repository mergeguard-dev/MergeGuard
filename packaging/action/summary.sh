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

COUNT=0
[ -z "$HAVE_RUN" ] || COUNT="$(jq -r '.violationCount // 0' "$RUN")"
case "$VERDICT" in
  PASS) HEAD="✅ $(t '이 입력에서는 합쳐도 규칙을 지킵니다' 'The merged result keeps every rule for this input')" ;;
  VIOLATION) HEAD="❌ $(t "지금 합치면 안 됩니다. 규칙 위반 ${COUNT}건" "Do not merge yet. ${COUNT} rule violation(s)")" ;;
  TEXT_CONFLICT) HEAD="⚠️ $(t 'Git 충돌입니다. 충돌을 먼저 풀어야 점검할 수 있습니다' 'Git conflict. Resolve it first, then the check can run')" ;;
  *) HEAD="⚠️ $(t '점검을 끝내지 못했습니다. 문제 없음이 아닙니다' 'The check did not finish. This is not a pass')" ;;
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
# 화면 주소(자세히: http://127.0.0.1...)는 CI의 서버가 꺼지면 열 수 없으므로 뺀다.
tail -200 "$OUTPUT" | sed -e '/^자세히: http:\/\/127\.0\.0\.1/d' -e 's/```/` ` `/g'
echo '```'
echo
echo "</details>"
echo
FOOT="$(t '한 번에 입력 하나로 점검합니다. 이 입력에서 통과했다고 다른 입력까지 보장하지는 않습니다.' 'One input per check. Passing this input does not prove other inputs are safe.')"
echo "<sub>MergeGuard${MG_VERSION:+ $MG_VERSION} · $FOOT</sub>"
