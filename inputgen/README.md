# 입력 생성과 평가 준비 (M3·M4 준비)

AI 제안 가져오기, 고정 시드 무작위 입력, 세 방식(EXISTING·RANDOM·AI) 일괄 실행, runs.csv 기록·점검·집계를 맡는다.
판정 규칙은 여기 없다. 입력 검사는 `backend/`의 `NoticeCaseParser`·`BookingCaseParser`를, 실행은 `runner/`의 `mergeguard-run` 명령을 그대로 쓴다. `backend/`와 `runner/`는 고치지 않는다.

평가 담당자용 실행 순서는 [EVALUATION-RUNBOOK.md](EVALUATION-RUNBOOK.md)에 따로 있다.

## 빌드와 테스트

```bash
cd inputgen
./gradlew test installDist          # 테스트 43건
BIN=build/install/mergeguard-inputs/bin/mergeguard-inputs
```

일괄 실행에는 `runner/`도 먼저 빌드해 둔다: `(cd ../runner && ./gradlew installDist)`.

## 명령

| 명령 | 하는 일 |
|---|---|
| `$BIN import --domain notice --k 5 --proposal ai.json --out dir` | Claude Code 제안(JSON 배열 하나)을 원소마다 검사한다. `dir/proposal.original.json`(받은 바이트 그대로), `dir/inputs/NN-caseId.json`(유효 입력 하나씩), `dir/import.json`(시도·유효·형식 오류·중복·예산 초과·부족 수와 원소별 사유)을 쓴다. 고치거나 다시 만들지 않는다. |
| `$BIN generate --domain notice --k 5 --seed N` | 고정 시드 무작위 입력 K개를 같은 JSON 배열 형식으로 낸다. 같은 시드면 어느 PC에서나 같은 결과(`SplittableRandom`, JDK 명세로 알고리즘 고정). |
| `$BIN generate --method targeted --domain notice --k 5 --seed N --repo 저장소 --a 브랜치 --b 브랜치` | AI 없이 겨냥한 입력 K개를 같은 형식으로 낸다(`targeted-v1`). 같은 시드의 무작위 입력 하나에서 출발해, 같은 종류의 목록 두 개를 겹치게 하거나 정수 둘(셋)을 맞닿게 한 후보를 먼저 만든다. `--repo`를 주면 두 브랜치의 변경에서 이름이 닿는 입력 항목과 적힌 숫자를 단서로 순서를 정한다. 후보마다 무엇을 맞췄는지 적은 서로 다른 이름이 붙는다(화면 목록에 쓴다). 실행 결과는 보지 않는다. 유효하지 않은 후보는 버리고 다음 후보를 쓴다(무작위 방식과 다른 점). |
| `$BIN batch --case ID --repo 실험저장소 --a 브랜치 --b 브랜치 --domain notice --k 5 --seed N --proposal ai.json ...` | 브랜치 쌍 하나에 EXISTING·RANDOM·AI를 실행기로 돌리고 `--csv`(기본 `../records/runs.csv`)에 방식별 요약 한 줄씩 붙인다. 상세는 `--out`(기본 `batches/`)의 묶음 폴더. |
| `$BIN check-csv --csv ../records/runs.csv` | 헤더, run_id 중복, 사례별 방식 줄 누락·중복, 개발 사본의 final_label 채움을 점검한다. 문제가 있으면 종료 코드 1. |
| `$BIN score --csv 사본.csv` | 전체와 도메인별 결과를 낸다. 평가 담당자가 개발 폴더 **밖** 사본에 final_label을 붙인 뒤 쓰는 집계. 개발 중에는 쓰지 않는다. |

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

- `src/main/java/mergeguard/inputgen/` — `ProposalImporter`, `RandomInputGenerator`, `MethodEvaluator`, `BatchDriver`, `ProcessRunnerClient`, `RunsCsv`, `Score`, `Main`
- `smoke/` — EXISTING 방식용 고정 입력
- `dryrun/` — 공개 실험 저장소로 한 평가 절차 시험(요청문, Claude Code 제안 원본, 실행 스크립트, 결과 csv, 묶음 기록)
- `evidence/` — 테스트·시험 실행 로그

## 아직 안 되는 것

- 예약 도메인 일괄 실행: 가져오기·생성은 되지만 실행기가 아직 공지만 받는다. 실행기에 예약이 붙으면 `--domain booking`으로 그대로 돈다(명령줄 규격이 같다는 전제).
- 방식 전체 시간 한도: 실행 한 번마다 `--timeout-s`(기본 900초)만 건다.
- EXISTING의 테스트 이름 단위 비교: 실행기가 버전별 통과·실패 수만 남겨서 BASE·A·B에 원래 실패가 있으면 미판정이 된다.
