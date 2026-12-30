# 입력 생성과 평가 준비 (M3·M4 준비)

AI 제안 가져오기, 고정 시드 무작위 입력, 세 방식(EXISTING·RANDOM·AI) 일괄 실행, runs.csv 기록·점검·집계를 맡는다.
판정 규칙은 여기 없다. 입력 검사는 `backend/`의 `NoticeCaseParser`·`BookingCaseParser`를, 실행은 `runner/`의 `mergeguard-run` 명령을 그대로 쓴다. `backend/`와 `runner/`는 고치지 않는다.
연결 파일(`adapter.json`)로 등록한 프로젝트도 같은 세 방식으로 돌린다. 입력 검사는 화면과 서버가 하는 것과 같은 순서다(공통 모양, 연결 파일의 `inputSchema`, 요청 단계가 값으로 채워지는지).

평가 담당자용 실행 순서는 [EVALUATION-RUNBOOK.md](EVALUATION-RUNBOOK.md)에 따로 있다.

## 빌드와 테스트

```bash
cd inputgen
./gradlew test installDist          # 테스트 63건
BIN=build/install/mergeguard-inputs/bin/mergeguard-inputs
```

일괄 실행에는 `runner/`도 먼저 빌드해 둔다: `(cd ../runner && ./gradlew installDist)`.

## 명령

| 명령 | 하는 일 |
|---|---|
| `$BIN import --domain notice --k 5 --proposal ai.json --out dir` | Claude Code 제안(JSON 배열 하나)을 원소마다 검사한다. `dir/proposal.original.json`(받은 바이트 그대로), `dir/inputs/NN-caseId.json`(유효 입력 하나씩), `dir/import.json`(시도·유효·형식 오류·중복·예산 초과·부족 수와 원소별 사유)을 쓴다. 고치거나 다시 만들지 않는다. |
| `$BIN generate --domain notice --k 5 --seed N` | 고정 시드 무작위 입력 K개를 같은 JSON 배열 형식으로 낸다. 같은 시드면 어느 PC에서나 같은 결과(`SplittableRandom`, JDK 명세로 알고리즘 고정). |
| `$BIN generate --method targeted --domain notice --k 5 --seed N --repo 저장소 --a 브랜치 --b 브랜치` | AI 없이 겨냥한 입력 K개를 같은 형식으로 낸다(`targeted-v2`). `--domain` 대신 `--adapter 연결파일`을 주면 화면의 "시험 상황 자동으로 만들기"와 같은 방법으로 등록한 프로젝트의 입력을 만든다(연결 파일의 `exampleInput`에서 출발하고, 지난 점검 결과는 쓰지 않는다). 나온 파일은 AI 제안과 같은 모양이라 `import`나 `batch --proposal`에 그대로 넘길 수 있다. 같은 시드의 무작위 입력 하나에서 출발해, 같은 종류의 목록 두 개를 겹치게 하거나 정수 둘(셋)을 맞닿게 한 후보를 먼저 만든다. `--repo`를 주면 두 브랜치의 변경에서 이름이 닿는 입력 항목과 적힌 숫자를 단서로 순서를 정한다. 후보마다 무엇을 맞췄는지 적은 서로 다른 이름이 붙는다(화면 목록에 쓴다). 값 하나만 옮기는 후보(변경에 적힌 숫자, 경계)는 다른 정수와의 크기 순서가 뒤집히면 그 정수도 같은 만큼 옮긴 것을 먼저 쓴다(v2). 이 명령은 실행 결과를 보지 않는다. 유효하지 않은 후보는 버리고 다음 후보를 쓴다(무작위 방식과 다른 점). |
| `$BIN batch --case ID --repo 실험저장소 --a 브랜치 --b 브랜치 --domain notice --k 5 --seed N --proposal ai.json ...` | 브랜치 쌍 하나에 EXISTING·RANDOM·AI를 실행기로 돌리고 `--csv`(기본 `../records/runs.csv`)에 방식별 요약 한 줄씩 붙인다. 상세는 `--out`(기본 `batches/`)의 묶음 폴더. |
| `$BIN suite --cases 사례목록.csv --k 5 --csv runs.csv --jobs 2 ...` | 목록의 사례를 모두 `batch`와 같은 방법으로 돌린다. 여러 건을 동시에 돌리고, 끊긴 뒤 같은 명령을 다시 주면 남은 사례만 돈다. 아래 "사례 여러 건 돌리기". |
| `$BIN check-csv --csv ../records/runs.csv` | 헤더, run_id 중복, 사례별 방식 줄 누락·중복, 개발 사본의 final_label 채움을 점검한다. 문제가 있으면 종료 코드 1. |
| `$BIN score --csv 사본.csv` | 전체와 도메인별 결과를 낸다. 평가 담당자가 개발 폴더 **밖** 사본에 final_label을 붙인 뒤 쓰는 집계. 개발 중에는 쓰지 않는다. |

