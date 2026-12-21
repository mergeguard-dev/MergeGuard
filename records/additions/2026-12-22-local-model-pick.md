# FEAT-AI-10 무료 모델 고르기

## AI_LOG.md에 추가

### 2026-12-22 FEAT-AI-10 연결 화면의 무료 모델 고르기 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — 무료 모델은 `qwen2.5-coder:1.5b` 하나였고, 바꾸려면 서버를 켤 때 환경 변수를 써야 했다. 작은 모델이 형식을 자주 틀려도 화면에서 고를 다른 모델이 없었다(AI 길 화면 검사 PR 27).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 연결 화면의 무료 모델에 "받을 모델" 선택을 두었다. 기본은 지금처럼 1.5b(약 1.0GB, Apache 2.0)이고, 고르면 `qwen2.5-coder:7b`(약 4.7GB, Apache 2.0)를 받는다. 7b에는 크고 느리다는 것을 적었다. 서버는 목록에 있는 모델만 받고(그 밖은 400 INVALID_REQUEST), 이 PC의 무료 모델끼리 바꿀 때는 지워지는 키가 없어 묻지 않는다. 디스크 공간 검사는 고른 모델의 크기로 한다. 통합 검토에 따라 실행기나 따로 설치한 Ollama가 이미 있을 때도, 없는 모델을 받기 전에 모델 폴더(직접 받은 실행기의 폴더, 아니면 ~/.ollama)의 남은 공간을 보고 모자라면 LOCAL_MODEL_NO_SPACE(필요한 GB와 남은 GB)로 막는다. 두 README에도 7b를 고를 수 있다고 적었다. 크기는 Ollama 라이브러리의 값, 라이선스는 모델 카드의 것이다. 3b는 비상업 연구용 라이선스라 넣지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `ConnectTest`(목록과 크기·라이선스, 이미 켜진 Ollama에 공간이 모자라면 7b를 409로 막고 받지 않음, 목록 밖 모델 거절, 7b 받기와 연결, 무료 모델끼리 바꾸기), `settings.test.tsx`(기본 선택, 느리다는 안내, 7b를 고르면 크기와 함께 받는다는 안내, 그 모델로 요청). 7b가 형식을 더 잘 지키는지는 아직 재지 못했다(CI에서는 5분 제한에 걸림, PR 28). 맥 디스크가 모자라 로컬에서 돌리지 않고 CI로 본다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (무료 모델 고르기) / Claude Code

- 변경 파일 — `server/src/main/java/mergeguard/server/LocalModel.java`, `ConnectController.java`, `ConnectTest.java`, `web/src/screens/SettingsScreen.tsx`, `web/src/api/*.ts`, `web/src/index.css`, `settings.test.tsx`, `docs/QUICKSTART.md`.
- 한 것 — 연결 화면에서 무료 모델 1.5b(기본)와 7b 가운데 고르기.
