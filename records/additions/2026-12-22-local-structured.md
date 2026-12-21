# FEAT-AI-08 이 PC의 모델에 자동 준비 답의 모양을 묶어 보내기

## AI_LOG.md에 추가

### 2026-12-22 FEAT-AI-08 무료 모델 structured outputs 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — 무료 모델(`qwen2.5-coder:1.5b`)로 자동 준비를 돌리면 매번 4번 다 "형식에 맞는 연결 파일을 쓰지 못했습니다"로 끝났다(auto-setup-live, AI 길 화면 검사 PR 27). 돌려보낸 이유를 보면 대부분 모양 문제였다. 연결 파일에 없는 필드(`whenChanged`, `type`, `files`), `adapter` 안에 들어간 `note`와 `rules`, `adapter`가 객체가 아님, `steps`·`observe`·`inputSchema` 빠짐. JSON이기만 하라는 요청(`json_object`)으로는 이것을 막지 못했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 자동 준비의 답 모양을 JSON Schema(`server/src/main/resources/ai/setup-answer.schema.json`)로 적었다. 이 PC의 모델(Ollama)에는 그것을 `response_format: json_schema`(strict)로 보내 모델이 그 모양 밖의 글자를 내지 못하게 묶는다. 스키마를 받지 못하는 옛 Ollama가 4xx를 주면 `json_object`로 한 번 더 묻는다. 다른 서비스에는 보내지 않는다. 값이 맞는지(파일 경로, 기능 이름 일치, 예시 입력이 스키마를 지키는지)는 지금처럼 형식 검사와 연결 시험이 보고, 틀리면 이유를 돌려줘 고치게 한다.
- 첫 측정(이 PR의 auto-setup-live, `qwen2.5-coder:1.5b`, 2026-12-22) — 모양 오류는 두 갈래 모두 사라졌다. 문맥 16384 갈래는 첫 초안이 형식 검사를 통과해 처음으로 연결 시험까지 갔다(두 브랜치 모두 시험 실패). 고쳐 달라는 두 번째 요청은 5분 안에 답이 오지 않아 끝났다. Ollama 기본 설정 갈래는 네 번 모두 같은 이유로 돌려보내졌다: 어느 단계도 저장하지 않는 `{saved.token}`을 쓰는 headers. 그래서 이 실수 하나는 사람 대신 고치게 했다(`AutoSetup.repair`: 저장하지 않는 값을 쓰는 머리글만 뺀다). 고친 뒤의 결과는 다음 측정에서 적는다.
- 두 번째 측정(머리글 고치기를 더한 뒤) — 문맥 16384 갈래는 처음으로 자동 준비가 끝났다(상태 done, 연결 파일 AI 초안, AI 호출 4번, 200초). 연결 시험은 두 브랜치 모두 실패했고 규칙 후보는 없었다. 중간에 `accept`에 404를 두 번 넣어 돌려보내졌다. 기본 설정 갈래는 첫 초안이 `readyPath`(앱 밖 주소), `headers.Content-Type`, `rowsAt`(필드 이름 꼴이 아님) 때문에 돌려보내졌고, 두 번째 요청이 5분 안에 답하지 않아 끝났다. 그래서 고칠 방법이 하나뿐인 실수를 더 고치게 했고(404와 4xx가 아닌 accept 코드, 실행기가 정하는 머리글, /로 시작하지 않는 readyPath, 필드 이름 꼴이 아닌 rowsAt, 그리고 연결 시험 출력에서 찾은 것: 기능의 whenText 주소 꼴(`/api/orders/{id}/cancel`)과 맞는데 feature를 빠뜨려 그 기능이 없는 브랜치에서 404가 난 단계에 그 기능 붙이기), 이 PC의 모델에는 답 길이 끝(`max_tokens` 6000)을 정해 같은 글자를 되풀이하다 시간을 다 쓰지 않게 했다.
- 세 번째 측정(모든 고치기를 더한 뒤, 커밋 92b7b12) — 문맥 16384 갈래: 상태 done, 연결 파일 AI 초안, AI 호출 4번, 360초. 형식 검사는 두 번째 요청부터 통과했고 연결 시험은 세 번 모두 실패했다(규칙 후보 없음). 기본 설정 갈래: 첫 초안이 observe 주소 형식 때문에 돌려보내졌고, 두 번째 요청이 5분 안에 답하지 않아 끝났다. 정리하면 이 PR 전에는 두 갈래 모두 형식 검사조차 넘지 못했고, 이 PR 뒤에는 문맥을 늘린 갈래가 자동 준비를 끝까지 마쳐 사람이 읽고 고칠 초안을 남긴다. 연결 시험까지 통과하는 초안은 아직 1.5b로 얻지 못했다. 기본 설정의 두 번째 요청이 늦는 것은 돌려보내는 글이 붙어 요청이 길어지기 때문으로 보이고, 확인하지 못했다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `AiClientSchemaTest`(가짜 서버): 이 PC의 모델에는 스키마를 묶어 보내고, 400이면 `json_object`로 한 번 더 묻고, 다른 서비스에는 보내지 않으며, 프롬프트의 보기 답이 그 스키마를 지키는지 본다. 실제 1.5b로 얼마나 나아지는지는 AI 길 화면 검사(PR 27)와 auto-setup-live로 재어 그대로 적는다. 맥 디스크가 모자라 로컬에서 돌리지 않고 CI로 본다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (무료 모델 structured outputs) / Claude Code

- 변경 파일 — `server/src/main/java/mergeguard/server/AiClient.java`, `AutoSetup.java`, `server/src/main/resources/ai/setup-answer.schema.json`, `AiClientSchemaTest.java`.
- 한 것 — 이 PC의 모델에 자동 준비 답의 JSON Schema를 묶어 보낸다.
