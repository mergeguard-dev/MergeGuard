# 평가 사례 200~300건을 돌리는 도구: 등록한 프로젝트의 세 방식 비교와 suite 명령 (2026-12-23, EVAL-TOOL-01)

기능 PR이 STATUS.md와 records/AI_LOG.md를 직접 고치면 다른 PR과 충돌해서 여기에 따로 적는다.

## STATUS.md에 추가

### 2026-12-23 (평가 실행 도구, EVAL-TOOL-01) / Claude Code(Fable 5.2, 김수빈의 말 "테스트 데이터는 2~300건? 정도로 해보자") / 기준: main `a084fc5`

- 변경 파일 — `inputgen/`만 고쳤다. 새 파일 `InputKind.java`, `AdapterKind.java`, `SchemaRandomGenerator.java`, `PatternSampler.java`, `Suite.java`, 테스트 `AdapterKindTest.java`, `SchemaRandomGeneratorTest.java`, `SuiteTest.java`. 고친 파일 `Domain.java`, `ImportReport.java`, `ProposalImporter.java`, `BatchDriver.java`, `ProcessRunnerClient.java`, `RunsCsv.java`, `Main.java`, `build.gradle.kts`(JSON Schema 검사기, server와 같은 버전), `README.md`, `EVALUATION-RUNBOOK.md`. `backend/`, `runner/`, `server/`는 고치지 않았다.
- 한 일 (1) — 연결 파일로 등록한 프로젝트를 `import`, `generate`, `batch`가 받는다(`--domain` 대신 `--adapter`, `batch`는 `--rules`도). 입력 검사는 서버의 `CustomProjects.check`와 같은 순서다. 무작위 입력은 `inputSchema`만 보고 고정 시드로 뽑는다(`random-schema-v1`).
- 한 일 (2) — `suite` 명령. 사례 목록 csv를 읽어 사례마다 `batch`와 같은 일을 하고 같은 runs.csv에 붙인다. 이미 기록된 사례는 건너뛰고(이어 하기), `--jobs`만큼 함께 돌고, 제안 파일이 없는 사례는 "제안 대기"로 남긴다. 목록 문제는 실행 전에 모두 알리고 멈춘다. 연달아 3건에서 실행이 하나도 끝나지 않으면 새 사례를 시작하지 않는다.
- 판정 규칙 — 바꾸지 않았다. 방식 판정(`MethodEvaluator`)과 집계(`Score`)는 그대로다. 공지·예약의 runs.csv 줄은 suite로 돌렸을 때 notes 끝에 `suite_jobs=N`이 붙는 것만 다르다.
- 공지·예약이 예전과 같은지 — main `a084fc5`의 `mergeguard-inputs`와 이 브랜치의 것을 나란히 놓고 `generate`(공지·예약, 시드 6개씩)의 출력과 그 출력을 `import`한 폴더를 비교했다. 24개 모두 바이트까지 같았다. 시드 20270105의 공지 무작위 입력 해시(`65fc4aa0e1c5`)는 12/18 평가의 runs.csv에 적힌 값과 같다. 공개 예제 공지 사례(dry-01)를 suite로 돌린 세 줄은 12/18 시험 실행(`inputgen/dryrun/runs-dryrun.csv`)과 커밋 ID, 임시 병합 ID, 입력 해시, 시도·실행·오류 수, 판정이 모두 같았다.
- 실행 명령과 결과 — 클라우드 Linux 컨테이너(JDK 21, Docker 29.10.1, 4코어). `cd inputgen && ./gradlew test`: 60건 통과(전에 있던 43건 포함). `cd server && ./gradlew test`: 257건 중 실패 0, 건너뜀 2. `tools/check_public.sh` 통과. 실제 실행은 `lab/build-stockroom-lab.sh`, `lab/build-notice-lab.sh`로 만든 공개 예제 저장소에 사례 4건짜리 목록을 `suite --jobs 2 --isolation docker`로 돌렸다. 첫 번째 실행에서 3건(실행기 29회)이 14분 53초에 끝났고 제안 파일이 없는 1건은 "제안 대기"로 남았다(종료 코드 2). 제안 파일을 넣고 같은 명령을 다시 돌리자 3건은 건너뛰고 남은 1건만 돌았다(5분 12초, 종료 코드 0). `check-csv` 통과(12줄).
- 실제 실행에서 본 것 — stockroom(취소 × 확정 때 차감): 손으로 쓴 제안 5개 중 유효 3개(형식 오류 1, 중복 1을 그대로 셈), 병합 뒤에만 나오는 재고 위반을 찾았다. 이 예제는 저장소의 테스트도 병합본에서만 2건 실패해 EXISTING도 양성이다.
- 처음 실패한 것 — (1) `lab/stockroom-src/mergeguard/rules.json`은 `{requirement, rule}` 모양인데 실행기는 규칙만 담은 배열을 받아, 처음에는 모든 실행이 INVALID_INPUT이었다. 규칙 파일을 실행 전에 읽어 실행기가 받는 모양으로 준비하고 연결 파일과 맞는지 확인하게 고쳤다. (2) 공개 연결 파일은 `accept`가 409뿐인데 무작위 입력이 없는 주문을 취소·확정하면 앱이 400을 낸다. 실행기는 이를 미판정으로 끝내므로 무작위 방식 10회 중 9회가 실행 실패였다. `accept`를 `[400, 409]`로 바꾼 사본으로 돌리자 5회 모두 결론이 났다. 도구가 아니라 연결 파일을 쓰는 방법의 문제라서 README에 적었다.
- 검토 뒤 고친 것 (무작위 기준선에 불리한 결함) — 서로 달라야 하는 목록(`uniqueItems`)이 후보보다 길면 목록이 `minItems`보다 짧아져 형식 오류로 세어졌다. 검토에서 `minItems 5, uniqueItems`인 입력 형식으로 200개 중 39개가 그랬다. 무작위 때문이 아니라 후보 크기 때문에 무작위 방식이 예산을 잃는 것이라, 그런 목록은 필요한 길이만큼 후보를 더 뽑게 고치고 테스트를 더했다. `uniqueItems`가 없는 입력 형식의 출력은 바뀌지 않는다(stockroom 1,000개의 출력이 고치기 전과 바이트까지 같다). `random-schema-v1`로 평가를 돌린 적이 아직 없어 이름은 v1 그대로 둔다. 위의 시험 실행은 고치기 전 코드로 한 것이고 stockroom에는 `uniqueItems`가 없어 결과에 영향이 없다.
- 후보의 영향 — stockroom 입력 형식으로 1,000개(시드 1~200, K=5)를 세었다. 취소·확정 번호 20,636개 중 66.2%가 같은 입력의 주문을 가리켰고, 입력의 75.8%에서 한 주문이 취소도 되고 확정도 됐다. 후보 크기의 범위 1~20은 평가 전에 정했고 결과가 생긴 뒤에는 바꾸지 않는다.
- 중단 시험 — 돌고 있는 suite에 `kill`(TERM)을 보냈다. 실행기와 컨테이너는 남지 않았고, 끊긴 사례는 runs.csv에 줄이 없었다. 실행기의 임시 폴더 하나가 남았고 `mergeguard-run cleanup <실행 ID>`로 지워졌다.
- 남은 문제와 미실행 검증 — 맥에서는 돌리지 않았다. 사례 수십 건 이상을 연속으로 돌려 보지 않았다(디스크, Docker 이미지 누적은 미확인). `--jobs` 3 이상은 가짜 실행기 테스트로만 확인했다. 예약 도메인은 실제 실행으로 다시 돌리지 않았다(입력 생성과 가져오기의 바이트 비교만). 이 컨테이너는 로캘이 비어 있어 `LC_ALL=C.UTF-8` 없이는 Gradle이 한글 테스트 이름의 보고서 파일을 쓰다 실패했다(테스트 자체는 통과).
- 사람이 확인할 판단 — 등록한 프로젝트의 무작위 기준선을 "inputSchema에서 고르게, 같은 패턴의 문자열은 입력마다 뽑아 둔 후보 1~20개 안에서"로 정한 것. 후보를 두지 않으면 취소할 번호가 있는 주문을 가리킬 일이 거의 없어 기준선이 지나치게 약해진다. 검토 대기(김수빈).
- 다음 세션의 첫 작업 — 새 평가 묶음의 `cases.csv` 열 이름이 suite의 목록 열과 맞는지 확인하고, `--limit 2`로 두 건을 먼저 돌린다.

