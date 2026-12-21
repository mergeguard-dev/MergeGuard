# 다른 AI 도구에서 MergeGuard 쓰기

MergeGuard 서버는 `http://127.0.0.1:8080/mcp`에서 MCP(Streamable HTTP)로 도구를 내놓는다. 로그인이나 키가 없고 이 PC에서만 열린다. MCP를 쓸 수 있는 도구라면 이 주소를 등록해 점검 시작, 결과 읽기, 시험 입력과 규칙 초안 제안을 맡길 수 있다. 채택과 규칙 승인 도구는 없다. 그건 사람이 화면이나 터미널에서 한다. 서버도 승인 요청을 화면이나 사람이 연 터미널(서버가 작업 폴더에 둔 승인용 값을 보내는 `mergeguard approve`)에서 온 것만 받는다. 다만 셸로 사용자의 파일을 읽을 수 있는 도구는 그 값을 읽을 수 있으니, 승인 명령을 AI에게 맡기지 않는다. 자세한 것은 `server/API.md`의 "승인과 거절은 사람에게서만".

Claude Code는 플러그인(`plugin/mergeguard`)이 주소 등록과 `/mergeguard:check` 같은 명령까지 넣어 준다([QUICKSTART](QUICKSTART.md) 2번). 아래 도구들은 주소만 등록되므로 명령 대신 말로 시킨다. 예: "mergeguard로 my-shop의 feature/coupon과 feature/point를 점검해 줘."

AI 도구가 아예 없어도 된다. 화면의 "시험 상황 자동으로 만들기"와 `mergeguard check`는 AI를 쓰지 않는다. 키만 있는 경우는 화면의 "연결"에서 연결한다.

서버 포트를 바꿨다면 아래 주소의 8080도 바꾼다.

## Cursor

프로젝트의 `.cursor/mcp.json` 또는 모든 프로젝트에 쓰려면 `~/.cursor/mcp.json`.

```json
{
  "mcpServers": {
    "mergeguard": { "url": "http://127.0.0.1:8080/mcp" }
  }
}
```

## VS Code (GitHub Copilot)

작업 폴더의 `.vscode/mcp.json`. 명령 팔레트의 "MCP: Add Server"에서 HTTP를 골라도 같다.

```json
{
  "servers": {
    "mergeguard": { "type": "http", "url": "http://127.0.0.1:8080/mcp" }
  }
}
```

## Gemini CLI

`~/.gemini/settings.json` 또는 프로젝트의 `.gemini/settings.json`. Streamable HTTP는 `url`이 아니라 `httpUrl`이다.

```json
{
  "mcpServers": {
    "mergeguard": { "httpUrl": "http://127.0.0.1:8080/mcp" }
  }
}
```

## Codex CLI

`~/.codex/config.toml`.

```toml
[mcp_servers.mergeguard]
url = "http://127.0.0.1:8080/mcp"
```

`codex mcp get mergeguard`에 `transport: streamable_http`로 나오면 읽힌 것이다.

## 확인한 범위 (2026-12-21)

- 서버 쪽: Claude Code가 아닌 일반 요청(curl의 `initialize`)에 `/mcp`가 답하는 것을 확인했다.
- Codex CLI 0.165.0: 위 설정을 `streamable_http`로 읽는 것까지 확인했다(설정 파일은 바꾸지 않고 `-c` 옵션으로). 모델을 불러 도구를 실제로 쓰게 하는 것은 사용자 계정의 사용량이 들어 하지 않았다.
- Cursor, VS Code, Gemini CLI: 각 도구의 공식 문서에 적힌 형식을 옮겼고 직접 연결해 보지 않았다. 도구 판에 따라 키 이름이 다를 수 있으니 안 되면 그 도구의 문서를 본다.

형식의 출처: Cursor `cursor.com/docs/context/mcp`, VS Code `code.visualstudio.com/docs/agents/reference/mcp-configuration`, Gemini CLI `geminicli.com/docs/tools/mcp-server`, Codex `developers.openai.com/codex/config-reference`.
