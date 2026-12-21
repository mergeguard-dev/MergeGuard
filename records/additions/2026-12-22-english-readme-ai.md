# 영어 README의 AI 연결 설명을 맞추기 (2026-12-22, DOCS-EN-02)

## STATUS.md에 추가

### 2026-12-22 (영어 README의 AI 연결, DOCS-EN-02) / Claude Code(Opus 5.5, 조율 담당 전달) / 기준: main `a5fc8cf`

- 변경 파일 — `README.md`의 "Where AI fits", `server/API.md` 한 줄.
- 바꾼 것 — PR 46, 56과 그 뒤 문서 변경으로 README.ko.md에는 들어갔지만 영어 README.md에는 빠져 있던 네 가지를 넣었다. 연결 화면의 순서(무료 모델 버튼, Claude Code 안내, OpenRouter, API 키는 고급에 접힘)와 MergeGuard가 Claude 로그인을 쓰지 않는다는 것, 내려받은 Ollama를 켜고 끄는 때와 `local-runtime=off`, 받다가 끊기면 이어 받기, zstd가 있는 리눅스. API.md의 `POST /api/ai/local/setup` 줄에 빠진 마침표 하나.
- 확인한 것 — 영어 문장을 README.ko.md의 해당 문단과 한 문장씩 대조했다. 코드 변경은 없다. `tools/check_public.sh`는 main에서 이미 실패한다(AiClientAnthropicTest.java의 시험용 가짜 키). 이 PR과 무관하다.
- 확인하지 못한 것 — 화면을 열어 버튼 이름을 다시 보지는 않았다. 버튼 이름은 README.ko.md에 적힌 한국어를 그대로 쓰고 영어 뜻을 괄호에 붙였다.

## AI_LOG.md에 추가

## 2026-12-22 DOCS-EN-02 영어 README의 AI 연결 설명 김수빈(요청)

- 해결하려던 문제 — 영어 README가 PR 46 전의 연결 화면을 설명하고 있었다.
- 도구 — Claude Code(Opus 5.5).
- 주요 프롬프트 — 조율 담당 전달: 영어 README.md에 빠진 네 가지를 README.ko.md에 맞춰 넣고 API.md의 마침표 하나를 고친다.
- AI가 쓴 것 — 영어 문단 전체. 한국어 문단을 옮기되 목록으로 나눴다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
