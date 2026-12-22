<div align="center">

# MergeGuard

**See what the merge does before you merge.**

Git merged both branches without a conflict. Every test passed. The bug only exists in the merged result.<br>
MergeGuard builds and runs the code **before, on each branch, and after the merge** with the same input,<br>
and shows the first rule that breaks only in the merged version, with evidence.

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

English · [한국어](README.ko.md)

</div>

![A MergeGuard check on the bundled lab-booking example: four versions run, and the merged result is the only one that double-books a room](docs/images/demo.gif)

## The problem

Two people change the same notification feature.

- **Branch A** notifies students who subscribed to a department.
- **Branch B** notifies students who subscribed to a keyword.

They touched different files, so Git merges them cleanly. Each branch's tests pass. The tests of the merged code pass too. But 8 students who subscribed to both now get the same notice twice.

This is not a text conflict. It is a **feature conflict**: Git only looks at lines, and each test only checks its own feature. MergeGuard closes that gap before the merge.

## How it works

The idea is to **feed the same input to four versions and compare**.

```mermaid
flowchart LR
    BASE["before both<br>BASE"] --> A["branch A"]
    BASE --> B["branch B"]
    A --> M["merged result<br>MERGED"]
    B --> M
    M -.->|re-check after the fix| F["fixed branch<br>FIXED"]

    classDef ok fill:#1f3a2d,stroke:#3fb950,color:#e6edf3
    classDef bad fill:#4a1f1f,stroke:#f85149,color:#e6edf3
    classDef fix fill:#1f2f4a,stroke:#58a6ff,color:#e6edf3
    class BASE,A,B ok
    class M bad
    class F fix
```

1. Pick two branches. MergeGuard builds four versions: the common ancestor, branch A, branch B, and the merge of the two.
2. Each version starts in a fresh container and receives the same requests in the same order.
3. The results are read back through the app's own API.
4. Rules that a person approved beforehand judge all four versions.
5. If a rule holds on A and on B but breaks in the merged result, MergeGuard says "do not merge yet" and shows who is affected and how.
6. Give it a fixed branch and it replays the same input to confirm the violation is gone.

A rule that was already broken on one branch is reported separately, because the merge did not cause it. A build failure or an unreadable result never counts as a pass.

MergeGuard does not change the repository it checks.

## Quick start

> **Status.** Public preview. The first full release is planned for January 2027. No Release has been published in this repository yet, so the one-line install commands below do not work yet. Until then, install from source or from a bundle as described in [packaging/INSTALL.md](packaging/INSTALL.md) (Korean).

You need Git 2.38 or newer. Docker is recommended, because each version then runs in its own container. Java 21 is downloaded into the install folder if you do not have it.

**macOS and Linux**

```bash
curl -fsSL https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.sh | bash
```

```bash
mergeguard start
```

**Windows (PowerShell)**

```powershell
irm https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.ps1 -OutFile install.ps1
powershell -ExecutionPolicy Bypass -File install.ps1
```

**Homebrew** is planned (`brew install mergeguard-dev/tap/mergeguard`). The formula draft is in [packaging/homebrew](packaging/homebrew), and the tap does not exist yet.

`mergeguard start` opens `http://127.0.0.1:8080`. Click **예제로 써 보기** ("try an example") on the first screen to run a check on one of the two bundled example repositories right after installing. Nothing else needs to be set up.

To check your own Spring Boot project, paste its GitHub URL on the first screen and follow the three steps (connection file, rules, check). The walkthrough is in [docs/QUICKSTART.md](docs/QUICKSTART.md) (Korean).

## Check every pull request

Add the action to a workflow. On a pull request it checks the PR branch against its base branch without any further input.

```yaml
name: mergeguard
on:
  pull_request:

permissions:
  contents: read
  pull-requests: write   # lets the action leave a summary comment

jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with:
          fetch-depth: 0   # the common ancestor is needed
      - uses: mergeguard-dev/MergeGuard@main
        with:
          language: en
```

The repository needs two files: `mergeguard/adapter.json` (the requests to send and where to read the result) and `mergeguard/rules.json` (the rules to hold).

- If a rule breaks only in the merged result, the check fails and the PR gets a comment with the four versions and the violated rules.
- The rules come from the base branch, so a PR cannot loosen its own rules to pass.
- A rule file that was reviewed and merged counts as approved. Nobody has to click in CI.
- Run it on `pull_request`. The action refuses to run on `pull_request_target`, because it builds and runs the PR's code.
- `@main` installs the latest released bundle, not the tip of `main`. Use `version: source` to build from source.

