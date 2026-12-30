# GitHub Action: 병합 큐와 다른 열린 PR (2026-12-30)

4차 점검 3번. Action이 PR과 대상 브랜치만 봐서, 각자는 통과하고 함께 합쳐질 때만 깨지는 두 PR을 놓쳤다.

## 바꾼 것
- `merge_group`에서 돈다. 큐 브랜치 이름에서 PR 번호를 읽고, PR의 커밋(`pr-<번호>`)과 앞에 줄 선 것까지 합친 대상 브랜치(`queue-ahead-<번호>`, base_sha)를 점검한다. merge 큐는 merge 커밋의 두 번째 부모를, squash/rebase 큐는 `refs/pull/<번호>/head`를 쓴다. 댓글은 달지 않고 Summary에만 남긴다.
- 규칙 파일을 읽는 대상 브랜치를 `branch-b`와 따로 정한다(pull_request는 `GITHUB_BASE_REF`, merge_group은 `base_ref`). `branch-b`에 다른 PR을 줘도 그 PR의 규칙 파일은 쓰이지 않는다. 기본 사용(브랜치를 적지 않은 PR)은 전과 같다.
- 선택 기능: `open-prs/action.yml`이 같은 대상 브랜치의 다른 열린 PR 브랜치 목록을 만든다. 문서의 예시대로 job을 더해야 돈다. 같은 저장소의 브랜치만 넣고 포크는 뺀다(포크의 코드를 쓰기 토큰이 있을 수 있는 job에서 빌드하지 않으려고). 초안은 기본으로 뺀다.
- `mergeguard export --workflow`가 만드는 워크플로에 `merge_group:`을 더했다. 큐가 없는 저장소에서는 아무 일도 없다.
- action.yml의 `inputs:`와 Check 단계는 건드리지 않았다(입력 여러 개 스레드가 고치는 곳).

## 기본 동작과 권한
- 기본 `check` job의 권한은 그대로다. 더하는 job은 `pull-requests: read`, `contents: read`만 쓴다.
- `pull_request_target` 거부는 그대로다.

## 확인한 것
- `packaging/action/merge-queue-test.sh`(새): merge 큐, squash 큐, 큐 이름 오류, 다른 PR을 branch-b로 준 PR, pull_request_target. 맥에서 통과.
- `packaging/action/open-prs-test.sh`(새): 가짜 gh로 목록 고르기, 초안, limit, 권한 오류, push 이벤트. 맥에서 통과.
- `summary-test.sh` 통과. YAML은 ruby로 읽힌다.
- CiExportTest에 단언 2개를 더했다. 디스크가 모자라 이 PC에서 Gradle을 돌리지 않았다. CI가 돌린다.

## 확인하지 못한 것
- 실제 GitHub의 병합 큐와 matrix 실행. 통합할 때 시험 저장소에서 본다. 확인할 것: 큐에서 `pr-<번호>`와 `queue-ahead-<번호>`가 Summary 제목에 나오는지, 위반이면 큐에서 빠지는지, open-prs job이 포크 PR을 빼는지.
