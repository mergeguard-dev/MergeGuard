# MergeGuard 플러그인

로컬에서 켠 MergeGuard 서버에 Claude Code를 연결한다. 설치와 사용 순서는 저장소의 `docs/QUICKSTART.md`에 있다.

- `/mergeguard:setup` 내 저장소 연결(저장소 코드는 바꾸지 않고 연결 파일을 써서 등록하고 시험한다)
- `/mergeguard:rules` 요구사항을 규칙 초안으로
- `/mergeguard:check` 두 브랜치를 합치기 전에 확인

서버 주소가 기본값(`http://127.0.0.1:8080`)과 다르면 `MERGEGUARD_URL` 환경변수를 설정하고 Claude Code를 켠다.
AI는 제안만 한다. 채택과 규칙 승인은 화면이나 사람이 연 터미널에서 한다.

## 설치

```text
/plugin install mergeguard --marketplace mergeguard-dev/MergeGuard
```

Claude Code가 이 한 줄 설치를 지원하지 않는 판이면 두 줄로 나눠 입력한다.

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

플러그인은 켜져 있는 MergeGuard 서버에 붙는다. 서버를 먼저 켠다(`mergeguard start`).
