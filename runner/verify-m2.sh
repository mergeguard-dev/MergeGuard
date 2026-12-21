#!/usr/bin/env bash
# M2 검증: 실제 네 버전 실행으로 아래 여덟 경우를 차례로 돌리고 출력을 그대로 남긴다.
# 사용법 (MergeGuard 폴더에서): runner/verify-m2.sh <실험 저장소> [docker|process]
set -uo pipefail
LAB="${1:?실험 저장소 경로}"
ISO="${2:-docker}"
RUN="runner/build/install/mergeguard-run/bin/mergeguard-run"
last_id() { ls -1 runs | sort | tail -1; }
step() { echo; echo "=== $* ==="; }
go() { echo "\$ $RUN $*"; "$RUN" "$@" 2>&1 | grep -v '^Picked up'; echo "exit=${PIPESTATUS[0]}"; }

step "1. 겹치는 구독: 자동 병합 성공 + MERGED에서만 위반"
go run --repo "$LAB" --a feature/department --b feature/keyword --input examples/notice-overlap.json --isolation "$ISO"
FIRST="$(last_id)"

step "2. 같은 조건 재실행: 같은 버전·관측·판정"
go replay "$FIRST"

step "3. 수정본 재검증: 원래 실행 $FIRST 에 연결"
go run --repo "$LAB" --a feature/department --b feature/keyword --fixed fix/dedupe-recipients --parent "$FIRST" --input "runs/$FIRST/input.json" --isolation "$ISO"

step "4. 겹치지 않는 구독: 같은 코드, 위반 없음"
go run --repo "$LAB" --a feature/department --b feature/keyword --input examples/notice-disjoint.json --isolation "$ISO"

step "5. 작은 다른 입력: 숫자가 입력을 따라가는지"
go run --repo "$LAB" --a feature/department --b feature/keyword --input lab/inputs/notice-small.json --isolation "$ISO"

step "6. 같은 줄을 고친 두 브랜치: TEXT_CONFLICT (실행하지 않음)"
go run --repo "$LAB" --a demo/department-audit --b demo/keyword-strip --input examples/notice-overlap.json --isolation "$ISO"

step "7. 컴파일되지 않는 브랜치: INCONCLUSIVE (PASS로 처리하지 않음)"
go run --repo "$LAB" --a feature/department --b demo/keyword-broken --input examples/notice-overlap.json --isolation "$ISO"

step "8. A와 B를 바꿔 고른 경우: 켜진 기능이 실행 규격과 달라 INCONCLUSIVE"
go run --repo "$LAB" --a feature/keyword --b feature/department --input lab/inputs/notice-small.json --isolation "$ISO"

step "원본 실험 저장소 상태"
git -C "$LAB" status --short --branch
git -C "$LAB" worktree list
