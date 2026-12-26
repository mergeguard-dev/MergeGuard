# 평가 실행 절차 (평가 담당용)

docs/03-evaluation.md를 실제 명령으로 옮긴 순서다. 개발 쪽(개발 세션과 Claude)은 이 절차의 도구만 만들고, 보류 사례·정답표·해설은 보거나 요청하지 않는다. 2026-12-18 공개 실험 저장소로 이 순서를 한 번 시험했다(결과는 맨 아래).

## 0. 평가 전에 고정할 것 (한 번)

아래 값을 `평가조건.md`(제품 폴더 밖)에 적고, 시작 뒤에는 바꾸지 않는다. 바꿔야 하면 양쪽 방식에 똑같이 적용하고 사유를 남긴다.

| 항목 | 값을 얻는 방법 |
|---|---|
| 규칙 버전 | run.json의 `ruleVersion` (예 `notice@mergeguard-backend-0.1.0-SNAPSHOT`) + `backend/src/main` 파일 해시: `find backend/src/main -type f | sort | xargs sha256sum | sha256sum` |
| 코드 버전 | 같은 방식으로 `runner/src/main`, `inputgen/src/main` 해시. Git을 쓰면 커밋 ID |
| 프롬프트 | `prompts/generate.md`의 sha256 (runs.csv `prompt_version`에 앞 12자리가 자동으로 들어간다) |
| 모델 | Claude Code 세션에 표시된 모델 이름 (`--model`로 넘긴다) |
| 입력 수 K | 5 (수행계획서) |
| 시드 | 사례마다 `20270104 + 사례 번호`(1~20). 미리 표로 적는다 |
| 시간 한도 | 실행 한 번 `--timeout-s 900`. 실행기 내부 한도는 빌드 300초·실행 120초 |
| 격리 | `--isolation docker`, 이미지 `eclipse-temurin:21-jre` (실행기가 다이제스트로 고정해 받고, run.json에 그 다이제스트가 남는다) |
| 사전 예상 | "공지 도메인은 무작위 입력의 약 88.5%가 두 구독 그룹이 겹쳐(시드 20261218, 200개 측정) 공지 충돌 사례에서는 AI와 무작위의 차이가 작을 것으로 예상한다. 예약은 7.5%라 차이가 드러날 수 있다." 결과를 보기 전에 이 문장을 그대로 적어 둔다 |
| 무작위 범위 | `random-v1` 그대로(스키마·추가 검사가 허용하는 전체 범위). 기준선을 약하게 바꾸지 않는다 |

## 1. 사례 준비 (평가 담당, 제품 폴더 밖)

- 실험용 Git 저장소에 서로 다른 브랜치 쌍 20건을 만든다(정상 10, 병합 후에만 충돌 10; 공지·예약 각 5+5 권장). 공개 예시 이름만 바꾼 것은 쓰지 않는다.
- 정답표(`사례 ID, NORMAL|CONFLICT, 근거`)는 제품 폴더와 Claude 세션이 볼 수 없는 곳에 둔다.
- 사례마다 **입력 생성에 줄 자료**만 따로 만든다: 도메인, 서비스 규칙, A·B의 변경 요약 또는 허용된 코드 차이, 허용 형식. 정답·해설·기준 입력은 넣지 않는다.

### 사례 구성 권고 (2026-12-18 결정, 검토 대기(김수빈))

- 공지 충돌 사례 5건을 모두 "두 구독 그룹이 겹치면 두 번 발송" 같은 단순 겹침으로만 만들지 않는다. 무작위 입력도 거의 항상 겹치므로 그런 사례만으로는 방식 간 차이를 볼 수 없다. 더 좁은 조건(예: 특정 경계값, 빈 그룹, 특정 순서·조합)에서만 드러나는 충돌도 일부 포함한다.
- 이 권고는 사례를 만드는 평가 담당의 판단 재료일 뿐이다. 개발 쪽은 어떤 사례가 들어갔는지 보거나 추정하지 않는다.

## 2. AI 제안 받기 (사례마다, 새 Claude Code 세션)

1. 정답표와 이전 결과가 없는 **새 세션**을 연다. 제품 폴더나 평가 폴더를 열어 두지 않는다.
2. `prompts/generate.md` 본문에 1의 자료를 채워 붙여 넣는다(채운 요청문은 `요청문/<사례 ID>.md`로 보관). 예시: `inputgen/dryrun/prompt-notice-dry-01.md`.
3. 요청을 보낸 순간부터 응답이 끝날 때까지 초시계로 재고 밀리초로 적는다(`--ai-generation-ms`).
4. 응답의 JSON 배열을 **고치지 않고** `제안/<사례 ID>.json`으로 저장한다. 설명 문장이 섞여 있으면 그 응답 전체를 그대로 저장한다(가져오기에서 형식 오류로 센다). 다시 요청하지 않는다.
5. 사람이 고친 제안을 쓰고 싶으면 별도 실험으로 다른 csv에 기록한다(`--csv 보완실험.csv`). 원본 결과를 대체하지 않는다.

## 3. 일괄 실행 (사례마다)

```bash
cd inputgen
./gradlew installDist && (cd ../runner && ./gradlew installDist)   # 처음 한 번
BIN=build/install/mergeguard-inputs/bin/mergeguard-inputs

$BIN batch --case eval-07 --repo <실험 저장소> --a <A 브랜치> --b <B 브랜치> \
  --domain notice --k 5 --seed 20270111 \
  --proposal <제안/eval-07.json> --prompt ../prompts/generate.md \
  --model <모델 이름> --ai-generation-ms <잰 값> \
  --isolation docker --timeout-s 900 --csv ../records/runs.csv --out ../runs/eval
```

