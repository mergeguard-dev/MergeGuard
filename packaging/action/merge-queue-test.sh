#!/usr/bin/env bash
# action.yml 의 "Pick the branches to check"와 "Prepare the branches" 단계를 꺼내, 만든 이벤트와 저장소로 돌려 본다.
# 병합 큐(merge_group)에서 두 브랜치를 맞게 고르는지, PR에서 규칙을 읽을 대상 브랜치가 branch-b와 따로 정해지는지 본다.
# 필요한 것: bash, git, jq, ruby(YAML 읽기)
#   packaging/action/merge-queue-test.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "${TMP:?}"' EXIT
FAILED=0
fail() { echo "실패: $*"; FAILED=1; }

step() { # step <이름> > 스크립트: action.yml 에서 그 단계의 run 본문을 꺼낸다
  ruby -ryaml -e 's = YAML.load_file(ARGV[0])["runs"]["steps"].find { |x| x["name"] == ARGV[1] } or abort("no step: #{ARGV[1]}"); print s["run"]' \
    "$ROOT/action.yml" "$1"
}
step "Pick the branches to check" > "$TMP/refs.sh"
step "Prepare the branches" > "$TMP/prepare.sh"
grep -q '\${{' "$TMP/refs.sh" "$TMP/prepare.sh" && fail "run 본문에 식(\${{ }})이 있으면 이 시험으로 돌릴 수 없음"

g() { git -c user.name=t -c user.email=t@example.invalid -c init.defaultBranch=main "$@"; }
output() { sed -n "s/^$1=//p" "$2" | tail -1; }

# 원격 저장소: main 에 두 커밋, PR 브랜치 feat 에 한 커밋
g init -q "$TMP/src"
cd "$TMP/src"
echo a > a.txt && g add a.txt && g commit -q -m a
g switch -q -c feat && echo f > f.txt && g add f.txt && g commit -q -m f
FEAT="$(git rev-parse HEAD)"
g switch -q main && echo b > b.txt && g add b.txt && g commit -q -m b
MAIN="$(git rev-parse HEAD)"
g switch -q -c other && echo o > o.txt && g add o.txt && g commit -q -m o && g switch -q main
# merge 방식의 큐: base_sha(main) 에 PR 을 merge 커밋으로 합친다
g switch -q -c q-merge && g merge -q --no-ff feat -m "Merge pull request #7"
QMERGE="$(git rev-parse HEAD)"
# squash 방식의 큐: 부모가 하나인 커밋
g switch -q -c q-squash main && g merge -q --squash feat >/dev/null 2>&1 && g commit -q -m "squash #7"
QSQUASH="$(git rev-parse HEAD)"
g init -q --bare "$TMP/origin.git"
git push -q "$TMP/origin.git" main feat other \
  "q-merge:refs/heads/gh-readonly-queue/main/pr-7-$FEAT" "q-squash:refs/heads/gh-readonly-queue/main/pr-8-$FEAT" \
  "feat:refs/pull/7/head" "feat:refs/pull/8/head"

run_case() { # run_case <이름> <이벤트 이름> <이벤트 JSON> <체크아웃할 커밋> [A] [B]
  local name="$1" ev="$2" json="$3" at="$4"
  local d="$TMP/$name"; mkdir -p "$d"
  git clone -q "$TMP/origin.git" "$d/repo"
  git -C "$d/repo" checkout -q --detach "$at"
  git -C "$d/repo" for-each-ref --format='%(refname:short)' refs/heads | xargs -n1 git -C "$d/repo" branch -q -D 2>/dev/null || true
  printf '%s' "$json" > "$d/event.json"; : > "$d/out"
  ( cd "$d" && A="${5:-}" B="${6:-}" GITHUB_EVENT_NAME="$ev" GITHUB_EVENT_PATH="$d/event.json" GITHUB_OUTPUT="$d/out" \
      GITHUB_REPOSITORY=o/r GITHUB_BASE_REF="${BASE_REF:-}" GITHUB_HEAD_REF="${HEAD_REF:-}" bash "$d/refs.sh" ) > "$d/log" 2>&1 \
    || { echo "== $name (refs)"; cat "$d/log"; return 1; }
  ( cd "$d/repo" && REFS="$(output a "$d/out") $(output b "$d/out")" BASE="$(output base "$d/out")" PR="$(output pr "$d/out")" \
      MQ_PR="$(output mq-pr "$d/out")" MQ_BASE_SHA="$(output mq-base-sha "$d/out")" MQ_HEAD_SHA="$(output mq-head-sha "$d/out")" \
      bash "$TMP/prepare.sh" ) >> "$d/log" 2>&1 \
    || { echo "== $name (prepare)"; cat "$d/log"; return 1; }
}
# refs.sh 는 각 경우의 폴더에서 부른다
for c in mq-merge mq-squash pr-other no-base bad-head target; do mkdir -p "$TMP/$c"; cp "$TMP/refs.sh" "$TMP/$c/refs.sh"; done