Inputs, outputs and what has been verified are in [docs/GITHUB-ACTION.md](docs/GITHUB-ACTION.md) (Korean).

## Bundled examples

| Example | The two branches | What breaks only after the merge |
|---|---|---|
| Notice alerts | department subscription, keyword subscription | students subscribed to both get the same notice twice |
| Lab booking | extend a booking, make a new booking | two bookings of the same room overlap by 10 minutes |

![Result screen of the notice example: after the merge, 8 students receive the same notice twice](docs/images/result-notice.png)

Every number on the screen is read or computed from the run record and the input file. No demo values are hard-coded.

## Where AI fits

AI **proposes**. It never judges.

- Test inputs, connection-file drafts and rule drafts can come from AI.
- The verdict comes from a checker that is independent of the AI and applies the approved rules.
- Approving a rule or accepting a proposal is done by a person, on the screen or in the terminal.

You can use MergeGuard with no AI at all. The options:

| Option | What it is |
|---|---|
| No AI | Write the connection file in "화면에서 직접 쓰기" ("Write it here") on the project screen and try it with "이 브랜치로 연결 시험" ("Try on this branch"). Add rules with the "양식으로 규칙 쓰기" ("Rule form") form. "Generate test situations" reads only the diff and the input format. It cannot explain causes or suggest fixes |
| Claude Code | A plugin with `/mergeguard:setup`, `/mergeguard:rules`, `/mergeguard:check`. No separate paid API calls. Install it as shown below |
| Other MCP tools | Cursor, VS Code (Copilot), Gemini CLI, Codex. See [docs/MCP-CLIENTS.md](docs/MCP-CLIENTS.md) (Korean) |
| Connected AI | Install the free local model, or connect an AI you already have, on the **연결** ("Connect") screen. Then "ask the connected AI" on the check screen proposes test situations |

The Connect screen lists, from the top:

1. **Use a free model** (one button, "무료 모델 설치하고 연결")
2. **Use Claude Code**. It checks whether Claude Code is on this machine and shows how to use it, or how to install it
3. **Sign in with OpenRouter**

Connecting with an Anthropic, OpenAI or Gemini key, or with any OpenAI-compatible endpoint, is folded under **고급: API 키로 직접 연결** ("Advanced: connect with an API key"). MergeGuard never asks for or uses your Claude login. Claude Code is used from inside your own Claude Code, through the plugin commands.

Connecting an outside AI is opt-in. Nothing paid is called unless you connect a service and press the button. Keys and tokens stay in files on your machine and are never written to responses, records or logs. What leaves your machine, and when, is listed in [docs/PRIVACY.md](docs/PRIVACY.md) (Korean).

### Claude Code plugin

Start MergeGuard first (`mergeguard start`), then type in Claude Code:

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

`/mcp` should show `mergeguard` as connected. If the server runs on another address, set `MERGEGUARD_URL` before starting Claude Code. More in [plugin/mergeguard/README.md](plugin/mergeguard/README.md) (Korean).

### The free local model

"무료 모델 설치하고 연결" downloads `qwen2.5-coder:1.5b` (about 1GB) and connects it. No account, no key, and your code never leaves the machine. It is a small model, so its proposals are weak: some do not match the input format, and on the examples it did not find the inputs that expose the conflict. You can pick the larger `qwen2.5-coder:7b` (about 4.7GB, slower) under "받을 모델" on the connect screen.

