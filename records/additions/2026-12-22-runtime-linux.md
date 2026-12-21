# DEPLOY-16 리눅스에서도 무료 모델 실행기를 받기 (PR 46 후속)

## AI_LOG.md에 추가

### 2026-12-22 DEPLOY-16 zstd가 있는 리눅스에서 Ollama 실행기를 직접 받아 켜기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — PR 46의 "무료 모델 설치하고 연결"은 윈도우와 맥에서만 실행기를 받았다. 리눅스용 Ollama 릴리스 파일은 zstd 압축(`.tar.zst`)이라 JDK만으로는 못 풀어서, 리눅스 사용자는 Ollama를 따로 설치해야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥(Homebrew zstd).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `OllamaRuntime`에 리눅스 amd64·arm64 파일(v0.40.25, GitHub 릴리스의 digest로 sha256 고정)을 더했다. PATH에 `zstd`가 있을 때만 `supported()`가 참이고, `zstd -dcq 파일 | tar -xf - -C 대상`을 JDK의 `ProcessBuilder.startPipeline`으로 돌려 풀린 tar를 디스크에 한 번 더 쓰지 않는다. zstd가 없으면 전처럼 Ollama 설치를 안내하고, 안내 `LOCAL_MODEL_NOT_RUNNING`의 리눅스 단계에 zstd 설치를 더했다. README, QUICKSTART, API.md 문장을 고쳤다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew test --no-daemon -PlibsDir=libs-next` 종료 0, 145건 통과(건너뜀 1). 새 테스트: 리눅스 파일 고르기, 맥의 zstd로 만든 `.tar.zst`를 풀어 `bin/ollama`와 `lib/ollama`가 생기는지, zstd 형식이 아니면 실패로 알리는지(zstd가 없는 PC에서는 건너뜀). 확인하지 못한 것: 진짜 리눅스 PC에서 1.8GB를 받아 켜는 것(CI 한도), GNU tar에서의 동작(맥은 bsdtar).
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (배포 16: 리눅스 무료 모델 실행기) / Claude Code(PR 46 후속, 스스로 찾은 빈틈)

- 변경 파일 — `server/src/main/java/mergeguard/server/OllamaRuntime.java`, `OllamaRuntimeTest.java`, `server/src/main/resources/guides.json`, `server/API.md`, `README.md`, `docs/QUICKSTART.md`.
- 한 것 — zstd가 있는 리눅스에서도 버튼 하나로 실행기를 받아 켠다.
- 남은 것 — 진짜 리눅스 PC에서의 확인.
