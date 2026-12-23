# HOWTO-02 사용법 영상을 데모 사이트에서 바로 보기

## AI_LOG.md에 추가

### 2026-12-23 HOWTO-02 GitHub Pages를 켜고 문서의 영상 링크를 데모 사이트로 김수빈(요청, 승인)

- 해결하려던 문제와 기존 동작: GitHub는 저장소에 든 영상을 그 자리에서 틀어 주지 않아, `docs/HOWTO.md`의 제목을 눌러도 받아서 봐야 했다.
- 도구 및 확인 가능한 모델·버전: Claude Code, 맥북(Chrome).
- 반영한 변경 내역:
  1. 저장소 설정에서 GitHub Pages를 켜고(Source: GitHub Actions) 저장소 변수 `PAGES_DEPLOY=true`를 넣었다(김수빈 승인, 2026-12-23). 주소는 https://mergeguard-dev.github.io/MergeGuard/ 이다.
  2. `docs/HOWTO.md`의 제목 링크와 README의 안내를 데모 사이트의 `#/howto`로 바꿨다.
- 실행한 것과 실제 결과: `pages` 워크플로를 main에서 돌려 배포가 성공했다. 데모 사이트에서 Chrome으로 사용법 23개를 모두 눌렀고 23개 모두 재생됐다. 웹 테스트 197개 통과.
- 확인하지 못한 내용: Safari, Firefox, 휴대폰에서의 재생.
- 채택·수정·기각·검토 대기: 검토 대기(김수빈)
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)
