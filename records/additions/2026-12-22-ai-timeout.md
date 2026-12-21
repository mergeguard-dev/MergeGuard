# FEAT-AI-07 AI 요청을 기다리는 시간을 늘릴 수 있게

## AI_LOG.md에 추가

### 2026-12-22 FEAT-AI-07 AI 요청 대기 시간 설정 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — AI 요청 하나를 기다리는 시간이 코드에 5분으로 박혀 있었다. AI 길 화면 검사(PR 27)에서 그래픽 카드 없는 리눅스 러너로 `qwen2.5-coder:7b`를 돌리니 첫 요청부터 5분을 넘겨 자동 준비가 "5분 안에 답이 오지 않아"로 끝났다. 큰 무료 모델을 쓰려는 사람도 같은 곳에서 막힌다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `mergeguard.ai-timeout`(환경 변수 `MERGEGUARD_AI_TIMEOUT`, 기본 5m) 설정을 더했다. 이 PC의 모델이 늦을 때 나오는 오류 글에 시간을 늘리는 방법을 적었다. QUICKSTART의 무료 모델 문단에도 적었다. 통합 검토에 따라 단위 없는 값(Spring이 밀리초로 읽음), 1초 미만, 2시간 초과, 읽을 수 없는 값은 서버를 켤 때 설정 이름과 예시를 들어 거절한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `AiClientTimeoutTest`에 오류 글이 설정 이름을 알려 주는지, 5m·20m·90s·2h는 받고 0·-1m·20·abc·0s·500ms·3h·빈 값은 거절하는지 더했다. 맥 디스크가 모자라 로컬에서 돌리지 않고 CI로 본다.
- 평가 스냅샷에 미치는 영향 — 없음. 기본값은 그대로 5분이다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (AI 요청 대기 시간) / Claude Code

- 변경 파일 — `server/src/main/java/mergeguard/server/AppConfig.java`, `AiClient.java`, `AiClientTimeoutTest.java`, `docs/QUICKSTART.md`.
- 한 것 — `mergeguard.ai-timeout` 설정.
