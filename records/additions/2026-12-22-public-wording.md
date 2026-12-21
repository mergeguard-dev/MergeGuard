# 공개 전환 뒤 문서의 "비공개" 문장 정리 (2026-12-22)

- 저장소를 공개로 바꾼 뒤에도 README, README.ko, QUICKSTART, 플러그인 README, GITHUB-ACTION, CONTRIBUTING, CLAUDE.md에 "저장소가 비공개인 동안" 문장이 남아 있어 지웠거나 고쳤다.
- CONTRIBUTING: main 보호 규칙(ci 여섯 작업 필수, 강제 푸시·삭제 금지)과, 이력을 다시 만들었으니 예전 복제본에서 푸시하지 말고 noreply 메일을 쓰라는 줄을 더했다.
- packaging/install.sh: 주석만 고쳤다. 동작은 같다.
- 판정에 주는 영향: 없다.
- 확인하지 못한 것: 다른 저장소에서 `uses: mergeguard-dev/MergeGuard@...`로 불러오기. 새 저장소에 Release가 아직 없어 README의 설치 한 줄은 Release를 다시 올린 뒤에 된다.
