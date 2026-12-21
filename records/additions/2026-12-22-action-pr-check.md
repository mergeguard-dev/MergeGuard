# GitHub Action을 PR에서 바로 쓰게 (2026-12-22, ACTION-02)

기능 PR이 STATUS.md와 records/AI_LOG.md를 직접 고치면 다른 PR과 충돌해서 여기에 따로 적는다.

## STATUS.md에 추가

### 2026-12-22 (GitHub Action을 PR에서 바로 쓰게, ACTION-02) / Claude Code(Fable 5.2, 김수빈의 말 "너가 나 자는동안 ... 계속 개발 진행해", 조율 담당 전달) / 기준: main `d57e3c2`

- 변경 파일 — `action.yml`(릴리스 묶음 설치, PR의 브랜치 자동 선택, 대상 브랜치의 규칙 파일 사용, PR 요약 댓글, 입력 `rules-from` `comment` `language` `label` `version` `token`, 출력 `run-id` `summary-file` `installed-from`), `packaging/action/summary.sh`와 시험 `summary-test.sh`, `testdata/`(예약 예제 실행 기록에서 요약에 쓰는 값만 남긴 것), `.github/workflows/action-selftest.yml`, `docs/GITHUB-ACTION.md`, `README.md`.
- 실행 명령과 결과 — 맥에서 `packaging/action/summary-test.sh` 통과, `tools/check_public.sh` 통과. GitHub Actions(PR 48): 요약 만들기 시험 통과, 예제 저장소 점검 source와 release 모두 `VIOLATION`(release는 v0.10.0 묶음을 받아 설치), PR에서 쓰는 경로 통과(브랜치를 적지 않고 `feature/repo-action-pr-check` + `main` 점검, PR 브랜치의 느슨한 규칙 대신 main의 규칙으로 `VIOLATION`, 요약 댓글 1개. 15:56 UTC에 달린 댓글이 16:02 UTC 재실행에서 고쳐졌다). 실행 50838650574(수동), 50840305728(PR).
- 처음 실패한 것 — PR에서 쓰는 경로의 첫 실행(50839439333)은 `TEXT_CONFLICT`였다. 시험용 두 브랜치가 규칙 파일을 따로 더해 Git 충돌이 났다. Action의 잘못이 아니라 시험 준비의 잘못이어서 브랜치 만드는 순서를 고쳤다.
- 남은 문제와 미실행 검증 — 다른 저장소에서 `uses: mergeguard-dev/MergeGuard@...`로 불러 쓰는 것과 포크에서 온 PR은 확인하지 못했다. 예제 저장소를 조직에 새로 만드는 것과 이 저장소의 Action을 조직 안에 여는 설정 변경은 하지 않았다(김수빈의 답이 필요하다고 봤다). 맥에는 `~/Development/mg-example-stockroom`에 올리지 않은 예제 저장소가 있다.
- 남은 문제 — 16:00 UTC부터 `windows` 워크플로의 윈도우 job이 시작되지 않는다. GitHub이 남긴 사유는 결제 실패 또는 사용 한도다. 이 PR과 무관하게 다른 브랜치에서도 같다. 리눅스 job은 돌았다.
- 사람이 확인할 판단 — 예제 저장소를 만들지, Actions 사용 한도를 어떻게 할지, PR에서 대상 브랜치의 규칙을 쓰는 기본값이 맞는지.
- 다음 세션의 첫 작업 하나 — 김수빈의 답이 오면 예제 저장소를 올려 다른 저장소의 PR에서 Action을 돌려 본다.
- 검토에서 고친 것 — `pull_request_target`에서는 돌지 않고 바로 실패하게 했다(쓰기 토큰과 비밀 값이 있는 채로 PR의 코드를 실행하게 되므로). Action이 쓰는 `actions/setup-java`, `actions/setup-node`를 커밋 ID로 고정했다. 문서가 "@main이면 소스에서 빌드"라고 했던 것을 실제 동작(VERSION의 릴리스 v0.10.0 묶음을 받음)에 맞췄다. 브랜치 정하는 단계의 스크립트를 꺼내 pull_request, 포크 PR, pull_request_target, 수동 실행(브랜치 없음, 있음) 다섯 경우를 맥에서 돌려 봤다. 이 수정들은 CI가 멈춘 뒤라 GitHub Actions에서는 돌지 않았다.
- 정해진 것 — PR에서 대상 브랜치의 규칙 파일을 기본으로 쓰는 것은 그대로 둔다(조율 담당이 정함, 김수빈의 결정은 아님).
- CI — 16:00 UTC쯤부터 이 저장소의 모든 job이 "recent account payments have failed or your spending limit needs to be increased" 사유로 시작되지 않는다. `1272e10`까지는 윈도우 검사 외 전부 통과했고, 그 뒤 커밋은 맥에서만 확인했다.

## AI_LOG.md에 추가

## 2026-12-22 ACTION-02 GitHub Action을 PR에서 바로 쓰게 김수빈(요청)

- 해결하려던 문제와 기존 동작 — Action은 쓸 때마다 소스에서 빌드했고, 브랜치를 워크플로에 적어야 했고, 결과가 실행 요약에만 있었다. PR이 규칙 파일을 바꾸면 바뀐 규칙으로 점검됐다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 김수빈 맥의 별도 복제본, GitHub Actions.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "너가 나 자는동안 계속 다 확인하면서 생각해보고 계속 개발 진행해 ... 진짜 이건 허락 받아야 할거 같으면 따로 빼두고 아침 9시쯤에 물어봐". 조율 담당 전달: 배포 계획 3단계, 릴리스 묶음을 받아 설치하고 PR의 두 브랜치와 합친 결과로 점검해 위반이면 실패하고 PR에 요약을 남긴다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 제안하고 반영한 것: 릴리스 묶음 설치와 소스 빌드로 물러서기, PR 브랜치 자동 선택, 요약 댓글, 자체 시험의 PR 경로. 전달받은 일에 없던 것을 AI가 더한 것: PR에서 대상 브랜치의 규칙 파일을 쓰는 기본값(`rules-from`), `language`, `label`.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈).
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 없음. 김수빈은 자는 중이었다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 자체 시험의 PR 경로가 `TEXT_CONFLICT`로 실패했다. 요약에 충돌한 파일이 `mergeguard/rules.json`으로 나와 시험용 브랜치 두 개가 같은 파일을 따로 더한 것을 알았다. 규칙이 든 커밋을 PR 브랜치가 받아 온 뒤 고치게 바꿔 해결했다. 예제 저장소를 조직에 만들려던 것은 권한 확인 단계에서 막혀 하지 않았다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md ACTION-02에 적었다.
- 평가 스냅샷에 미치는 영향 — 없음. backend, runner, inputgen, server, web을 바꾸지 않았다.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 48, GitHub Actions 50838650574, 50839439333(실패), 50840305728.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
