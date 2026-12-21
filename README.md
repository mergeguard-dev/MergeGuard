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

> **Status.** The repository is private until the public release planned for January 2027. The install commands below work once the release is public. Until then, install from a downloaded bundle as described in [packaging/INSTALL.md](packaging/INSTALL.md) (Korean).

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

Inputs, outputs and what has been verified are in [docs/GITHUB-ACTION.md](docs/GITHUB-ACTION.md) (Korean). The action cannot be used from other repositories while this one is private.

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
| No AI | "Generate test situations" reads only the diff and the input format. It cannot explain causes or suggest fixes |
| Claude Code | A plugin with `/mergeguard:setup`, `/mergeguard:rules`, `/mergeguard:check`. No separate paid API calls |
| Other MCP tools | Cursor, VS Code (Copilot), Gemini CLI, Codex. See [docs/MCP-CLIENTS.md](docs/MCP-CLIENTS.md) (Korean) |
| Your own AI | Connect OpenRouter, Anthropic, OpenAI, Gemini, any OpenAI-compatible endpoint, or a local model through Ollama |

Connecting an outside AI is opt-in. Nothing paid is called unless you connect a service and press the button. Keys and tokens stay in files on your machine and are never written to responses, records or logs.

## Scope and limits

- Targets are Spring Boot projects built with the Gradle Wrapper or Maven.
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