- 한 번에 EXISTING → RANDOM → AI 순서로 실행되고 `records/runs.csv`에 세 줄이 붙는다. final_label은 비어 있다.
- 공지 사례 한 건은 Docker 기준 약 6~7분(실행기 11회). 20건이면 2시간 남짓.
- 실패·형식 오류가 나와도 같은 사례를 다시 돌려 결과를 바꾸지 않는다. 환경 문제로 다시 돌렸다면 두 기록을 모두 두고 notes나 평가조건.md에 사유를 쓴다.

### 사례가 많을 때 (suite)

사례가 수십 건을 넘으면 사례 목록 csv를 만들어 `suite`로 돌린다. 한 건의 처리와 runs.csv에 붙는 줄은 `batch`와 같다.

```bash
$BIN suite --cases <평가 폴더>/cases.csv --k 5 --seed-base 20270104 --jobs 2 \
  --prompt ../prompts/generate.md --model <모델 이름> \
  --isolation docker --timeout-s 900 --csv <평가 폴더>/runs.csv --out <평가 폴더>/batches
```

- 목록의 열, 연결 파일로 등록한 프로젝트를 돌리는 법, 이어 하기와 동시 실행의 규칙은 [README.md](README.md)의 "등록한 프로젝트", "사례 여러 건 돌리기"에 있다.
- 0단계 고정 기록에 `--jobs` 값과 무작위 생성기 이름(`random-v1`, `random-schema-v1`)도 적는다. 도중에 `--jobs`를 바꾸지 않는다.
- 등록한 프로젝트의 무작위 기준선(`random-schema-v1`)은 같은 패턴의 번호를 입력마다 뽑아 둔 후보 1~20개 안에서 고른다. 공개 stockroom 입력 형식에서는 취소·확정 번호의 66.2%가 같은 입력의 주문을 가리키고, 입력의 75.8%에서 한 주문이 취소도 되고 확정도 된다(1,000개 기준). 따로 뽑을 때보다 훨씬 강한 기준선이라는 점을 보고서에 함께 적는다. 후보 크기의 범위는 평가 전에 정한 값이고 결과가 생긴 뒤에는 바꾸지 않는다.
- 처음에는 `--limit 2`로 두 건만 돌려 Docker와 디스크를 확인하고, 같은 명령에서 `--limit`만 빼고 이어서 돌린다.
- AI 제안을 묶음으로 나눠 만들어도 된다. 제안 파일이 아직 없는 사례는 "제안 대기"로 남고, 파일이 생긴 뒤 같은 명령을 다시 돌리면 그 사례만 돈다.
- 끊겼으면 같은 명령을 그대로 다시 준다. 이미 기록된 사례는 건너뛴다. 끊긴 횟수와 시각은 평가 조건 기록에 적는다.
- 사례 한 건이 6~10분이므로 300건을 `--jobs 2`로 돌리면 하루 남짓, `--jobs 4`면 반나절 남짓이다(PC의 코어와 메모리에 달렸다).

## 4. 점검

```bash
$BIN check-csv --csv ../records/runs.csv
```

20건이면 60줄, 사례마다 세 방식이 한 줄씩 있어야 "점검 통과"가 나온다. 개발 사본에 final_label이 채워져 있으면 문제로 보고한다.

## 5. 집계 (평가 담당, 제품 폴더 밖)

```bash
cp records/runs.csv <평가 폴더>/runs-labeled.csv      # 사본에만 final_label을 채운다
$BIN check-csv --csv <평가 폴더>/runs-labeled.csv --labeled
$BIN score --csv <평가 폴더>/runs-labeled.csv
```

- 결과는 전체와 함께 **도메인별(notice·booking)로 나눠** 나온다(도메인은 runs.csv의 `rule_version` 앞부분에서 읽는다. 실행이 하나도 기록되지 않아 비어 있으면 `unknown`으로 묶이니 사본에서 채운다). 보고서에도 도메인별 표를 함께 싣고 0단계의 사전 예상과 비교한다.
- 출력: 방식별 충돌 10건의 발견·미탐·미판정, 정상 10건의 정상·오탐·미판정, 실행 불가율(형식 오류+중복+실행 실패 ÷ 추가 입력 시도, 분모 0이면 "해당 없음"), 발견한 건의 최초 재현 시간 중앙값과 발견 건수, 같은 유효 개수 보조 결과, AI만·무작위만·둘 다·둘 다 실패 건수.
- 미판정이 있으면 "잠정치"로 표시되고 목표(AI 발견 8건 이상, 오탐 1건 이하) 달성을 확정하지 않는다.
- 라벨을 붙인 사본을 개발 폴더로 다시 가져오지 않는다.

## 2026-12-18 시험 실행 (공개 자료만)

`dryrun/run-dryrun.sh ../../MergeGuard-lab/notice-lab docker`. 클라우드 결과는 `dryrun/runs-dryrun.csv`(다시 돌리면 `dryrun/runs-dryrun-<시각>.csv`가 새로 생긴다. 세 번째 인자로 경로를 줄 수 있고, 이미 있는 파일에는 이어 쓰지 않는다), 묶음 기록은 `dryrun/batches/`, 로그는 `evidence/2026-12-18-dryrun-docker.log`. 공개 실험 저장소에는 정상(NORMAL) 브랜치 쌍이 없어 정상 사례는 시험하지 못했다. 결과 표는 `records/additions/2026-12-18-inputgen.md`에 있다.