# 1. merge 방식의 큐: A 는 PR 의 커밋(두 번째 부모), B 는 앞에 줄 선 것까지 합친 대상 브랜치(base_sha)
J="$(jq -n --arg b "$MAIN" --arg h "$QMERGE" --arg r "refs/heads/gh-readonly-queue/main/pr-7-$FEAT" \
  '{action:"checks_requested", merge_group:{head_sha:$h, head_ref:$r, base_sha:$b, base_ref:"refs/heads/main"}}')"
if run_case mq-merge merge_group "$J" "$QMERGE"; then
  O="$TMP/mq-merge/out"; R="$TMP/mq-merge/repo"
  [ "$(output a "$O")" = pr-7 ] || fail "merge 큐: a=$(output a "$O")"
  [ "$(output b "$O")" = queue-ahead-7 ] || fail "merge 큐: b=$(output b "$O")"
  [ "$(output base "$O")" = main ] || fail "merge 큐: base=$(output base "$O")"
  [ "$(output pr "$O")" = "" ] || fail "merge 큐: pr 이 비어 있어야 함(댓글을 달지 않음)"
  [ "$(git -C "$R" rev-parse pr-7)" = "$FEAT" ] || fail "merge 큐: pr-7 이 PR 의 커밋이 아님"
  [ "$(git -C "$R" rev-parse queue-ahead-7)" = "$MAIN" ] || fail "merge 큐: queue-ahead-7 이 base_sha 가 아님"
  git -C "$R" show-ref --verify --quiet refs/heads/main || fail "merge 큐: 규칙을 읽을 main 로컬 브랜치가 없음"
else fail "merge 큐: 단계가 실패함"; fi

# 2. squash 방식의 큐: 부모가 하나라 PR 의 커밋을 refs/pull/<번호>/head 에서 받는다
J="$(jq -n --arg b "$MAIN" --arg h "$QSQUASH" --arg r "refs/heads/gh-readonly-queue/main/pr-8-$FEAT" \
  '{merge_group:{head_sha:$h, head_ref:$r, base_sha:$b, base_ref:"refs/heads/main"}}')"
if run_case mq-squash merge_group "$J" "$QSQUASH"; then
  R="$TMP/mq-squash/repo"
  [ "$(git -C "$R" rev-parse pr-8)" = "$FEAT" ] || fail "squash 큐: pr-8 이 PR 의 커밋이 아님"
  [ "$(git -C "$R" rev-parse queue-ahead-8)" = "$MAIN" ] || fail "squash 큐: queue-ahead-8 이 base_sha 가 아님"
else fail "squash 큐: 단계가 실패함"; fi

# 3. 큐 브랜치 이름을 읽지 못하면 멈춘다
J="$(jq -n --arg b "$MAIN" --arg h "$QMERGE" '{merge_group:{head_sha:$h, head_ref:"refs/heads/something", base_sha:$b, base_ref:"refs/heads/main"}}')"
if run_case bad-head merge_group "$J" "$QMERGE" >/dev/null 2>&1; then fail "큐 브랜치 이름이 이상한데 멈추지 않음"
else grep -q 'Set branch-a and branch-b' "$TMP/bad-head/log" || fail "큐 브랜치 이름 오류 안내가 없음"; fi

# 4. PR 에서 branch-b 에 다른 열린 PR 의 브랜치를 주면, 규칙을 읽을 대상 브랜치는 그대로 main 이다
J='{"pull_request":{"number":9,"head":{"repo":{"full_name":"o/r"}}}}'
if BASE_REF=main HEAD_REF=feat run_case pr-other pull_request "$J" "$FEAT" "" other; then
  O="$TMP/pr-other/out"
  [ "$(output a "$O")" = feat ] || fail "다른 PR: a=$(output a "$O")"
  [ "$(output b "$O")" = other ] || fail "다른 PR: b=$(output b "$O")"
  [ "$(output base "$O")" = main ] || fail "다른 PR: base 가 main 이 아님: $(output base "$O")"
  git -C "$TMP/pr-other/repo" show-ref --verify --quiet refs/heads/main || fail "다른 PR: main 로컬 브랜치가 없음"
else fail "다른 PR: 단계가 실패함"; fi

# 4-1. 브랜치를 직접 적었고 대상 브랜치가 이 저장소에 없어도(다른 폴더를 점검할 때) 멈추지 않는다
if ! BASE_REF=release-x HEAD_REF=feat run_case no-base pull_request "$J" "$FEAT" feat other; then fail "대상 브랜치가 없을 때 멈춤"; fi

# 5. pull_request_target 은 여전히 받지 않는다
if run_case target pull_request_target '{}' "$MAIN" >/dev/null 2>&1; then fail "pull_request_target 을 받음"
else grep -q 'does not run on pull_request_target' "$TMP/target/log" || fail "pull_request_target 안내가 없음"; fi

[ "$FAILED" = 0 ] && echo "merge-queue-test: 모두 통과" || exit 1
