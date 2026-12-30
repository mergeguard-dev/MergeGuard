#!/usr/bin/env bash
# open-prs.sh 가 열린 PR 목록에서 같은 저장소의 브랜치만, 이 PR 을 빼고, 최근 것부터 고르는지 본다.
# gh 는 가짜로 바꿔 저장해 둔 응답을 낸다. 필요한 것: bash, jq
#   packaging/action/open-prs-test.sh
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "${TMP:?}"' EXIT
FAILED=0
fail() { echo "실패: $*"; FAILED=1; }
output() { sed -n "s/^$1=//p" "$2" | tail -1; }

mkdir "$TMP/bin"
cat > "$TMP/bin/gh" <<'EOF'
#!/usr/bin/env bash
echo "$*" >> "$GH_ARGS"
[ -z "${GH_FAIL:-}" ] || { echo "HTTP 403: Resource not accessible by integration" >&2; exit 1; }
cat "$GH_REPLY"
EOF
chmod +x "$TMP/bin/gh"

# API 는 최근에 고친 것부터 준다. 9 는 이 PR, 5 는 포크, 4 는 초안, 3 은 이상한 이름, 2 는 포크가 지워진 PR
cat > "$TMP/reply.json" <<'EOF'
[
 {"number":9,"draft":false,"head":{"ref":"feature/me","repo":{"full_name":"o/r"}}},
 {"number":8,"draft":false,"head":{"ref":"feature/pay","repo":{"full_name":"o/r"}}},
 {"number":5,"draft":false,"head":{"ref":"main","repo":{"full_name":"someone/r"}}},
 {"number":4,"draft":true,"head":{"ref":"wip/stock","repo":{"full_name":"o/r"}}},
 {"number":3,"draft":false,"head":{"ref":"bad name;rm","repo":{"full_name":"o/r"}}},
 {"number":2,"draft":false,"head":{"ref":"x","repo":null}},
 {"number":1,"draft":false,"head":{"ref":"fix/cancel","repo":{"full_name":"o/r"}}}
]
EOF
echo '{"pull_request":{"number":9}}' > "$TMP/event.json"

run() { # run <이름> [변수=값...]
  local name="$1"; shift
  : > "$TMP/$name.out"; : > "$TMP/$name.args"
  env PATH="$TMP/bin:$PATH" GH_REPLY="$TMP/reply.json" GH_ARGS="$TMP/$name.args" GITHUB_EVENT_NAME=pull_request \
    GITHUB_EVENT_PATH="$TMP/event.json" GITHUB_REPOSITORY=o/r GITHUB_BASE_REF=main GITHUB_OUTPUT="$TMP/$name.out" "$@" \
    bash "$HERE/open-prs.sh" > "$TMP/$name.log" 2>&1
}

run basic || fail "기본: 실패함 $(cat "$TMP/basic.log")"
[ "$(output branches "$TMP/basic.out")" = '["feature/pay","fix/cancel"]' ] || fail "기본: branches=$(output branches "$TMP/basic.out")"
[ "$(output count "$TMP/basic.out")" = 2 ] || fail "기본: count"
[ "$(output skipped-forks "$TMP/basic.out")" = 2 ] || fail "기본: skipped-forks=$(output skipped-forks "$TMP/basic.out")"
grep -q 'from forks' "$TMP/basic.log" || fail "기본: 포크를 뺐다는 안내가 없음"
grep -q 'base=main' "$TMP/basic.args" || fail "기본: 대상 브랜치로 거르지 않음"
grep -q 'state=open' "$TMP/basic.args" || fail "기본: 열린 PR 만 묻지 않음"

run drafts DRAFTS=true LIMIT=2 || fail "초안 포함: 실패함"
[ "$(output branches "$TMP/drafts.out")" = '["feature/pay","wip/stock"]' ] || fail "초안 포함: branches=$(output branches "$TMP/drafts.out")"
grep -q 'Raise limit' "$TMP/drafts.log" || fail "초안 포함: 더 있다는 안내가 없음"

if run badlimit LIMIT=50; then fail "limit 50 을 받음"; fi
if run badlimit2 LIMIT=abc; then fail "limit abc 를 받음"; fi

if run denied GH_FAIL=1; then fail "목록을 못 읽었는데 성공함"
else grep -q 'pull-requests: read' "$TMP/denied.log" || fail "권한 안내가 없음"; fi

run push GITHUB_EVENT_NAME=push || fail "push: 실패함"
[ "$(output branches "$TMP/push.out")" = '[]' ] || fail "push: 목록이 비어 있지 않음"
[ ! -s "$TMP/push.args" ] || fail "push: gh 를 불렀음"

[ "$FAILED" = 0 ] && echo "open-prs-test: 모두 통과" || exit 1
