# 개인정보와 데이터

> 초안(2026-12-22). 공개 전에 김수빈이 검토한다.

MergeGuard는 사용자의 PC에서 도는 프로그램이다. MergeGuard를 만든 사람들이 운영하는 서버는 없고, MergeGuard는 사용자의 코드, 점검 결과, 사용 기록을 만든 사람들에게 보내지 않는다. 사용 통계도 모으지 않는다.

## 이 PC에 남는 것

- 등록한 저장소의 복사본, 점검 기록, 연결 파일과 규칙은 작업 폴더(기본 `~/.mergeguard`)에 둔다.
- 연결한 AI의 키와 GitHub 로그인 토큰도 이 PC의 파일에만 둔다. 응답, 기록, 로그에 쓰지 않는다.
- 지우려면 작업 폴더와 설치 폴더를 지운다.

## 밖으로 나가는 것

사용자가 켜거나 누른 것만 밖으로 나간다.

| 언제 | 어디로 | 무엇이 |
|---|---|---|
| GitHub 저장소 주소를 넣어 불러올 때 | GitHub | 그 저장소를 받는 요청. 로그인했으면 그 토큰 |
| "연결"에서 GitHub 로그인을 할 때 | GitHub | OAuth 로그인 |
| 외부 AI를 연결하고 AI 기능을 누를 때 | 사용자가 고른 서비스(OpenRouter, Anthropic, OpenAI, Gemini, 사용자가 적은 주소) | 그 기능에 필요한 코드 일부, 두 브랜치의 변경, 입력 형식. 그 서비스의 개인정보 정책을 따른다 |
| 무료 모델을 받을 때 | Ollama와 모델 파일을 내려주는 곳 | 파일을 받는 요청. 모델은 이 PC에서 돌고 코드는 밖으로 나가지 않는다 |
| 설치할 때 | GitHub Releases, Eclipse Temurin 배포처 | 설치 파일을 받는 요청 |
| 점검을 처음 돌릴 때(Docker로 격리할 때) | Docker Hub | 앱을 띄울 이미지(기본 `eclipse-temurin:21-jre`)를 받는 요청. 이 PC에 이미 있으면 받지 않는다. 연결 파일 `services`의 이미지(DB 등)는 MergeGuard가 받지 않고, 사용자가 `docker pull`로 직접 받는다 |
| 점검 대상 앱을 빌드할 때 | 그 저장소의 빌드 설정이 정한 곳(Gradle 배포판, Maven Central 같은 저장소) | 그 저장소의 Gradle Wrapper나 Maven이 Gradle 자체와 의존성을 받는 요청. 무엇을 어디서 받을지는 MergeGuard가 아니라 그 저장소의 빌드 파일이 정한다. 빌드는 이 PC에서 돈다 |

## Claude Code 플러그인

플러그인은 이 PC의 MergeGuard 서버(`http://127.0.0.1:8080/mcp`, 주소는 `MERGEGUARD_URL`로 바꿀 수 있다)에만 붙는다. Claude Code가 그 도구로 읽은 코드와 결과는 Claude Code와 사용자의 대화에 들어가고, 그 뒤는 Claude Code(Anthropic)의 정책을 따른다. MergeGuard는 Claude 로그인을 받거나 쓰지 않는다.

## GitHub Action

Action은 그 워크플로를 돌리는 GitHub Actions 러너 안에서만 돈다. 결과는 그 실행의 요약과(켜 두었으면) 그 PR의 댓글에 남는다.

## 문의

[GitHub Issues](https://github.com/mergeguard-dev/MergeGuard/issues)
