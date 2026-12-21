# CI-PIN-01 워크플로의 액션을 커밋으로 고정하고 checkout이 토큰을 남기지 않게

## AI_LOG.md에 추가

### 2026-12-22 CI-PIN-01 액션 커밋 고정 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — 워크플로 대부분이 `actions/checkout@v4`처럼 태그로 액션을 불렀다. 태그는 옮겨질 수 있다. 또 checkout은 받은 뒤 GitHub 토큰을 작업 폴더의 git 설정에 남겼다(noai-e2e, macos 제외).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `.github/workflows/`의 모든 `uses:`를 그 태그가 지금 가리키는 커밋으로 바꾸고 `# v4`처럼 태그를 주석으로 남겼다. 커밋은 `gh api repos/<액션>/commits/<태그>`로 확인했고, 이미 고정돼 있던 setup-java, setup-node 값과 같았다. 모든 checkout에 `persist-credentials: false`를 붙였다. 워크플로에서 git push를 하는 곳은 action-selftest의 러너 안 로컬 저장소뿐이라 토큰이 필요 없다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 모든 워크플로 YAML을 ruby로 읽어 문법을 확인했다. 동작은 이 PR의 CI로 본다. 수동 워크플로(local-runtime, local-model, auto-setup-live)와 release, pages는 PR에서 돌지 않아 합친 뒤에 확인된다. 액션을 올릴 때는 새 태그의 커밋으로 바꾼다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (액션 커밋 고정) / Claude Code

- 변경 파일 — `.github/workflows/*.yml`.
- 한 것 — 모든 액션을 커밋 SHA로 고정했고, 모든 checkout에 persist-credentials: false를 붙였다.
