# DEPLOY-13 설치 묶음에서 Anthropic SDK를 빼고 직접 호출 (점검 쪽 제안)

## AI_LOG.md에 추가

### 2026-12-22 DEPLOY-13 Anthropic 호출을 JDK HTTP로 바꾸고 SDK 의존성 제거 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 설치 묶음 82MB 가운데 56MB가 server jar에 든 `anthropic-java-core 3.24.0`이었다(점검 쪽 확인). 이 SDK는 `AiClient`가 글 하나를 보내고 답을 받는 데에만 썼다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `AiClient.anthropic`을 JDK `HttpClient`로 `/v1/messages`를 직접 부르게 바꿨다(`x-api-key`, `anthropic-version: 2023-06-01`). 지키게 한 동작: 대체 응답을 받는 모델에는 `anthropic-beta: server-side-fallback-2026-07-01`과 `fallbacks: "default"`를 보내고 400이면 그 설정 없이 한 번 더, 거절(`stop_reason: refusal`) 안내, 401·429·그 밖의 상태 안내, 오류 글에서 키 지우기, 한도(429)·서버 오류(5xx)·끊긴 연결은 두 번까지 다시 보내기(SDK 기본값과 같음). `server/build.gradle.kts`에서 `com.anthropic:anthropic-java`를 뺐다. 새 테스트 `AiClientAnthropicTest` 7건(가짜 서버).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥에서 `./gradlew test -PlibsDir=libs-next` 종료 0, 136건 통과(건너뜀 1, 진짜 모델 검사), 새 `AiClientAnthropicTest` 7건 포함. `bootJar` 결과 server jar가 88,470,890바이트(main)에서 21,844,286바이트로 줄었다. jar 안에 kotlin, okhttp, okio, anthropic 파일이 남지 않은 것을 확인했다. `java packaging/ThirdPartyNotices.java`가 종료 0으로 표시 없는 jar 없이 끝났다. 확인하지 못한 것: 진짜 Anthropic API 호출(유료라 하지 않았다), 윈도우에서의 설치 묶음 전체 빌드(CI 한도).
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음. 평가에서 AI를 부른 경로와는 다른 코드다(서버의 연결 기능).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (배포 13: 설치 묶음에서 Anthropic SDK 제거) / Claude Code(Fable 5.2, 점검 쪽 제안을 조율 담당이 전달)

- 변경 파일 — `server/src/main/java/mergeguard/server/AiClient.java`, `server/build.gradle.kts`, `packaging/ThirdPartyNotices.java`(SDK가 끌어오던 라이브러리 12개를 확인한 표에서 지움), `server/src/test/java/mergeguard/server/AiClientAnthropicTest.java`(새 파일), `ConnectTest.java`.
- 한 것 — Anthropic 키로 연결했을 때의 호출을 SDK 없이 직접 한다. server jar가 88MB에서 22MB로 줄어 설치 묶음도 그만큼 작아진다.
- 남은 것 — 진짜 Anthropic API로는 부르지 않았다(유료 호출 금지). 가짜 서버로만 확인했다.

## DECISIONS.md에 추가

### 2026-12-22 Anthropic 호출에 공식 SDK를 쓰지 않는다 (DEPLOY-13)

- 결정 — 서버가 Anthropic을 부를 때 공식 Java SDK 대신 JDK의 HTTP 클라이언트로 Messages API를 직접 부른다.
- 이유 — SDK와 그 의존성(Kotlin, OkHttp 포함)이 설치 묶음의 3분의 2를 차지했다. 쓰는 기능은 글 하나를 보내고 text 블록을 읽는 것뿐이다.
- 잃는 것 — SDK가 새 판에서 알아서 따라가 주는 것들(새 API 판, 오류 형식 변화). API가 바뀌면 이 코드를 직접 고쳐야 한다. 스트리밍, 도구 호출 같은 기능이 필요해지면 다시 SDK를 넣는 편이 낫다.
- 재검토가 필요한 조건 — Anthropic 경로에 스트리밍이나 도구 호출을 쓰게 될 때. `anthropic-version: 2023-06-01`이 더는 받아들여지지 않을 때.
- 상태 — 검토 대기(김수빈)