## records/AI_LOG.md에 추가

## 2026-12-23 EVAL-TOOL-01 평가 사례 200~300건을 돌리는 도구 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 평가를 20건에서 200~300건으로 늘리기로 했다. 새 사례는 연결 파일로 등록하는 앱인데 `mergeguard-inputs`의 `generate`, `import`, `batch`는 공지와 예약만 받았고, 사례를 하나씩 손으로 돌려야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 클라우드 Linux 컨테이너.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "테스트 데이터는 2~300건? 정도로 해보자". 평가 사례와 정답은 보지 않았다(`MergeGuard-eval-private`를 열지 않음). 공개 예제 `lab/stockroom-src`, `lab/notice-lab-src`만 썼다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — STATUS.md의 EVAL-TOOL-01 항목과 같다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — STATUS.md의 "처음 실패한 것"에 적었다. 규칙 파일 모양은 고쳤고, `accept`에 없는 거절 응답은 연결 파일을 쓰는 쪽에서 정할 일로 남겼다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md에 적었다.
- 평가 스냅샷에 미치는 영향 — 판정 코드와 실행기는 바꾸지 않았다. 공지·예약의 입력 생성과 가져오기는 바이트까지 같다. 12/18의 20건 결과와 비교할 수 있다.
- 증거 파일 또는 커밋 ID, 실행 ID — 시험 실행의 사례 목록, runs.csv, 로그는 패치와 함께 전달했다(`trial/`). 묶음 B20261223-043755-3207, B20261223-044522-0fa4, B20261223-043755-29b2, B20261223-045435-a880.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