The model runs on [Ollama](https://ollama.com). If Ollama is not running, the installed build downloads it with the same click:

- **Windows** downloads 1.8GB that unpacks to 2.3GB. Keep about 7GB free while it downloads.
- **macOS** downloads 0.2GB.
- **Linux** downloads 1.8GB, but only if `zstd` is installed. Without `zstd`, install and start Ollama yourself.
- A server started from the source folder never downloads Ollama. Install and start it yourself.

Only files with a pinned version and sha256 are downloaded, and a download that grows past the pinned size is stopped and deleted. If the connection drops, the download resumes where it stopped. If the disk fills up, the Connect screen says how much space is free, how much it needs, and what to clear; press the button again after freeing space and it continues. Nothing is installed system-wide: Ollama is unpacked into `data/ollama` in the work folder. Delete that folder to remove it.

MergeGuard starts and stops the Ollama it downloaded:

- If the free model is connected, Ollama starts together with MergeGuard.
- It stops as soon as you press "AI 없이 쓰기" ("Use without AI") on the Connect screen or switch to another AI.
- An Ollama you installed and started yourself is never stopped by MergeGuard.
- To turn off downloading and starting Ollama entirely, start with `mergeguard start --mergeguard.local-runtime=off` or set `MERGEGUARD_LOCAL_RUNTIME=off`.

If another AI is already connected, MergeGuard asks before switching.

### Connect an AI with environment variables

On a server or in CI, where nobody clicks the Connect screen, set `MERGEGUARD_AI_API_KEY` (and optionally `MERGEGUARD_AI_PROVIDER`, `MERGEGUARD_AI_MODEL`) before `mergeguard start`. The provider is picked from the key's shape: an Anthropic key (`sk-ant-…`) uses Claude, an OpenAI key (`sk-…`, `sk-proj-…`) uses GPT (`gpt-5-nano` by default), `sk-or-…` uses OpenRouter and `AIza…` uses Gemini. Set `MERGEGUARD_AI_PROVIDER` to override it. `MERGEGUARD_AI_MAX_TOKENS` caps the length, and so the cost, of each Claude or OpenAI answer. A connection made on the Connect screen takes precedence; the key field there picks the service the same way, and you can change it. All variables are listed in [.env.example](.env.example). The key is never shown on screen or written to logs; each Claude or OpenAI call logs only its token counts.

The `screen-e2e-claude` workflow uses this to run the whole AI path on the real screen with the Claude or OpenAI API, nightly and on manual runs only, with the cheapest model of that service by default. It reads the repository secret `AI_API_KEY` and skips when the secret is not set.

## Scope and limits

- Targets are Spring Boot projects built with the Gradle Wrapper or Maven. In a multi-module repository the build runs from the top folder and the runnable jar is found in a module folder; if there is more than one, name it with `artifact` in the adapter file. When a build or start fails, the connection test says what to do next (Java version, compile error, team tests, dependency download, missing database or settings).
- One input per check. Passing one input does not prove other inputs are safe.
- MergeGuard checks approved rules. It does not find problems nobody wrote a rule for.
- The app under check runs in a container without outside network access. Its build and its own tests run on your machine with the repository's build tool.
- Without Docker, MergeGuard can run the app as a local process ("weak isolation") after asking once. Use that only on repositories you trust.
- The server accepts requests from this machine only (`localhost`, `127.0.0.1`).
- The user interface, the command output and most documents are in Korean for now.

## Build from source

You need Java 21 and Node 20 or newer.

```bash
server/bin/mergeguard start
```

Run the tests per module:

```bash
(cd backend && ./gradlew test)
(cd runner && ./gradlew test)
(cd inputgen && ./gradlew test)
(cd server && ./gradlew test)
(cd web && npm install && npm run fixtures && npm test)
```

| Folder | What it holds |
|---|---|
| [backend/](backend) | The verdict module: notice, booking and user-defined rules. Rules live only here |
| [runner/](runner/README.md) | Builds and runs the four versions and collects what they did |
| [server/](server/README.md) | HTTP API and the `mergeguard` command. API reference: [server/API.md](server/API.md) |
| [web/](web/README.md) | The React screen that compares the results |
| [inputgen/](inputgen/README.md) | Imports AI-proposed inputs, generates random inputs, runs batches |
| [plugin/](plugin/mergeguard/README.md) | The Claude Code plugin |
| [lab/](lab) | Scripts that create the example Spring Boot repositories |
| [packaging/](packaging) | The install bundle, install scripts and the GitHub Action's helpers |

Built with Java 21, Spring Boot, Gradle, JUnit, React, TypeScript, Vite and Docker.

## Contributing

Work happens on feature branches and lands on `main` through pull requests. The rules are in [CONTRIBUTING.md](CONTRIBUTING.md) (Korean).

MergeGuard started as a team project for the Keimyung University AI+X Winter Challenge 2027 (team 장복이들).

## License

[MIT](LICENSE). The install bundle also contains third-party libraries such as Spring Boot, Jackson and React under their own licenses, mostly Apache License 2.0 and MIT. The list and the license texts are in the bundle's `THIRD_PARTY_NOTICES` file.