## 등록한 프로젝트 (연결 파일)

`import`, `generate`, `batch`에서 `--domain` 대신 `--adapter 연결파일`을 준다. `batch`에는 `--rules 규칙파일`도 준다.

```bash
AD=../lab/stockroom-src/mergeguard
$BIN generate --adapter $AD/adapter.json --k 5 --seed 20270105              # inputSchema에서 뽑은 무작위 입력
$BIN import   --adapter $AD/adapter.json --k 5 --proposal ai.json --out dir  # AI 제안 검사
$BIN batch --case stock-01 --repo ../../MergeGuard-lab/stockroom --a feature/cancel-order --b feature/deferred-stock \
  --adapter $AD/adapter.json --rules $AD/rules.json --k 5 --seed 20270105 --proposal ai.json --csv runs.csv
```

- **입력 모양** — `{"caseId":"...","domain":"custom","values":{...}}`. AI 제안은 이 객체의 배열 하나다.
- **무작위 입력(`random-schema-v1`)** — 연결 파일의 `inputSchema`만 본다. 정수는 `minimum`~`maximum`에서, 목록 길이는 `minItems`~`maxItems`에서 고르게 뽑는다. 두 브랜치의 변경도, 규칙도, 실행 결과도 보지 않는다. 문자열은 입력 하나마다 패턴별 후보를 1~20개 먼저 뽑아 두고 그 안에서 고른다. 주문 번호와 취소할 번호처럼 같은 패턴을 쓰는 항목이 같은 대상을 가리킬 수 있어야 요청이 뜻을 갖기 때문이다(공지 생성기가 명단 안에서 구독자를 고르는 것과 같은 자리다). 서로 달라야 하는 목록(`uniqueItems`)이 후보보다 길면 그 길이만큼 후보를 더 뽑는다. 읽는 키워드는 `type`, `enum`, `const`, `properties`, `required`, `items`, `minItems`, `maxItems`, `uniqueItems`, `minimum`, `maximum`, `exclusiveMinimum`, `exclusiveMaximum`, `multipleOf`, `pattern`, `minLength`, `maxLength`, `oneOf`, `anyOf`, 문서 안의 `$ref`다. 그 밖의 조건은 반영하지 않으므로 그런 조건에 걸린 입력은 가져오기 검사에서 형식 오류로 세고 다시 뽑지 않는다. `pattern`은 글자, `\d` `\w`, `[ ]`, `( | )`, 반복까지 읽는다. 앞뒤 보기나 `[^ ]`처럼 읽지 못하는 패턴이면 실행 전에 오류로 알린다.
- **후보가 기준선에 주는 영향** — 후보를 두면 기준선이 따로따로 뽑을 때보다 훨씬 강해진다. 공개 stockroom 입력 형식으로 1,000개(시드 1~200, K=5)를 만들어 세어 보니 취소·확정 번호의 66.2%가 같은 입력 안의 주문을 가리켰고, 입력의 75.8%에서 어떤 주문이 취소도 되고 확정도 됐다(이 예제에서 충돌이 드러나는 조건이다). 후보 없이 뽑으면 번호가 맞을 확률은 천에 하나쯤이다. 그래서 "AI가 무작위보다 더 찾는다"는 결과에는 불리한 쪽, 곧 보수적인 쪽의 기준선이다. 후보 크기의 범위 1~20은 평가를 한 번도 돌리기 전인 2026-12-23에 정했다. `random-schema-v1`로 낸 결과가 생긴 뒤에는 바꾸지 않는다. 바꿔야 하면 이름을 `v2`로 올리고 결과를 따로 적는다.
- **중복** — caseId를 뺀 `values`가 같으면 중복이다. 객체의 키 순서는 무시하고, 목록의 순서는 요청 순서라서 다르면 다른 입력으로 본다.
- **규칙 파일** — 실행기는 규칙만 담은 배열을 받는다(화면의 "CI용 파일 받기"가 쓰는 모양). 저장소에 두는 모양(`{"requirement":...,"rule":{...}}`)을 주면 `rule`만 꺼낸 배열을 묶음 폴더의 `_suite/`에 써서 넘긴다. `decision.status`가 적혀 있으면 `adopted`인 것만 넣는다. 규칙의 내용은 고치지 않는다. 규칙을 읽을 수 없거나 연결 파일과 맞지 않으면 실행 전에 멈춘다.
- **EXISTING** — 고정 입력으로 연결 파일의 `exampleInput`을 넘긴다(`--smoke`로 바꿀 수 있다). 판정에는 저장소의 테스트 결과만 쓰는 것은 같다.
- **거절 응답과 미판정** — 실행기는 연결 파일의 `accept`에 없는 4xx·5xx 응답을 받으면 그 실행을 미판정(INCONCLUSIVE)으로 끝낸다. 무작위 입력은 없는 주문을 취소하는 것처럼 앱이 거절하는 요청을 자주 만든다. 그 거절 코드(예: 400, 409, 422)가 `accept`에 없으면 무작위 방식은 실행 실패가 쌓여 사례 판정이 대부분 미판정이 된다. AI 제안도 같은 영향을 받는다. 평가용 연결 파일을 만들 때 단계마다 앱이 정상적으로 거절하는 코드를 `accept`에 적어 두고, 평가를 시작한 뒤에는 연결 파일을 고치지 않는다. `accept`에는 404를 적을 수 없으므로, 없는 대상에 404를 돌려주는 앱은 무작위 입력이 그 요청을 만들 때마다 미판정이 된다.
- **runs.csv** — `rule_version`은 실행기가 남기는 `custom@<규칙 파일 해시 앞 12자>`다. 같은 규칙 파일을 쓰는 사례(같은 앱)는 `score`에서 한 묶음으로 나온다. `prompt_version`의 무작위 줄은 `random-schema-v1`, notes에는 `adapter_sha256`이 붙는다.

