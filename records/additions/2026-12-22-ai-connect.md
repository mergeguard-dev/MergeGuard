# DEPLOY-12 연결 화면 개편 (PR 46)

이 파일의 세 절을 각각 records/AI_LOG.md, STATUS.md, records/DECISIONS.md의 끝에 붙인다.

## AI_LOG.md에 추가

### 2026-12-22 DEPLOY-12 연결 화면을 무료 모델 버튼 하나로 시작하게 바꿈 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 김수빈이 실제 윈도우 PC(v0.10.0, Claude Code와 Ollama 없음)에서 연결 화면을 보고 "지금 보면 ai 연결이 아니라 api키 요구네?"라고 했다. 화면은 서비스 고르기와 키 입력이 먼저 나왔고, 무료 모델은 서비스 목록에서 "이 PC에서 도는 모델"을 골라야 보였으며 Ollama를 따로 설치해 켜 두어야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, GitHub Actions(windows-latest, macos-latest).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — (1) `OllamaRuntime`(새 파일): Ollama 릴리스 v0.40.25의 압축 파일을 판과 sha256을 코드에 적어 둔 것만 받아, 해시가 같을 때만 작업 폴더의 `data/ollama`에 풀고 이 PC 안의 주소로만 듣게 켠다. 시스템에 설치하지 않는다. 윈도우 x64·arm64와 맥만 한다(리눅스 파일은 zstd 압축이라 JDK만으로 풀 수 없다). (2) `LocalModel`: Ollama가 없으면 실행기 받기, 켜기, 모델 받기, 연결을 누름 한 번으로 이어 간다. 상태 `installing`, `starting`과 `runtime` 정보, 디스크가 모자라면 받기 전에 `409 LOCAL_MODEL_NO_SPACE`. 직접 켠 실행기는 서버를 끌 때 끄고, 무료 모델로 연결돼 있으면 다음에 켤 때 다시 켠다. 설치본에서만 켜진다(`mergeguard.local-runtime: auto`, 기본은 off라 소스 폴더와 테스트에서는 내려받기가 시작되지 않는다). (3) `ClaudeCode`(새 파일)와 `GET /api/ai/claude-code`: `claude --version`만 불러 있는지 본다. (4) 화면: 무료 모델 쓰기, Claude Code로 쓰기, OpenRouter 계정으로 로그인 순으로 놓고 키 입력은 "고급: API 키로 직접 연결"로 접었다. (5) 안내 `LOCAL_MODEL_NO_SPACE` 추가(86개), README·QUICKSTART·INSTALL·API.md 수정. (6) `tools/check_local_runtime.py`와 `local-runtime` 워크플로(직접 실행 전용).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈). 기각한 것: 서버가 사용자의 Claude Code 로그인으로 `claude -p`를 불러 AI로 쓰는 방식. Anthropic 문서가 다른 개발자의 앱이 Claude 구독 로그인으로 요청을 보내는 것을 허용하지 않는다고 적고 있어 넣지 않았다(records/DECISIONS.md).
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 요구사항은 김수빈의 위 말. 결과 화면은 아직 김수빈이 보지 않았다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥에서 `./gradlew test -PlibsDir=libs-next` 139건 중 1건 실패(`GuidesTest`가 환경 변수 이름 `OLLAMA_HOST`를 오류 코드로 봄)를 고친 뒤 `GuidesTest`, `OllamaRuntimeTest` 8건, `ClaudeCodeTest` 3건, `ConnectTest` 14건 종료 0. 마지막 커밋에서 전체를 다시 돌려 140건 통과(건너뜀 1, 진짜 모델 검사). web `tsc -b` 깨끗, vitest 13파일 107건 통과. 화면은 임시 서버(18097)와 개발 서버로 띄워 브라우저에서 확인했다(받기 버튼은 누르지 않았다). 진짜 내려받기는 GitHub Actions에서 했다: 맥 45초에 연결되고 모델이 답함(실행 50838569131), 윈도우 137초에 연결되고 모델이 답함, 푼 실행기 2330MB(실행 50839534717). 확인하지 못한 것: 윈도우 arm64, 느린 회선에서의 긴 내려받기와 중간에 끊겼을 때, 회사 프록시 뒤, 실행기를 받은 뒤 서버를 껐다 켰을 때 진짜 Ollama가 다시 켜지는지(가짜 실행기 테스트로만 확인), 진짜 PC 화면에서 사람이 누른 경우. 마지막 푸시 뒤의 CI는 GitHub Actions 사용 한도에 걸려 돌지 않았다(맥 작업이 "spending limit" 사유로 시작되지 않음).
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (배포 12: 연결 화면을 무료 모델 버튼 하나로) / Claude Code(Fable 5.2, 김수빈의 말 "ai 연결이 아니라 api키 요구네?")

