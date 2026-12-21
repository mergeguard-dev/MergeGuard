#!/usr/bin/env bash
# AI 없이 화면만으로 처음부터 점검까지 가는 길을, 화면이 부르는 API 그대로 끝까지 돌려 본다.
# 화면이 보내는 것처럼 모든 바꾸는 요청에 이 서버의 Origin을 붙인다.
#
#   1. GitHub 주소로 저장소를 받는다 (예제 저장소는 git의 insteadOf로 이 PC의 사본을 받는다)
#   2. 뼈대 연결 파일을 읽고, 뼈대 그대로는 저장이 거절되는지 본다
#   3. 사람이 쓴 연결 파일을 저장한다 (출처 human, 승인 없이 점검에 쓴다)
#   4. 한 브랜치로 연결 시험을 한다 (실제로 빌드해 띄우고 예시 입력을 보낸다)
#   5. 규칙 양식이 보내는 꼴 그대로 규칙 초안을 넣고, 화면에서 승인한다
#   6. 두 브랜치로 실제 점검을 하고 판정을 본다
#
# 사용법: tools/e2e-noai.sh <서버 주소> <GitHub 주소> <연결 파일> <규칙 파일> <시험 브랜치> <브랜치 A> <브랜치 B> <기대 판정>
#   규칙 파일은 [{"requirement": "...", "rule": {...}}] 꼴 (lab/*/mergeguard/rules.json).
#   브랜치 A를 비우면 4번까지만 한다(규칙과 점검을 하지 않음).
#   E2E_TRIAL_SHA를 주면 받은 저장소에 그 커밋을 가리키는 브랜치 e2e-pinned를 만들어 그 브랜치로 연결 시험을 한다(남의 저장소를 고정할 때).
# 필요: curl, jq, git. 서버는 미리 켜 둔다.
set -euo pipefail
# 윈도우의 jq는 줄 끝에 CR을 붙인다. 비교가 어긋나지 않게 뗀다(종료 코드는 pipefail로 jq의 것이 남는다).
jq() { command jq "$@" | tr -d '\r'; }

