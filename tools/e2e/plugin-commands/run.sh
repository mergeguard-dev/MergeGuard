#!/usr/bin/env bash
# Claude Code 플러그인의 슬래시 명령 셋(/mergeguard:setup, rules, check)을 실제 Claude Code로 끝까지 돌려 본다.
# 유료 AI는 부르지 않는다. Claude Code가 모델을 부르는 주소를 이 PC의 가짜 모델 서버(fake-model.mjs)로 돌리고,
# 그 서버는 사람이 미리 적은 대본(scenario-stockroom.mjs)대로만 답한다. 나머지는 모두 진짜다:
# Claude Code가 플러그인을 읽어 슬래시 명령을 펼치고, 플러그인의 MCP 서버(MergeGuard의 /mcp)에 붙어 도구를 부르고,
# MergeGuard 서버가 예제 저장소의 네 버전을 실제로 빌드해 띄워 판정한다.
#
# 확인하는 것: 명령이 펼쳐지는지, 명령마다 필요한 도구가 모델에게 보이고 허락 없이 불리는지, 서버가 그 호출을 받아들이는지,
#             AI가 낸 것이 모두 "사람이 정하기 전"(pending) 상태로 남는지, 점검이 실제 판정(VIOLATION)까지 가는지.
# 확인하지 않는 것: 진짜 모델이 SKILL.md를 읽고 이 순서대로 하는지, 진짜 모델이 낸 내용의 질. 대본은 판단하지 않는다.
#
# 사람이 하는 승인(연결 파일, 규칙)은 이 스크립트가 대신 누른다. 화면이 부르는 승인 API를 화면의 Origin을 붙여 부르고,
# 누가 눌렀는지에 이 스크립트라고 적는다. MCP로 이어진 쪽에는 승인하는 도구가 없고, Origin 없는 승인 요청은 서버가 거절한다(이것도 본다).
#
# 사용법: tools/e2e/plugin-commands/run.sh <서버 주소> <플러그인 폴더> <결과 폴더>
#   예)   tools/e2e/plugin-commands/run.sh http://127.0.0.1:8099 plugin/mergeguard /tmp/plugin-commands
# 필요: claude(Claude Code), node, curl, jq, git. 서버는 미리 켜 둔다.
#       예제 저장소는 https://github.com/mergeguard-lab/stockroom 주소로 받는다(git의 insteadOf로 lab/build-stockroom-lab.sh가 만든 사본을 받게 한다).
set -euo pipefail

