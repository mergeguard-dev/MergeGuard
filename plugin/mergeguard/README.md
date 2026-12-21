# MergeGuard 플러그인

로컬에서 켠 MergeGuard 서버에 Claude Code를 연결한다. 설치와 사용 순서는 저장소의 `docs/QUICKSTART.md`에 있다.

- `/mergeguard:setup` 내 저장소 연결(저장소 코드는 바꾸지 않고 연결 파일을 써서 등록하고 시험한다)
- `/mergeguard:rules` 요구사항을 규칙 초안으로
- `/mergeguard:check` 두 브랜치를 합치기 전에 확인

서버 주소가 기본값(`127.0.0.1:8080`)과 다르면 `MERGEGUARD_URL` 환경변수를 설정하고 Claude Code를 켠다.
AI는 제안만 한다. 채택과 규칙 승인은 화면이나 사람이 연 터미널에서 한다.

## 설치

Claude Code에서 두 줄을 입력한다.

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

터미널에서는 `claude plugin marketplace add mergeguard-dev/MergeGuard` 다음 `claude plugin install mergeguard@mergeguard`다. 저장소 맨 위의 `.claude-plugin/marketplace.json`이 이 목록이다. 저장소가 비공개인 동안은 이 PC의 git이 그 저장소를 받을 수 있어야 한다(로그인한 `gh`면 된다).

플러그인은 켜져 있는 MergeGuard 서버에 붙는다. 서버를 먼저 켠다. 설치본은 `mergeguard start`, 소스 폴더는 `server/bin/mergeguard start`다. `/mcp`에 mergeguard가 connected로 보이면 된다. 서버를 나중에 켰다면 `/mcp`에서 다시 연결한다.

소스 폴더에서 고친 플러그인을 시험할 때는 `plugin/` 안의 목록(`mergeguard-local`)을 쓴다.

```text
/plugin marketplace add <MergeGuard 폴더>/plugin
/plugin install mergeguard@mergeguard-local
```

## 개인정보

플러그인은 이 PC에서 켠 MergeGuard 서버(기본 `127.0.0.1:8080`)에만 붙는다. 플러그인과 서버는 사용자의 코드나 대화를 MergeGuard 쪽으로 보내지 않는다. 자세한 것은 [docs/PRIVACY.md](../../docs/PRIVACY.md).