## 사례 여러 건 돌리기 (suite)

```bash
$BIN suite --cases <평가 폴더>/cases.csv --k 5 --seed-base 20270104 --jobs 2 \
  --prompt ../prompts/generate.md --model <모델 이름> --isolation docker --timeout-s 900 \
  --csv <평가 폴더>/runs.csv --out <평가 폴더>/batches
```

사례 목록은 헤더가 있는 csv다. 경로는 목록 파일이 있는 폴더 기준이고, 모르는 열은 무시한다.

| 열 | 뜻 |
|---|---|
| `case_id`, `repo`, `a`, `b` | 사례 이름, 실험 저장소, 두 브랜치. 꼭 있어야 한다. |
| `domain` | `notice` 또는 `booking`. 등록한 프로젝트는 비우거나 `custom`. |
| `adapter`, `rules` | 등록한 프로젝트의 연결 파일과 규칙 파일. 둘을 함께 적는다. |
| `seed` | 무작위 시드. 비우면 `--seed-base` + 사례 순번(첫 사례가 1). |
| `proposal` | AI 제안 파일. 파일이 아직 없으면 그 사례는 돌리지 않고 "제안 대기"로 알린다. |
| `ai_generation_ms`, `model`, `prompt`, `smoke` | 사례마다 다를 때만 적는다. 없으면 명령줄 값을 쓴다. |

- **실행 전 점검** — 목록을 끝까지 읽어 없는 저장소, 겹치는 `case_id`, 읽을 수 없는 연결 파일·규칙·패턴을 한 번에 알리고, 문제가 하나라도 있으면 아무것도 실행하지 않는다(종료 코드 64).
- **이어 하기** — `--csv`에 방식별 줄이 이미 있는 사례는 건너뛴다. 줄은 사례 하나가 끝날 때 세 줄이 함께 붙으므로, 도중에 끊긴 사례는 줄이 없고 다음에 처음부터 다시 돈다. 끊긴 사례의 묶음 폴더는 `--out`에 남는다(지우지 않아도 된다). 결과를 보고 다시 돌리는 기능은 없다. 미판정으로 기록된 사례도 끝난 것으로 본다.
- **동시에 돌리기** — `--jobs N`이면 사례 N건을 함께 돈다. 한 사례 안의 실행(K=5면 많아야 11회)은 차례대로다. 실행마다 저장소를 따로 복제하므로 같은 저장소의 사례끼리도 함께 돌 수 있다. 동시에 돌리면 `first_reproduction_ms`와 `execution_ms`가 길어지므로 방식끼리 시간을 비교할 때는 같은 `--jobs`로 돌린 줄끼리만 비교한다(notes에 `suite_jobs=N`이 남는다). `--csv` 파일 하나에는 suite를 한 번에 하나만 돌린다.
- **나눠 돌리기** — `--limit N`은 이번에 새로 돌릴 사례 수의 한도다. 먼저 몇 건만 돌려 환경을 확인할 때 쓴다.
- **멈추기** — Ctrl+C나 `kill`로 멈추면 돌고 있던 실행기도 함께 멈춘다. 멈춘 실행의 임시 폴더(`mergeguard-R...`)나 컨테이너가 남을 수 있다. 끊긴 묶음 폴더의 `runs/`에서 `run.json`이 없는 실행 ID를 찾아 `mergeguard-run cleanup <실행 ID>`를 돌리면 치운다.
- **환경이 죽었을 때** — 연달아 3건에서 실행이 하나도 끝나지 않으면(Docker가 꺼졌거나 디스크가 찼을 때) 새 사례를 시작하지 않는다. 이미 붙은 미판정 줄은 지우지 않는다. 환경 문제로 다시 돌리려면 그 줄을 다른 파일로 옮겨 두고 사유를 평가 조건 기록에 적는다.
- **종료 코드** — 0 목록의 모든 사례가 csv에 있음, 2 남은 사례 있음(제안 대기, 시작 안 함, 기록하지 못함), 64 목록이나 사용법 오류.

