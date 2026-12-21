# FEAT-AI-13 무료 모델 초안이 연결 시험을 통과하게

## AI_LOG.md에 추가

### 2026-12-22 FEAT-AI-13 연결 시험 실패 원인 고치기 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — PR 29 뒤 무료 모델(qwen2.5-coder:1.5b)이 자동 준비를 끝내 초안을 남기지만 연결 시험은 통과하지 못했다. auto-setup-live의 올린 파일(setup-state.json, adapter.json)에서 실제 원인을 읽었다(run 50913509185).
  - 기본 설정 갈래: 두 브랜치 모두 `IllegalArgumentException: Illegal character in path ... /api/orders/{id}/cancel`. 초안의 readyPath와 관측 주소에 `{id}`가 있었다. 단계 주소만 입력으로 채우고 관측·준비 주소는 그대로 보내는데, 형식 검사는 이 자리표시를 받아 주었다(검사의 구멍).
  - 문맥 16384 갈래: 형식 검사에서 `save.orderId: 저장할 값`(`$.id`처럼 JSONPath로 씀)과 지어낸 feature 이름(`GET`)으로 세 번 돌려보내졌다.
  - 그리고 연결 시험이 실패하면 출력 4000자 남짓(대부분 Spring 시작 그림과 INFO 줄)을 그대로 돌려보내, 다음 요청이 길어져 5분 안에 답이 오지 않았다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역
  - 형식 검사(`Adapter`): 관측, readyPath, resetPath, featuresPath 주소에 자리표시가 있으면 거절한다. 실행할 때 깨질 것을 미리 알려 돌려보낸다.
  - 자동으로 고치기(`AutoSetup.repair`, 고친 것은 serverRepairs로 승인 화면에 보인다): JSONPath 꼴 save 값과 rowsAt을 필드 이름 꼴로 고친다. 자리표시가 있는 readyPath를 빼고, 자리표시가 있는 관측 주소는 다른 관측 주소가 남을 때 뺀다. features에 없는 기능을 가리키는 feature를 뺀다.
  - 연결 시험 출력은 요약과 앱 로그의 오류·경고 줄만 AI에게 돌려준다(`trialFeedback`).
  - 프롬프트에 "관측 주소와 readyPath는 그대로 보낸다. 자리표시를 쓰지 않는다"를 더했다.
  - auto-setup-live: 직접 실행할 때 갈래마다 몇 번 돌릴지(1, 3, 5) 고를 수 있게 하고, 시험마다 "결과:" 줄을 결과에 적는다.
- 1차 측정(커밋 b703126, 직접 실행 n=3 + PR 실행 n=1, 갈래마다 4번) — 문맥 16384의 한 번(3번째)만 자동 준비를 끝내 초안을 남겼고, 연결 시험은 `POST /api/orders/L1/place 응답 404`로 실패했다(예시 답의 도서관 주소를 베낌). 나머지 일곱 번은 실패했다. 다섯 번은 5분 대기에 걸렸다. 한 번은 `SchemaException`으로 자동 준비가 통째로 멈췄다(모델이 쓴 inputSchema가 JSON Schema로 읽히지 않을 때 예외가 처리되지 않던 버그). 그래서 두 가지를 더 고쳤다. 망가진 inputSchema를 형식 오류로 돌려주게 했고(`CustomProjects.check`), 이 PC 모델의 답 길이 끝을 6000에서 3000으로 줄였다.
- 2차 측정(커밋 3bc9696, 같은 방식으로 갈래마다 4번) — 5분 대기에 걸린 경우가 없어졌다. 기본 설정의 한 번(2번째)이 자동 준비를 끝냈고, 연결 시험은 `GET /api/orders/1 응답 404`로 실패했다. 나머지 일곱 번은 실패했다. 기본 설정의 세 번은 "답이 JSON이 아님"으로 첫 실패에서 바로 끝났다(답 길이 끝에서 끊긴 것으로 보임). 문맥 16384의 네 번은 형식 검사를 네 번 다 넘지 못했다. 대부분 예시 답의 도서관 입력(loans, returns)을 베껴 입력 스키마와 예시 입력이 어긋난 경우였다. 망가진 inputSchema는 이제 형식 오류로 돌려보내진다(`Schema at #/properties/bookId must be object or boolean`). 그래서 다시 두 가지를 고쳤다. 끊긴 JSON 답은 바로 끝내지 않고 온전한 답을 다시 요청하게 했고, /를 빠뜨린 주소(`api/orders`)에는 /를 붙이게 했다.
- 3차 측정(커밋 a5c1a0e 무렵, 직접 실행 n=3) — 기본 설정의 한 번(3번째)이 자동 준비를 끝냈고, 연결 시험은 `관측 /api/orders/1 응답 404`로 실패했다(자리표시 대신 1을 박음). 규칙 후보 2개는 필수 필드가 빠져 거절됐다. 나머지 다섯 번 가운데 네 번은 형식 검사를 네 번 다 넘지 못했다. 한 번은 Ollama가 `token repeat limit reached`(같은 글자 되풀이)로 500을 돌려줘 바로 끝났다. 끊긴 JSON 답을 다시 묻는 것은 두 번 일어났다. 그래서 되풀이로 끊긴 답(`AiClient.Repeated`)도 끊긴 JSON처럼 다시 묻게 했다.
- 정리(지금까지) — 연결 시험을 통과한 초안과 규칙 후보는 아직 한 번도 얻지 못했다. 1.5b는 예시 답의 다른 서비스(도서관)를 자주 베끼고, 매번 다른 곳에서 틀린다. 서버 쪽 구멍(자리표시 주소, 처리되지 않은 예외, 끊긴 답에서 끝남)은 막았지만, 남은 실패는 대부분 모델의 이해력 문제로 보인다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `AdapterTest`(자리표시 거절), `AiClientSchemaTest`(고치기 규칙마다 목록 글, 시험 출력 줄이기). 맥 디스크가 모자라 로컬에서 돌리지 않고 CI로 본다. 측정 결과는 아래에 적는다.
- 평가 스냅샷에 미치는 영향 — 없음. 형식 검사가 더 엄해졌지만 저장소의 예제 연결 파일 가운데 그런 주소를 쓰는 것은 없었다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (무료 모델 연결 시험) / Claude Code

- 변경 파일 — `backend/src/main/java/mergeguard/custom/Adapter.java`, `server/src/main/java/mergeguard/server/AutoSetup.java`, `.github/workflows/auto-setup-live.yml`, `.github/scripts/auto_setup_live.py`, 테스트 둘.
- 한 것 — 연결 시험 실패 원인을 형식 검사, 자동 고치기, 짧은 되돌림으로 줄임.
