# 2026-12-22 Git이 없어도 켜기

- 실제 Windows 10 PC에서 Git 설치를 건너뛰고 "확인만 하려고" `mergeguard start`를 쳤더니 "Git을 찾지 못해 실행하지 않았습니다"로 멈췄다. 설치 스크립트도 Git이 없으면 "지금 켤까요?"를 묻지 않았다.
- 이제 `mergeguard start`는 Git이 없어도 켠다. 터미널에 Git이 없다고 알리고 서버에 MERGEGUARD_GIT_MISSING=1을 넘긴다(맥에서 개발 도구 없는 /usr/bin/git을 부르면 설치 창이 뜨므로 서버가 git을 불러 보지 않게).
- 서버는 GitCheck로 켤 때 한 번 정한다. `/api/system`에 `git`을 주고, 화면은 모든 화면 위에 "Git이 필요합니다"와 OS별 설치 방법, GIT_MISSING 안내 링크를 띄운다. 불러오기, 점검, 분석, 연결 시험, 자동 준비, 새로 받기는 409 GIT_MISSING으로 거절한다. 예제는 준비하지 않고 프로젝트의 브랜치는 비어 있다. 화면, 설정, AI 연결은 그대로 쓴다.
- `try`, `check`처럼 저장소를 바로 읽는 명령은 예전처럼 Git이 없으면 켜지 않는다.
- 설치 스크립트(윈도우)는 Git이 없어도 "지금 켤까요?"를 묻는다.
- 시험: GitCheckTest(서버), realuse.test.tsx(화면), release.yml과 windows.yml에서 Git 없는 PATH로 start를 켜 `git: false`와 불러오기의 409 GIT_MISSING을 보고, try는 여전히 막히는지 본다.