## 규칙을 코드로 옮긴 방식

- **같은 범위·예산** — RANDOM과 AI 모두 `input.schema.json` + `examples/README.md` 추가 검사가 허용하는 전체 범위를 쓰고, 둘 다 같은 가져오기 검사(`ProposalImporter`)를 거친다. 입력 예산은 K개이고, K를 넘는 원소는 시도하지 않고 `over_budget`으로, 모자라면 `shortfall`로 남긴다.
- **다시 만들지 않음** — 형식 오류·중복은 세기만 한다. 제안 전체가 배열이 아니면 K개 모두 형식 오류로 센다. 무작위 생성기는 처음부터 규칙을 만족하는 범위에서만 뽑으므로 버리고 다시 뽑는 일이 없다.
- **중복** — caseId를 뺀 내용이 같으면 중복이다. 명단·그룹 안의 순서는 무시한다(집합으로 비교).
- **방식 판정** — 입력 하나라도 MERGE_ONLY가 있거나 기존 테스트가 MERGED에서만 실패하면 POSITIVE. 실행이 모두 결론(PASS·VIOLATION)을 냈고 없으면 NEGATIVE. 실행기가 INCONCLUSIVE·TEXT_CONFLICT를 내거나 시간 초과면 그 실행은 `run_failed`이고, 양성 근거가 없으면 INCONCLUSIVE. 유효 입력이 0개면 "찾지 못함"으로 NEGATIVE(notes에 `no_valid_input`).
- **EXISTING** — 실행기에 고정 입력 `smoke/<도메인>-smoke.json`을 넘겨 네 버전을 빌드·테스트하고, 판정에는 버전별 팀 테스트 결과만 쓴다(입력 판정은 무시). BASE·A·B 중 하나라도 팀 테스트가 실패하면 테스트 이름 단위 비교가 없어 INCONCLUSIVE로 둔다.
- **시간** — `generation_ms`: RANDOM은 생성+검사, AI는 `--ai-generation-ms`(사람이 잰 Claude Code 생성 시간)+가져오기. 모르면 가져오기 시간만 들어가고 notes에 `ai_generation_ms=unrecorded`. `first_reproduction_ms`: 생성 시작부터 첫 MERGE_ONLY 실행 기록이 저장될 때까지(EXISTING은 테스트 시작부터). 미발견이면 빈칸(0으로 쓰지 않음).
- **보조 결과** — RANDOM과 AI의 유효 입력 수가 다르면 notes에 `equal_valid_m`(작은 쪽 개수)과 `equal_valid_prediction`(앞의 m개만 썼다면의 판정)을 남긴다. `score`가 이를 따로 집계한다.
- **runs.csv** — 헤더가 저장소 파일과 다르거나 run_id가 이미 있으면 아무것도 쓰지 않는다. final_label은 항상 빈칸. `merged_tree` 열에는 실행기가 만든 임시 병합 커밋 ID를 쓴다(작성자·날짜 고정이라 같은 A·B면 같은 값).

## 폴더

- `src/main/java/mergeguard/inputgen/` — `ProposalImporter`, `RandomInputGenerator`, `MethodEvaluator`, `BatchDriver`, `ProcessRunnerClient`, `RunsCsv`, `Score`, `Main`, 등록한 프로젝트용 `AdapterKind`, `SchemaRandomGenerator`, `PatternSampler`, 여러 건 실행 `Suite`
- `smoke/` — EXISTING 방식용 고정 입력
- `dryrun/` — 공개 실험 저장소로 한 평가 절차 시험(요청문, Claude Code 제안 원본, 실행 스크립트, 결과 csv, 묶음 기록)
- `evidence/` — 테스트·시험 실행 로그

## 아직 안 되는 것

- 예약 도메인 일괄 실행: 가져오기·생성은 되지만 실행기가 아직 공지만 받는다. 실행기에 예약이 붙으면 `--domain booking`으로 그대로 돈다(명령줄 규격이 같다는 전제).
- 방식 전체 시간 한도: 실행 한 번마다 `--timeout-s`(기본 900초)만 건다.
- EXISTING의 테스트 이름 단위 비교: 실행기가 버전별 통과·실패 수만 남겨서 BASE·A·B에 원래 실패가 있으면 미판정이 된다.
