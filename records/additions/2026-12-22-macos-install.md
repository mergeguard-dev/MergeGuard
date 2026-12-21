# CI-MAC-01 맥에서 사용자가 하듯 설치부터 점검까지

## AI_LOG.md에 추가

### 2026-12-22 CI-MAC-01 macos 워크플로 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — 윈도우는 설치부터 점검까지 PR마다 CI가 돌린다(windows.yml). 맥은 무료 모델 설치 검사(local-runtime.yml, 직접 실행할 때만) 안에서 설치하고 켜 보는 것뿐이었다. 맥에서 설치한 묶음으로 실제 점검까지 가는 것은 아무도 돌리지 않았다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥. 실행은 GitHub Actions(macos-latest).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `.github/workflows/macos.yml`의 흐름은 다음과 같다. 리눅스에서 묶음을 만들고, 맥에서 `install.sh --from`으로 설치한다(setup-java 없음. 러너의 Java가 모자라면 JDK를 받는 길). 명령, 종료 코드, 라이선스 파일을 확인한다. 옵션 없이 켜면 Docker 없는 러너에서 약한 격리로 바꾸지 않는지 본다. `--mergeguard.isolation=process`로 켜서 화면과 예제를 확인한다. 이어서 AI 없이 화면으로 가는 길(`tools/e2e-noai.sh`, 프로세스 격리)과 터미널의 register, draft-rule, 승인용 값으로 승인, doctor, check를 돌린다. 둘 다 위반이어야 통과다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 이 PR의 CI 실행으로 본다(PR 본문에 적는다).
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (맥 설치 CI) / Claude Code

- 변경 파일 — `.github/workflows/macos.yml`.
- 한 것 — 맥에서 설치부터 점검까지 PR마다 돌린다.
- 남은 것 — CI가 찾은 문제 고치기.

## 덧붙임 (NOAI-04 후속, 같은 PR)

- 코디네이터 요청으로 noai-e2e의 spring-petclinic 연결 시험을 확인한 main 커밋(3be767b4d6eb)에 고정했다. `tools/e2e-noai.sh`는 `E2E_TRIAL_SHA`가 있으면 받은 저장소에 그 커밋을 가리키는 브랜치 `e2e-pinned`를 만들어 그 브랜치로 연결 시험을 한다.
- noai-e2e와 macos의 `actions/checkout`에 `persist-credentials: false`를 붙였다. 받은 뒤 토큰을 작업 폴더의 git 설정에 남기지 않는다.