- 변경 파일 — `server/.../OllamaRuntime.java`·`ClaudeCode.java`(새 파일), `LocalModel.java`, `ConnectController.java`, `AppConfig.java`, `application-dist.yml`, `guides.json`, `server/API.md`, `web/src/screens/SettingsScreen.tsx`와 테스트, `web/src/api/*`, `web/src/index.css`, `tools/check_local_runtime.py`, `.github/workflows/local-runtime.yml`, README, QUICKSTART, INSTALL.
- 한 것 — 연결 화면 맨 위의 "무료 모델 설치하고 연결" 하나로 Ollama가 없는 PC에서도 실행기와 모델을 받아 연결한다(설치본의 윈도우와 맥). Claude Code는 있는지 보고 쓰는 순서나 설치 순서를 보여 준다. 키 입력은 "고급"으로 접었다. AI 없이 쓰는 경로는 그대로다.
- 확인 — 진짜 윈도우와 맥 러너에서 끝까지 되고 모델이 답했다(137초, 45초).
- 남은 것 — 리눅스는 Ollama를 직접 설치해야 한다. 윈도우는 1.8GB를 받는다(GPU용 파일이 함께 든 공식 압축 파일이 하나뿐이다). 김수빈의 실제 PC에서 확인이 남았다.

## DECISIONS.md에 추가

### 2026-12-22 Claude Code의 로그인을 서버가 대신 쓰지 않는다 (DEPLOY-12)

- 결정 — 연결 화면의 "Claude Code로 쓰기"는 이 PC에 Claude Code가 있는지 보고 쓰는 순서(플러그인을 넣어 열기, `/mergeguard:check`)나 설치·로그인 순서를 안내하는 데까지만 한다. 서버가 `claude -p`를 불러 사용자의 구독 로그인으로 AI 요청을 보내는 방식은 넣지 않는다.
- 이유 — Anthropic의 Claude Code 문서(https://code.claude.com/docs/en/legal-and-compliance, 2026-12-22 확인)가 다른 개발자가 자기 앱에 Claude.ai 로그인을 넣거나 구독 요금제의 자격 증명으로 요청을 보내는 것을 허용하지 않는다고 적고 있다. 사용자가 자기 Claude Code를 직접 쓰는 것은 막지 않는다. 이 PC에서 사용자의 `claude`를 부르는 도구가 여기에 해당하는지는 문서에 따로 적혀 있지 않아, 안전한 쪽으로 정했다.
- 대안 — 사용자의 Anthropic API 키로 연결하는 길은 "고급"에 그대로 있다. 키와 계정이 없는 사람은 무료 모델을 쓴다.
- 재검토가 필요한 조건 — Anthropic이 이런 쓰임을 허용한다고 밝히거나, 김수빈이 Anthropic에 문의해 답을 받았을 때.
- 상태 — 검토 대기(김수빈)

### 2026-12-22 무료 모델의 실행기는 공식 압축 파일을 받아 작업 폴더에 푼다 (DEPLOY-12)

- 결정 — Ollama가 없는 PC에서는 Ollama 공식 릴리스의 압축 파일(윈도우 zip, 맥 tgz)을 받아 작업 폴더의 `data/ollama`에 풀고 거기서 켠다. 받는 파일은 판과 sha256을 코드에 적어 고정한다.
- 이유 — 설치 프로그램을 돌리면 관리자 권한과 시스템 변경이 따르고 되돌리기 어렵다. 압축 파일은 폴더를 지우면 없어진다. 해시를 고정하면 받은 파일이 확인한 것과 같은지 알 수 있다.
- 대안 — (1) 설치 프로그램(OllamaSetup.exe 2GB)을 조용히 실행: 시스템을 바꾸므로 기각. (2) 더 가벼운 llama.cpp 서버와 GGUF 모델: 받는 양이 수십 MB로 줄지만 지금까지 확인한 무료 모델 경로(Ollama)를 새로 검증해야 해서 이번에는 하지 않았다. (3) 압축 파일에서 필요한 부분만 받기: 전체 해시 확인을 할 수 없어 기각.
- 재검토가 필요한 조건 — 윈도우의 1.8GB가 실제 사용자에게 부담이라는 말이 나올 때(그때는 대안 2). Ollama 새 판으로 올릴 때는 해시를 다시 적는다.
- 상태 — 검토 대기(김수빈)
