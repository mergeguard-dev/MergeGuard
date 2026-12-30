#!/usr/bin/env bash
# 같은 대상 브랜치의 다른 열린 PR 브랜치 목록을 만든다. open-prs/action.yml 이 부른다.
# 받는 값: GITHUB_EVENT_NAME, GITHUB_EVENT_PATH, GITHUB_REPOSITORY, GITHUB_BASE_REF, GITHUB_OUTPUT, LIMIT, DRAFTS
# 내는 값(GITHUB_OUTPUT): branches(JSON 배열), count, skipped-forks
#
# 안전: 같은 저장소의 브랜치에서 온 PR만 넣는다. 포크에서 온 PR은 이 저장소에 쓰기 권한이 없는 사람의 코드다.
# 같은 저장소의 PR에서 도는 job은 쓰기 토큰과 비밀 값을 가질 수 있으므로, 거기서 포크의 코드를 빌드하고 실행하지 않는다.
set -euo pipefail

out() { printf '%s\n' "$@" >> "$GITHUB_OUTPUT"; }

if [ "${GITHUB_EVENT_NAME:-}" != pull_request ]; then
  echo "::notice::Open pull requests are listed only on pull_request (this is ${GITHUB_EVENT_NAME:-unknown}). The list is empty"
  out "branches=[]" "count=0" "skipped-forks=0"
  exit 0
fi

LIMIT="${LIMIT:-5}"
case "$LIMIT" in ''|*[!0-9]*) echo "::error::limit must be a number from 1 to 20: $LIMIT"; exit 1 ;; esac
if [ "$LIMIT" -lt 1 ] || [ "$LIMIT" -gt 20 ]; then echo "::error::limit must be a number from 1 to 20: $LIMIT"; exit 1; fi

PR="$(jq -r '.pull_request.number' "$GITHUB_EVENT_PATH")"
BASE="$GITHUB_BASE_REF"

if ! JSON="$(gh api -X GET "repos/$GITHUB_REPOSITORY/pulls" -f state=open -f base="$BASE" \
    -f sort=updated -f direction=desc -F per_page=100 2>&1)"; then
  echo "$JSON"
  echo "::error::Could not list open pull requests. Give this job 'permissions: pull-requests: read'"
  exit 1
fi

# 브랜치 이름은 matrix 값과 job 이름에 그대로 쓰이므로, 흔한 글자만으로 된 이름만 받는다
RESULT="$(printf '%s' "$JSON" | jq -c --argjson pr "$PR" --arg repo "$GITHUB_REPOSITORY" --arg base "$BASE" \
  --argjson drafts "$([ "${DRAFTS:-false}" = true ] && echo true || echo false)" --argjson limit "$LIMIT" '
  [ .[] | select(.number != $pr) | select($drafts or (.draft | not)) ] as $open
  | ($open | map(select((.head.repo.full_name // "") == $repo
                        and .head.ref != $base
                        and (.head.ref | test("^[A-Za-z0-9][A-Za-z0-9._/-]{0,199}$"))))) as $same
  | { branches: ($same | .[:$limit] | map(.head.ref)),
      forks: ($open | map(select((.head.repo.full_name // "") != $repo)) | length),
      more: (($same | length) - $limit) }')"

BRANCHES="$(printf '%s' "$RESULT" | jq -c '.branches')"
COUNT="$(printf '%s' "$RESULT" | jq '.branches | length')"
FORKS="$(printf '%s' "$RESULT" | jq '.forks')"
MORE="$(printf '%s' "$RESULT" | jq '.more')"

echo "Other open pull requests on $BASE to check against: $(printf '%s' "$BRANCHES" | jq -r 'if length == 0 then "none" else join(", ") end')"
[ "$FORKS" -eq 0 ] || echo "::notice::Left out $FORKS open pull request(s) from forks. Their code is not built or run in this job"
[ "$MORE" -le 0 ] || echo "::notice::Left out $MORE more open pull request(s) on $BASE. Raise limit (up to 20) to check more"
out "branches=$BRANCHES" "count=$COUNT" "skipped-forks=$FORKS"
