# DEPLOY-14 무료 모델 실행기 끄기 (PR 46 후속)

## AI_LOG.md에 추가

### 2026-12-22 DEPLOY-14 연결 해제 때 직접 켠 Ollama를 끄고, 자동 실행을 끄는 법을 적음 김수빈(요청)

- 해결하려던 문제와 기존 동작 — PR 46에서 설치본이 Ollama를 받아 켜게 했는데, 켜진 실행기는 서버를 끌 때만 꺼졌다. 화면에서 "연결 해제"를 누르거나 다른 AI로 바꿔도 모델을 메모리에 올린 채 남아 있었다. 자동으로 받고 켜는 것을 끄는 법도 문서에 없었다(조율 담당 전달).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `LocalModel.released()`를 더해 `DELETE /api/ai`와 `local`이 아닌 서비스로의 `PUT /api/ai` 뒤에 부른다. 이 서버가 직접 켠 실행기만 끄고, 받거나 켜는 중이면 그대로 둔다. 연결이 지워졌으므로 다음에 켤 때도 다시 켜지지 않는다. README, `packaging/INSTALL.md`, `server/API.md`에 "연결 해제", `--mergeguard.local-runtime=off`, `MERGEGUARD_LOCAL_RUNTIME=off`를 적었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew test --no-daemon -PlibsDir=libs-next` 종료 0, 141건 통과(건너뜀 1). 새 테스트 `OllamaRuntimeTest.연결을_끊으면_직접_켠_실행기를_끈다`(가짜 실행기). 확인하지 못한 것: 진짜 Ollama를 윈도우와 맥에서 끄는 것(CI 한도), 환경 변수로 끈 설치본을 실제로 켜 보는 것.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (배포 14: 무료 모델 실행기 끄기) / Claude Code(조율 담당 전달)

- 변경 파일 — `server/src/main/java/mergeguard/server/LocalModel.java`, `ConnectController.java`, `OllamaRuntimeTest.java`, `server/API.md`, `README.md`, `packaging/INSTALL.md`.
- 한 것 — 연결 해제나 다른 AI로 바꾸면 MergeGuard가 켠 Ollama가 바로 꺼진다. 자동 실행을 끄는 옵션과 환경 변수를 문서에 적었다.
- 남은 것 — 진짜 Ollama로 끄는 확인.
