#!/usr/bin/env bash
# 예약 도메인 검증: 실제 네 버전 실행으로 아래 경우를 차례로 돌리고 출력을 그대로 남긴다.
# 사용법 (MergeGuard 폴더에서): runner/verify-booking.sh <booking-lab 저장소> [docker|process]
set -uo pipefail
LAB="${1:?실험 저장소 경로}"
ISO="${2:-docker}"
RUN="runner/build/install/mergeguard-run/bin/mergeguard-run"
last_id() { ls -1 runs | sort | tail -1; }
step() { echo; echo "=== $* ==="; }
go() { echo "\$ $RUN $*"; "$RUN" "$@" 2>&1 | grep -v '^Picked up'; echo "exit=${PIPESTATUS[0]}"; }

step "1. 10:00 시작 신규 예약 (연장 → 접수): 자동 병합 성공 + MERGED에서만 겹침"
go run --repo "$LAB" --a feature/extend --b feature/book --input examples/booking-overlap.json --isolation "$ISO"
FIRST="$(last_id)"

step "2. 같은 조건 재실행: 같은 버전·관측·판정"
go replay "$FIRST"

step "3. 수정본 재검증: 원래 실행 $FIRST 에 연결"
go run --repo "$LAB" --a feature/extend --b feature/book --fixed fix/book-checks-db --parent "$FIRST" --input "runs/$FIRST/input.json" --isolation "$ISO"

step "4. 10:10 시작 신규 예약 (맞닿음): 같은 코드, 위반 없음"
go run --repo "$LAB" --a feature/extend --b feature/book --input examples/booking-boundary.json --isolation "$ISO"

step "5. 순서 반전 (접수 → 연장): 먼저 확정한 신규 예약 유지, 연장 거절"
go run --repo "$LAB" --a feature/extend --b feature/book --input lab/inputs/booking-overlap-reversed.json --isolation "$ISO"

step "6. 정상 대조 브랜치 (접수 때 DB 조회): 같은 입력, 자동 병합, 위반 없음"
go run --repo "$LAB" --a feature/extend --b feature/book-db-check --input examples/booking-overlap.json --isolation "$ISO"

step "7. A와 B를 바꿔 고른 경우: 켜진 기능이 실행 규격과 달라 INCONCLUSIVE"
go run --repo "$LAB" --a feature/book --b feature/extend --input examples/booking-boundary.json --isolation "$ISO"

step "원본 실험 저장소 상태"
git -C "$LAB" status --short --branch
git -C "$LAB" worktree list
