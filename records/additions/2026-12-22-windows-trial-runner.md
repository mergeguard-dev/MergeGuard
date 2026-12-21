# BUG-WIN-TRIAL 윈도우에서 화면의 연결 시험이 실행기를 띄우지 못하던 것

## AI_LOG.md에 추가

### 2026-12-22 BUG-WIN-TRIAL 연결 시험도 윈도우에서는 .bat 실행기를 부른다 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — 윈도우 CI에 AI 없이 화면으로 가는 길을 처음 돌리자(PR 15, 실행 50879130753) 연결 시험이 바로 실패했다. 메시지는 `Cannot run program "...\runner\bin\mergeguard-run": CreateProcess error=193, %1 is not a valid Win32 application`이었다. 점검 실행기(ProcessRunnerLauncher)는 윈도우에서 `.bat`을 부르게 돼 있었지만, 연결 시험(자동 준비와 화면의 "연결 시험")의 실행기 경로만 그 처리를 빠뜨려 확장자 없는 셸 스크립트를 띄우려 했다. 그래서 윈도우 사용자는 화면에서 연결 시험을 할 수 없었다(터미널의 `mergeguard try`는 정상).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `AppConfig`에 `runnerScript()`를 두어 점검과 연결 시험이 같은 경로(윈도우면 `.bat`)를 쓰게 했다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥 디스크가 모자라 로컬 빌드는 하지 않았다. 확인은 PR 15의 윈도우 화면 흐름 검사로 한다(이 PR을 합친 뒤).
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (윈도우 연결 시험) / Claude Code

- 변경 파일 — `AppConfig.java`.
- 한 것 — 윈도우에서 화면의 연결 시험이 실행기를 띄우지 못하던 것을 고쳤다.

## 덧붙임: 배치 파일 인자 검사 (통합 검토에서 나온 것, 같은 PR)

- 통합 담당 지적(BatBadBut): 윈도우에서 .bat을 띄우면 cmd.exe가 인자를 다시 읽어 `&`, `|`, `%`, `<`, `>`가 명령이 된다. 점검(RunService)과 `mergeguard try`는 브랜치 이름을 `ProjectRegistry.BRANCH`로 걸렀지만, 화면의 연결 시험(`AutoSetup.startTrial`)과 자동 준비의 브랜치 선택(`AutoSetup.start`)은 저장소에 있는 브랜치인지만 봤다. 그래서 불러온 저장소에 `a&calc` 같은 브랜치가 있으면, 이 PR로 연결 시험이 .bat을 부르게 된 뒤에는 그 이름으로 이 PC에서 명령이 돌 수 있었다.
- 고친 것:
  - 두 곳 모두 같은 형식 검사를 하고, 어긋나면 400 `INVALID_BRANCH`로 거절한다. 안내 화면(guides.json)도 더했다.
  - 이에 더해 실행기를 띄우는 세 곳(점검 `ProcessRunnerLauncher`, 연결 시험 `RunnerTrial`, `mergeguard try`)에서 `Install.batSafe`로 마지막 검사를 한다. 띄울 것이 .bat이나 .cmd이면, 인자에 `& | < > ^ % ! "`나 줄바꿈이 있을 때 띄우지 않는다. 브랜치뿐 아니라 저장소 경로, 입력 파일 경로 같은 다른 인자도 이것으로 막힌다.
  - 한계: 사용자 폴더 이름 자체에 이런 글자가 있는 윈도우 PC에서는 점검이 띄워지지 않고, 이유를 알리는 오류가 난다.
- 다른 곳도 확인했다. git, docker, tar, zstd, ollama는 .exe를 바로 띄우므로 cmd.exe를 거치지 않는다. `cmd.exe /c claude --version`은 인자가 고정돼 있다. 서버는 `mergeguard.cmd`를 띄우지 않는다.
- 테스트:
  - `AutoSetupTest`의 저장소에 `a&calc` 브랜치를 만들었다. 연결 시험과 자동 준비 모두 `INVALID_BRANCH`로 거절하고, 실행기는 한 번도 부르지 않는 것을 본다.
  - `InstallTest`는 `batSafe`가 위험한 글자 아홉 가지를 .bat과 .cmd 모두에서 거절하는지 본다. 한글과 띄어쓰기가 든 경로는 통과시키고, 배치 파일이 아니면 건드리지 않는 것도 본다.
