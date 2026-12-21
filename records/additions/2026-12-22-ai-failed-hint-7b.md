# UX-AI-11 AI_FAILED 안내에 더 큰 무료 모델 고르기 더하기

## AI_LOG.md에 추가

### 2026-12-22 UX-AI-11 AI_FAILED 안내 후속 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — PR 30에서 "연결 화면에는 모델을 고르는 칸이 없다"고 적고 안내에서 모델 고르기를 뺐다. PR 31로 연결 화면에서 무료 모델(기본 1.5b, 더 큰 7b)을 고를 수 있게 되어 그 주석과 안내가 틀려졌다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 자동 준비, 시험 입력 제안, guides.json의 AI_FAILED 안내에 "연결 화면에서 더 큰 무료 모델(qwen2.5-coder:7b, 더 느림)을 고르거나"를 더했다. 모델 이름은 `LocalModel.BIG`에서 읽는다. 틀린 주석을 고치고 `RETRY`를 다른 상수들 곁(클래스 위쪽)으로 옮겼다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 글만 바뀌었다. 이 글을 그대로 비교하는 테스트는 없다. 맥 디스크가 모자라 로컬에서 돌리지 않고 CI로 본다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (AI_FAILED 안내 후속) / Claude Code

- 변경 파일 — `server/src/main/java/mergeguard/server/AiAssist.java`, `AutoSetup.java`, `server/src/main/resources/guides.json`.
- 한 것 — 안내에 더 큰 무료 모델 고르기를 더함.
