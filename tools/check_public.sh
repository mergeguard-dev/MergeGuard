#!/usr/bin/env bash
# 공개해도 되는 상태인지 확인한다. 추적 중인 파일에 개인 경로, 메일 주소, 비밀 값 모양의 글자가 있으면 실패한다.
# 사용: tools/check_public.sh   (저장소 어디서든)
set -u
cd "$(git rev-parse --show-toplevel)"
fail=0
check() { # 이름, 정규식, 허용할 줄 정규식
  local hits
  hits="$(git grep -nIE "$2" -- . ':!tools/check_public.sh' ':!web/package-lock.json' | grep -vE "$3" || true)"
  if [ -n "$hits" ]; then
    echo "[실패] $1: $(printf '%s\n' "$hits" | wc -l | tr -d ' ')곳"
    printf '%s\n' "$hits" | cut -c1-200 | head -20
    fail=1
  else
    echo "[통과] $1"
  fi
}
# 개인 PC 경로. 자리 표시용 이름(USER, someone, runner, user)만 허용한다.
check "개인 경로" '/(Users|home)/[A-Za-z0-9._<-]+' '/(Users/(USER|someone|Shared)|home/(user|runner|app))([^A-Za-z0-9._-]|$)|/Users/<|packaging/build-dist\.sh'
# 메일 주소. 예시용 도메인과 가린 주소만 허용한다.
check "메일 주소" '[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}' '@[A-Za-z0-9.-]*(example\.(com|org)|\.invalid|anthropic\.com|users\.noreply\.github\.com)|…@|git@github\.com|user:pw@github\.com'
# 비밀 값 모양
check "비밀 값" '(sk-ant-[A-Za-z0-9_-]{10,}|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|AKIA[0-9A-Z]{16}|-----BEGIN [A-Z ]*PRIVATE KEY|xox[baprs]-[A-Za-z0-9-]{10,}|AIza[0-9A-Za-z_-]{35})' '^$'
# 올리면 안 되는 파일
bad="$(git ls-files | grep -E '(^|/)(submission/|private-evaluation/|\.env($|\.)|node_modules/)|\.(hwpx|pptx|jar\.original)$' | grep -v '\.env\.example$' || true)"
if [ -n "$bad" ]; then echo "[실패] 올리면 안 되는 파일"; printf '%s\n' "$bad" | head -20; fail=1; else echo "[통과] 올리면 안 되는 파일"; fi
exit $fail