if [ $# -ne 3 ]; then
  sed -n '2,19p' "$0" >&2
  exit 64
fi
URL="$1" OUT="$3"
PLUGIN="$(cd "$2" && pwd)"
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../../.." && pwd)"
PORT="${FAKE_MODEL_PORT:-18181}"
PROJECT=stockroom
A=feature/cancel-order B=feature/deferred-stock
MCP=mcp__plugin_mergeguard_mergeguard__

mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"
if [ -e "$OUT/calls.jsonl" ]; then
  echo "결과 폴더에 지난 기록이 있습니다: $OUT/calls.jsonl (빈 폴더를 주세요)" >&2
  exit 64
fi
TMP="$(mktemp -d)"
FAKE_PID=""
cleanup() {
  if [ -n "$FAKE_PID" ]; then kill "$FAKE_PID" 2>/dev/null || true; fi
  rm -rf "$TMP"
}
trap cleanup EXIT

jq() { command jq "$@" | tr -d '\r'; }
step() { echo "::group::$*" 2>/dev/null || true; echo "== $*"; }
done_() { echo "::endgroup::" 2>/dev/null || true; }
fail() { echo "::error::$*"; exit 1; }

# 화면처럼 부른다(이 서버의 Origin을 붙인다). 응답 본문은 $TMP/body, 상태 코드를 출력한다.
call() {
  local method="$1" path="$2" body="${3:-}"
  local args=(-s --noproxy 127.0.0.1,localhost -o "$TMP/body" -w '%{http_code}' -X "$method" -H "Origin: $URL")
  if [ -n "$body" ]; then
    printf '%s' "$body" > "$TMP/req"
    args+=(-H 'Content-Type: application/json' --data-binary "@$TMP/req")
  fi
  curl "${args[@]}" "$URL$path"
}
expect() {
  local want="$1"; shift
  local got
  got="$(call "$@")"
  [ "$got" = "$want" ] || { echo "응답: $(head -c 2000 "$TMP/body")"; fail "$1 $2 → $got (기대 $want)"; }
}
json() { jq -r "$1" "$TMP/body"; }
BY='{"decision":"adopted","by":"tools/e2e/plugin-commands/run.sh (사람 대신 누름)","note":"슬래시 명령 확인용"}'

# 슬래시 명령 하나를 Claude Code로 돌린다. 로그인하지 않은 빈 홈 폴더와 빈 작업 폴더를 쓴다.
# 실제 모델로 갈 길을 모두 막는다: 주소는 가짜 모델 서버, 키는 가짜 값, 다른 인증 값은 지운다.
slash() {
  local name="$1" prompt="$2"
  echo "> $prompt"
  mkdir -p "$TMP/home" "$TMP/work"
  (
    cd "$TMP/work"
    env -u ANTHROPIC_AUTH_TOKEN -u CLAUDE_CODE_OAUTH_TOKEN -u CLAUDE_CODE_USE_BEDROCK -u CLAUDE_CODE_USE_VERTEX \
      HOME="$TMP/home" USERPROFILE="$TMP/home" \
      ANTHROPIC_BASE_URL="http://127.0.0.1:$PORT" ANTHROPIC_API_KEY=not-a-real-key \
      NO_PROXY=127.0.0.1,localhost no_proxy=127.0.0.1,localhost \
      MERGEGUARD_URL="$URL" ENABLE_TOOL_SEARCH=false CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC=1 \
      timeout "${SLASH_TIMEOUT:-900}" claude -p "$prompt" --plugin-dir "$PLUGIN" --output-format json \
      > "$OUT/$name.out" 2> "$OUT/$name.err"
  ) || { tail -20 "$OUT/$name.err" "$OUT/$name.out"; fail "$prompt: Claude Code가 실패했습니다"; }
  grep -m1 '^{' "$OUT/$name.out" > "$OUT/$name.json" || fail "$prompt: 결과가 JSON이 아닙니다"
  [ "$(jq -r .is_error "$OUT/$name.json")" = false ] || fail "$prompt: 오류로 끝났습니다: $(jq -r .result "$OUT/$name.json")"
  # 명령에 적힌 도구는 묻지 않고 불려야 한다(사람이 없는 실행에서는 묻는 대신 거절된다)
  [ "$(jq -c .permission_denials "$OUT/$name.json")" = "[]" ] || fail "$prompt: 허락되지 않은 도구 호출: $(jq -c .permission_denials "$OUT/$name.json")"
  echo "----- Claude Code의 답 ($(jq -r .num_turns "$OUT/$name.json")턴) -----"
  jq -r .result "$OUT/$name.json"
  echo "-----------------------------------"
}
# 그 명령에서 모델(대본)이 부른 도구를 순서대로 한 줄로. 같은 도구를 잇달아 부른 것은 한 번으로 적는다.
called() { jq -r --arg s "$1" 'select(.scenario == $s) | .action.tool // empty' "$OUT/calls.jsonl" | uniq | tr '\n' ' ' | sed 's/ $//'; }
# 서버가 오류로 답한 도구 호출이 없어야 한다
no_tool_errors() {
  local bad
  bad="$(jq -c --arg s "$1" 'select(.scenario == $s and .previous.isError == true) | .previous' "$OUT/calls.jsonl")"
  [ -z "$bad" ] || fail "/mergeguard:$1: 서버가 거절한 도구 호출: $bad"
}

step "0. 준비"
claude --version
expect 200 GET /api/system
echo "MergeGuard $(json .version), 격리 $(json .isolation)"
expect 200 POST /api/projects/import "$(jq -cn --arg u "https://github.com/mergeguard-lab/$PROJECT" '{url:$u}')"
[ "$(json .id)" = "$PROJECT" ] || fail "불러온 프로젝트 ID가 $(json .id) 입니다"
STOCKROOM_ADAPTER="$ROOT/lab/stockroom-src/mergeguard/adapter.json" STOCKROOM_PROJECT="$PROJECT" \
  node "$HERE/fake-model.mjs" "$PORT" "$HERE/scenario-stockroom.mjs" "$OUT" > "$OUT/fake-model.log" 2>&1 &
FAKE_PID=$!
for _ in $(seq 1 30); do
  grep -q 'http://127.0.0.1' "$OUT/fake-model.log" 2>/dev/null && break
  sleep 1
done
kill -0 "$FAKE_PID" 2>/dev/null || { cat "$OUT/fake-model.log"; fail "가짜 모델 서버가 켜지지 않았습니다"; }
done_

step "1. /mergeguard:setup (불러온 프로젝트에 연결 파일 초안과 규칙 후보 내기)"
slash setup "/mergeguard:setup $PROJECT $A $B"
[ "$(called setup)" = "list_projects propose_adapter draft_rules" ] || fail "부른 도구가 다릅니다: $(called setup)"
no_tool_errors setup
jq -e 'select(.scenario == "setup" and .expanded != null) | .expanded | contains("내 프로젝트 연결")' "$OUT/calls.jsonl" > /dev/null || fail "명령이 펼쳐지지 않았습니다"
expect 200 GET "/api/projects/$PROJECT/adapter"
[ "$(json .adapterState.source)" = ai-draft ] || fail "연결 파일은 AI 초안(ai-draft)이어야 합니다: $(json .adapterState)"
[ "$(json .adapterState.draftedBy.tool)" = claude-code ] || fail "누가 냈는지가 claude-code여야 합니다: $(json .adapterState)"
expect 200 GET "/api/projects/$PROJECT/rules"
[ "$(json '[.rules[] | select(.draftedBy.inferred == true and .decision.status == "pending")] | length')" = 1 ] || fail "추정한 규칙 후보가 승인 전 상태로 하나 있어야 합니다"
echo "연결 파일: AI 초안, 규칙 후보: $(json '[.rules[].id] | join(",")') (승인 전)"
# AI 초안은 사람이 승인하기 전에는 점검에 쓰이지 않는다
code="$(call POST /api/runs "$(jq -c --arg p "$PROJECT" --arg a "$A" --arg b "$B" '{projectId:$p, a:$a, b:$b, source:"e2e:exampleInput", input:.exampleInput}' "$ROOT/lab/stockroom-src/mergeguard/adapter.json")")"
[ "$code" != 202 ] || fail "승인하지 않은 AI 초안으로 점검이 시작됐습니다"
echo "승인 전 점검 요청: $code $(json .error) (거절이어야 맞다)"
# 화면도 사람이 연 터미널도 아닌 곳(Origin과 승인용 값이 없는 요청)의 승인은 받지 않는다
code="$(curl -s --noproxy 127.0.0.1,localhost -o "$TMP/body" -w '%{http_code}' -X POST -H 'Content-Type: application/json' --data-binary "$BY" "$URL/api/projects/$PROJECT/adapter/decision")"
[ "$code" = 403 ] || fail "화면 밖에서 보낸 승인이 $code 입니다(기대 403)"
echo "화면 밖에서 보낸 승인: $code $(json .error) (거절이어야 맞다)"
expect 200 POST "/api/projects/$PROJECT/adapter/decision" "$BY"
expect 200 GET "/api/projects/$PROJECT/adapter"
[ "$(json .adapterState.source)" = ai-approved ] || fail "승인 뒤에는 ai-approved여야 합니다: $(json .adapterState)"
echo "사람 대신 이 스크립트가 연결 파일을 승인함"
expect 200 POST "/api/projects/$PROJECT/trial" "$(jq -cn --arg b "$A" '{branch:$b}')"
for _ in $(seq 1 120); do
  expect 200 GET "/api/projects/$PROJECT/trial"
  s="$(json .status)"
  [ "$s" = running ] || break
  sleep 10
done
[ "$s" = passed ] || { json '.output // ""'; fail "연결 시험 결과가 $s 입니다"; }
echo "연결 시험($A): 통과"
done_

step "2. /mergeguard:rules (요구사항 문장을 규칙 초안으로)"
slash rules "/mergeguard:rules $PROJECT 어떤 순서로 주문, 취소, 확정을 해도 상품 재고는 처음 입고한 수량보다 많아질 수 없다"
[ "$(called rules)" = "list_projects draft_rules" ] || fail "부른 도구가 다릅니다: $(called rules)"
no_tool_errors rules
expect 200 GET "/api/projects/$PROJECT/rules"
r="$(jq -c '.rules[] | select(.id == "STOCK_NOT_ABOVE_INITIAL")' "$TMP/body")"
[ "$(jq -r .decision.status <<<"$r")" = pending ] || fail "낸 규칙은 승인 전(pending)이어야 합니다: $r"
[ "$(jq -r .draftedBy.tool <<<"$r")" = claude-code ] || fail "누가 냈는지가 claude-code여야 합니다: $r"
echo "STOCK_NOT_ABOVE_INITIAL 검사 방법: $(jq -r .readable <<<"$r")"
expect 200 POST "/api/projects/$PROJECT/rules/STOCK_NOT_ABOVE_INITIAL/decision" "$BY"
echo "사람 대신 이 스크립트가 규칙을 승인함 (추정한 후보 ORDER_QTY_POSITIVE는 승인하지 않고 둔다)"
done_

step "3. /mergeguard:check (두 브랜치 분석, 입력 제안, 실제 점검, 원인 설명, 수정안)"
slash check "/mergeguard:check $A $B"
want="list_projects start_analysis read_file submit_analysis propose_inputs start_run get_run get_observation explain_result propose_fix"
[ "$(called check)" = "$want" ] || fail "부른 도구가 다릅니다: $(called check)"
no_tool_errors check
expect 200 GET "/api/runs?limit=1"
RID="$(json '.[0].runId')" AID="$(json '.[0].analysisId')"
[ "$(json '.[0].outcome')" = VIOLATION ] || fail "판정이 $(json '.[0].outcome') 입니다(기대 VIOLATION)"
[[ "$(json '.[0].source')" == claude-code:* ]] || fail "점검의 출처가 claude-code여야 합니다: $(json '.[0].source')"
expect 200 GET "/api/runs/$RID"
[ "$(json '[.violations[]?.rule] | unique | join(",")')" = STOCK_NOT_ABOVE_INITIAL ] || fail "어긴 규칙이 다릅니다: $(json '[.violations[]?.rule]')"
echo "점검 $RID: $(json .outcome), 어긴 규칙 $(json '[.violations[]?.rule] | unique | join(",")'), 격리 $(json .record.environment.isolation)"
expect 200 GET "/api/analyses/$AID"
[ "$(json .counts.total)" = 4 ] && [ "$(json .counts.pending)" = 4 ] || fail "제안 넷(입력 둘, 원인 설명, 수정안)이 모두 승인 전이어야 합니다: $(json -c .counts)"
echo "분석 $AID: 제안 $(json .counts.total)건 모두 사람이 정하기 전 상태"
grep -q '16' "$OUT/check.json" || fail "보고에 합친 버전의 재고 16이 없습니다"
done_

n="$(wc -l < "$OUT/calls.jsonl" | tr -d ' ')"
{
  echo "### 슬래시 명령 셋을 실제 Claude Code로 실행: 통과"
  echo
  echo "- Claude Code $(claude --version), 모델은 대본대로 답하는 가짜 서버(유료 호출 0건, 가짜 서버가 받은 요청 ${n}건)"
  echo "- /mergeguard:setup: $(called setup)"
  echo "- /mergeguard:rules: $(called rules)"
  echo "- /mergeguard:check: $(called check)"
  echo "- 실제 점검 $RID: VIOLATION (STOCK_NOT_ABOVE_INITIAL)"
  echo "- 진짜 모델이 SKILL.md대로 하는지와 낸 내용의 질은 이 확인에 들어 있지 않다"
} | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
