# 2026-12-22 Claude API로 화면 끝까지 돌리는 검사 (screen-e2e-claude)

## 무엇을 했나
- 서버를 켤 때 환경 변수 `MERGEGUARD_AI_API_KEY`(와 `MERGEGUARD_AI_PROVIDER`, `MERGEGUARD_AI_MODEL`)로 AI를 연결할 수 있게 했다. 화면에서 연결한 것이 먼저다.
- 키 모양으로 서비스를 고른다. Anthropic 키(sk-ant-)면 Claude, OpenAI 키(sk-, sk-proj-)면 GPT. 연결 화면의 키 칸도 같은 규칙으로 서비스를 골라 주고 무엇을 골랐는지 보여 주며, 서비스를 손으로 고르면 그대로 둔다. 서버는 MERGEGUARD_AI_PROVIDER로 덮어쓴다.
- OpenAI의 기본 모델을 가장 싼 `gpt-5-nano`(1M 토큰당 입력 $0.05, 출력 $0.40, OpenAI 모델 페이지 2026-12-22 확인)로 정했다. OpenAI에는 자동 준비 답의 모양(JSON Schema)을 strict 없이 보내고, 받지 않으면(400) JSON으로만 다시 묻는다. strict는 모든 필드가 required여야 해서 이 스키마를 받지 않는다.
- Claude와 OpenAI 답 하나의 길이 끝을 `mergeguard.ai-max-tokens`(기본 16000)로 정할 수 있게 했고, 요청마다 쓴 토큰 수만 서버 로그에 남긴다(키와 내용은 남기지 않는다).
- `screen-e2e-claude` 워크플로를 더했다. 저장소 시크릿 `AI_API_KEY`를 서버를 켜는 단계에만 넘기고, 화면 스크립트(e2e-screen-ai.mjs, `E2E_AI=env`)로 자동 준비, 초안 승인, 규칙 승인, 점검까지 간다.
- `.env.example`과 README에 변수를 적었다.

## 비용을 막은 방법
- 밤마다 한 번(04:00 KST)과 직접 실행할 때만 돈다. PR에서는 돌지 않고, `pull_request_target`도 쓰지 않는다. 갈라 간 저장소에서는 돌지 않는다.
- 기본 모델은 키 서비스의 가장 싼 모델이다. Claude 키면 `claude-haiku-5-5`(1M 토큰당 입력 $0.10, 출력 $0.50), OpenAI 키면 `gpt-5-nano`. 직접 실행할 때 다른 모델을 고를 수 있다.
- 예제 저장소 하나(stockroom), 자동 준비의 AI 호출은 4번까지, 답 하나는 16000 토큰까지.
- 어림(추정, 아직 측정 전): Haiku로 한 번 도는 데 상한이 약 $0.04(4번 × (입력 약 2만 + 출력 1.6만 토큰)), gpt-5-nano는 약 $0.03. 실제로는 그보다 적을 것이다. 첫 실행의 작업 요약에 실제 토큰 수와 어림 비용이 찍힌다.

## 키를 지키는 방법
- 키는 서버 켜기 단계의 env에만 있다. 스크립트, 스크린숏, 올려 둔 파일, 요약에는 들어가지 않는다. GitHub도 로그에서 시크릿 값을 가린다.
- 화면에는 "환경 변수로 연결돼 있습니다"만 보이고 키는 보이지 않는다(`view()`에 키를 넣지 않는다는 것을 AiSettingsEnvTest가 확인).
- 시크릿이 없으면 첫 단계에서 알림만 남기고 나머지를 건너뛴다.