if [ $# -ne 8 ]; then
  sed -n '2,16p' "$0" >&2
  exit 64
fi
URL="$1" REPO="$2" ADAPTER="$3" RULES="$4" TRIAL="$5" A="$6" B="$7" WANT="$8"
ID="${REPO##*/}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

step() { echo "::group::$*" 2>/dev/null || true; echo "== $*"; }
done_() { echo "::endgroup::" 2>/dev/null || true; }
fail() { echo "::error::$*"; exit 1; }

# 화면처럼 부른다. 응답 본문은 $TMP/body, 상태 코드를 출력한다.
call() {
  local method="$1" path="$2" body="${3:-}"
  local args=(-s -o "$TMP/body" -w '%{http_code}' -X "$method" -H "Origin: $URL")
  # 본문은 파일로 넘긴다. 윈도우에서는 명령 인자의 한글이 시스템 코드 페이지를 거치며 ?로 깨진다.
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

step "1. 저장소 받기: $REPO"
expect 200 POST /api/projects/import "$(jq -cn --arg u "$REPO" '{url:$u}')"
ID="$(json .id)"
echo "id=$ID 연결 파일=$(json .adapter) 찾은 주소=$(json .endpoints)"
if [ -n "${E2E_TRIAL_SHA:-}" ]; then
  git -C "$(json .repoDir)" branch -f e2e-pinned "$E2E_TRIAL_SHA" || fail "받은 저장소에 커밋 $E2E_TRIAL_SHA 가 없습니다"
  TRIAL=e2e-pinned
  echo "연결 시험은 고정한 커밋 $E2E_TRIAL_SHA (브랜치 e2e-pinned)로 합니다"
fi
expect 200 GET "/api/projects/$ID"
echo "브랜치: $(json '.branches // [] | join(" ")')"
done_

step "2. 뼈대 연결 파일"
expect 200 GET "/api/projects/$ID/adapter"
echo "출처: $(json .adapterState.source)"
if [ "$(json .adapterState.source)" = skeleton ] && [ "$(json .text)" != null ]; then
  json .text > "$TMP/skeleton.json"
  expect 400 POST "/api/projects/$ID/adapter" "$(jq -c '{adapter:.}' "$TMP/skeleton.json")"
  [ "$(json .error)" = INVALID_ADAPTER ] || fail "뼈대 저장은 INVALID_ADAPTER여야 합니다"
  echo "뼈대 그대로는 거절: $(json '.details | join(" / ")')"
else
  echo "뼈대가 없어 뼈대 거절은 건너뜁니다"
fi
# 다른 사이트와 Origin 없는 요청은 사람의 파일로 저장할 수 없다
code="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' --data-binary "$(jq -c '{adapter:.}' "$ADAPTER")" "$URL/api/projects/$ID/adapter")"
[ "$code" = 403 ] || fail "Origin 없는 저장이 $code 입니다(기대 403)"
done_

step "3. 사람이 쓴 연결 파일 저장"
expect 200 POST "/api/projects/$ID/adapter" "$(jq -c '{adapter:.}' "$ADAPTER")"
[ "$(json .adapterState.source)" = human ] || fail "저장하면 출처가 human이어야 합니다: $(json .adapterState)"
echo "출처 human, 점검 항목: $(json '[.checks[]? | "\(.name)=\(.ok)"] | join(" ")')"
done_

step "4. 연결 시험: $TRIAL"
expect 200 POST "/api/projects/$ID/trial" "$(jq -cn --arg b "$TRIAL" '{branch:$b}')"
for _ in $(seq 1 120); do
  expect 200 GET "/api/projects/$ID/trial"
  s="$(json .status)"
  [ "$s" = running ] || break
  sleep 10
done
echo "----- 연결 시험 출력 -----"; json '.output // ""'; echo "-------------------------"
[ "$s" = passed ] || fail "연결 시험 결과가 $s 입니다"
done_

if [ -z "$A" ]; then
  echo "규칙과 점검은 건너뜁니다(브랜치 A가 비어 있음)"
  exit 0
fi

step "5. 규칙 양식으로 초안 넣고 승인"
TABLES="$(jq -c '[.observe[].name]' "$ADAPTER")"
n=0
while read -r entry; do
  n=$((n + 1))
  # 화면의 양식은 표를 연결 파일의 observe에서 고르고, 제목은 지켜야 할 것 문장(200자까지)이다
  table="$(jq -r '.rule.table' <<<"$entry")"
  jq -e --arg t "$table" 'index($t) != null' <<<"$TABLES" >/dev/null || fail "양식에서 고를 수 없는 표: $table"
  body="$(jq -c '{requirement, rule: (.rule + {title: (.requirement[0:200])})}' <<<"$entry")"
  expect 200 POST "/api/projects/$ID/rules" "$body"
  rid="$(jq -r '.rule.id' <<<"$entry")"
  r="$(jq -c --arg id "$rid" '.rules[] | select(.id == $id)' "$TMP/body")"
  [ "$(jq -r .decision.status <<<"$r")" = pending ] || fail "넣은 규칙은 pending이어야 합니다: $r"
  [ "$(jq -r .draftedBy.tool <<<"$r")" = screen ] || fail "출처가 screen이어야 합니다: $r"
  echo "$rid 검사 방법: $(jq -r .readable <<<"$r")"
  expect 200 POST "/api/projects/$ID/rules/$rid/decision" '{"decision":"adopted","by":"e2e"}'
done < <(jq -c '.[]' "$RULES")
expect 200 GET "/api/projects/$ID/rules"
[ "$(json '[.rules[] | select(.decision.status == "adopted")] | length')" = "$n" ] || fail "승인한 규칙 수가 맞지 않습니다"
[ "$(json .ruleVersion)" != null ] || fail "승인 뒤에는 ruleVersion이 있어야 합니다"
done_

step "6. 점검: $A + $B"
expect 202 POST /api/runs "$(jq -c --arg p "$ID" --arg a "$A" --arg b "$B" '{projectId:$p, a:$a, b:$b, source:"e2e:exampleInput", input:.exampleInput}' "$ADAPTER")"
RID="$(json .runId)"
echo "runId=$RID"
for _ in $(seq 1 180); do
  expect 200 GET "/api/runs/$RID"
  s="$(json .status)"
  [ "$s" = done ] || [ "$s" = failed ] && break
  sleep 10
done
cp "$TMP/body" "${E2E_RUN_JSON:-/dev/null}" 2>/dev/null || true
echo "status=$s outcome=$(json .outcome) 위반=$(json '[.violations[]?.rule] | unique | join(",")') 이유=$(json '.reasons // [] | join(",")')"
[ "$s" = done ] || fail "점검이 끝나지 않았습니다: $(json .error)"
[ "$(json .outcome)" = "$WANT" ] || fail "판정이 $(json .outcome) 입니다(기대 $WANT)"
done_
echo "AI 없이 처음부터 점검까지 통과"
