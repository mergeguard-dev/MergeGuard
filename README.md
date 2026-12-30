<div align="center">

**English** · [한국어](README.ko.md)

# MergeGuard

**See what the merge does before you merge.**

Git merged both branches without a conflict. Every test passed. The bug only exists in the merged result.<br>
MergeGuard builds and runs the code **before, on each branch, and after the merge** with the same input,<br>
and shows the first rule that breaks only in the merged version, with evidence.

Keimyung University AI+X WINTER CHALLENGE 2027 · team 장복이들

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

</div>

> This README comes in English and Korean, with the same sections and the same content. Switch with the link at the top.

![A MergeGuard check on the bundled lab-booking example: four versions run, and the merged result is the only one that double-books a lab](docs/images/demo.gif)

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

> **Status.** Public preview. The first full release is planned for January 2027. The commands below install the latest version on the [Releases](https://github.com/mergeguard-dev/MergeGuard/releases) page.

You need Git 2.38 or newer. Docker is recommended, because each version then runs in its own container. Java 21 is downloaded into the install folder if you do not have it (Eclipse Temurin, with a pinned version and sha256).

**macOS and Linux**

```bash
curl -fsSL https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.sh | bash
```

```bash
mergeguard start
```

**Windows (PowerShell)**

```powershell
irm https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.ps1 -OutFile "$env:TEMP\mergeguard-install.ps1"
powershell -ExecutionPolicy Bypass -File "$env:TEMP\mergeguard-install.ps1"
$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"
```

The third line lets this same window run `mergeguard start` right away; new windows pick up the PATH change on their own. The script is saved to your temp folder, so running from an administrator window (which opens in `C:\Windows\System32`) leaves nothing there.

On Windows you can keep using the same window even if you just installed Git. Other ways to install, such as from a downloaded bundle, and what was and was not verified on Windows, are in [packaging/INSTALL.en.md](packaging/INSTALL.en.md).

**Homebrew** is planned (`brew install mergeguard-dev/tap/mergeguard`). The formula draft is in [packaging/homebrew](packaging/homebrew), and the tap does not exist yet.

`mergeguard start` opens `http://127.0.0.1:8080` in your browser. Click **예제로 써 보기** ("try an example") on the first screen to run a check on one of the two bundled example repositories right after installing. Nothing else needs to be set up.

To check your own Spring Boot project, paste its GitHub URL on the first screen and follow the three steps (connection file, rules, check). The walkthrough, plugin setup, and settings for apps that need a login or a database are in [docs/QUICKSTART.en.md](docs/QUICKSTART.en.md).

**If Docker is off**, MergeGuard can run the app under check as a process on your machine instead of in a container ("weak isolation"). In weak isolation the app reaches your network and your files directly, and its resource use is not limited. **Use it only on repositories you trust.** Check code from others, or code you do not know, with Docker on. MergeGuard asks once whether weak isolation is OK: in the terminal when you run `mergeguard start`, or, if you did not answer there, in the notice at the top of the screen. Until you confirm, no check is accepted and no app is started. The answer is remembered on this machine (`~/.mergeguard/data/weak-isolation.json`) and can be undone with "확인 취소" ("cancel confirmation") on the screen. When started from a script or CI rather than a terminal, MergeGuard does not ask and does not switch to weak isolation. There it uses weak isolation only if you pass the option yourself, as in `mergeguard start --mergeguard.isolation=process`.

## On screen

### Start from your repository

Paste a GitHub repository URL on the first screen and MergeGuard clones it to this machine and registers it. It never changes the cloned repository or pushes anywhere. The address can be pasted as it is from the browser or from git: `github.com/owner/repo`, `git@github.com:owner/repo.git`, and URLs ending in `/tree/main` or `/pull/12` all work. If the repository is not one MergeGuard can check yet (no Gradle Wrapper or Maven build at the top level, or not a Spring Boot project), the screen says why right after loading and offers to delete the local copy.

![The first screen: load a GitHub repository by URL](docs/images/home.png)

On the first start a step-by-step guide (`#/start`) comes up once. It walks through GitHub sign-in (only for private repositories), connecting an AI (optional), loading a repository, approving the connection file and rules, and the first check. It shows how far you are and where to click next. You can open it again from "도움말" ("Help") in the top menu. The Help screen (`#/help`) starts with the concepts (what the connection file is, the five kinds of rule, which repositories work, how to read a result) and common questions, with the per-error guides folded below. "How-to videos" (`#/howto`) lets you pick a task and watch only that part as a 5 to 41 second video. The 23 videos ship with the installed build, so they play offline; to watch without installing, open [the how-to videos on the demo site](https://mergeguard-dev.github.io/MergeGuard/#/howto). The same list is in [docs/HOWTO.md](docs/HOWTO.md) (Korean).

The top bar has a language switch (한 / EN). It follows your browser language the first time and remembers your choice. English currently covers the menu, the getting-started guide, Help and the text of the how-to videos; the other screens and the error guides are still in Korean.

When something fails, the error shows one line of cause and a "해결 방법 보기" ("How to fix") link to that error's guide (`#/help/errors/<code>`). The guide says why it happened, what to do (for macOS, Windows and Linux), and offers a shortcut button. Terminal commands print the same guide under the error. Guides are fixed text, so they show without AI and even when the server is off. If no AI is connected, or it does not answer, MergeGuard does not stop: it continues on the path that needs no AI.

### Three steps to prepare a check

A loaded repository is prepared in order: connection file, rules, check. The connection file lists the requests to send to all four versions and where to read the results. Rules are drafted by Claude or written by a person, and **only rules a person approved** are used for the verdict. After approving or rejecting a rule you can still undo the decision ("승인 취소", "Undo approval"), edit it and submit it again ("고치기", "Edit"), or delete it ("지우기", "Delete") from the rule list. An edited rule goes back to a draft, so it must be approved again before it is used.

If an AI is connected, "AI에게 준비 맡기기" ("Let AI prepare") on this screen returns a connection-file draft and rule candidates in one click. The server reads the source and hands it to the connected AI, starts both branches to try the draft, and asks the AI to fix it if the try fails. One click calls the AI up to 4 times, so a paid service may charge that much, and the app from that repository runs on your machine with an AI draft that no person has read yet. Both points are written right above the button. Press it only on repositories you trust. No plugin or terminal is needed: your job is to read and approve the drafts. Preparing with Claude Code, or writing everything yourself, still works.

![The project screen: preparation status in the order connection file, rules, check](docs/images/prepare.png)

### Check results

The result screen shows, in order, which version broke first, what went wrong for whom, and whether it is gone after the fix. Below is the lab-booking example: one branch extends an existing booking by 10 minutes, the other accepts new bookings, and after the merge two bookings of the same lab overlap by 10 minutes.

![Result screen of the lab-booking example: after the merge, two bookings of the same lab overlap by 10 minutes](docs/images/result-booking.png)

If a check takes too long or you picked the wrong branch, stop it with "점검 취소" ("Cancel check") on the result screen. MergeGuard ends the running build and app and removes the containers and temporary folders that check created. Pressing Ctrl+C on `mergeguard check` in a terminal does the same. A cancelled check stays in the history as "취소함" ("Cancelled") with no verdict, and it is never counted as a pass.

Every number on the screen is read or computed from the run record and the input file. No demo values are hard-coded.

### Several inputs in one check

Put inputs into "입력 여러 개로 한 번에 점검" (Check several inputs at once) on the check screen. They run one after another, and one screen shows the result of each input together with the overall result. If any input violates a rule the overall result is a violation, and if any input could not be judged the overall result is inconclusive, not "no problem". Each input is judged the same way as in a single-input check. All inputs run on the commits the branches had when the check was accepted, each commit is built once and the build is reused, and the app is started fresh for every input.

An input that found a violation, or one you always want checked, can be saved to the project with "이 입력을 늘 돌릴 상황으로 저장" (Save this input as a situation to always run) on the result screen. The next check can take all saved situations at once.

```bash
mergeguard check my-shop feature/coupon feature/point --inputs cases/     # every .json in the folder
mergeguard check my-shop feature/coupon feature/point --input a.json --input b.json
mergeguard check my-shop feature/coupon feature/point --saved             # every saved situation
```

The exit code follows the overall result (0 all inputs pass, 1 any violation, 2 Git conflict, 3 some input could not be judged). `mergeguard export` also writes the saved situations to `mergeguard/inputs/`, and the GitHub Action runs every input in that folder.

## Bundled examples

On the first start the installed build unpacks the notice-alert and lab-booking example repositories into the work folder (`~/.mergeguard/data/examples`). "예제로 써 보기" ("try an example") on the first screen runs them right after installing.

| Example | The two branches | What breaks only after the merge |
|---|---|---|
| Notice alerts | department subscription, keyword subscription | students subscribed to both get the same notice twice |
| Lab booking | extend a booking, make a new booking | two bookings of the same lab overlap |
| Shop, stockroom | lab repositories | show how to connect your own project |

![Result screen of the notice example: after the merge, 8 students receive the same notice twice](docs/images/result-notice.png)

The installed build contains the notice and booking examples. The shop and stockroom examples are created outside the product folder with the scripts in [lab/](lab) and then registered (see "Try it with an example first" in [docs/QUICKSTART.en.md](docs/QUICKSTART.en.md)).

## Where AI fits

AI **proposes**. It never judges.

- Test inputs, connection-file drafts and rule drafts can come from AI.
- The verdict comes from a checker that is independent of the AI and applies the approved rules.
- Approving a rule or accepting a proposal is done by a person, on the screen or in the terminal.

You can use MergeGuard with no AI at all. The options are below; **[docs/AI-SETUP.md](docs/AI-SETUP.md) walks through each one step by step**, from creating a key to disconnecting it.

| Option | What it is |
|---|---|
| No AI | Write the connection file with the "화면에서 직접 쓰기" ("Write it here") form on the project screen. Pick from the API addresses found on every branch and the body fields, input format and example input are filled in with them; only items the form does not cover are written as JSON. The login request and headers, and the database and environment variables to start next to the app, are filled in on the form too (what the build files and settings files show is suggested first). Try it with "이 브랜치로 연결 시험" ("Try on this branch"), which shows the tables it read. Add rules with the "양식으로 규칙 쓰기" ("Rule form") form, picking field names from what the trial saw. "시험 상황 자동으로 만들기" ("Generate test situations") reads only the diff and the input format. It cannot read what the code means, so it gives no causes and no fixes. The violation and the records of each version are still shown as they are |
| Claude Code | The plugin commands below. No separate paid API calls: they run inside Claude Code |
| Other MCP tools | Cursor, VS Code (Copilot), Gemini CLI, Codex. See [docs/MCP-CLIENTS.md](docs/MCP-CLIENTS.md) (Korean) |
| Connected AI | Install the free local model, or connect an AI you already have, on the **연결** ("Connect") screen. Then "연결한 AI에게 맡기기" ("Ask the connected AI") on the check screen proposes test situations. On the result screen of a check that found a violation, "AI에게 원인 묻기" ("Ask the AI for the cause") explains where the two changes meet and break the rule; the server looks up the evidence the AI gives (quoted code, row counts in the records) in the repository and the records itself and marks whether it matches. On the rule form, "이 문장으로 AI에게 초안 맡기기" ("Let the AI draft a rule from this sentence") turns a sentence you typed into a rule draft. A draft is not used for verdicts until a person reads and approves it, and the verdict comes from the run, not from the AI's explanation. After an explanation, "AI에게 수정안 받기" ("Get a fix from the AI") attaches a proposed change to the merged code. A new branch is created only when you read the change and adopt it, and whether the violation is gone is shown by checking that branch again with the same input |

The Connect screen lists, from the top:

1. **Use a free model** (one button, "무료 모델 설치하고 연결")
2. **Use Claude Code**. It checks whether Claude Code is on this machine and shows how to use it, or how to install it
3. **Sign in with OpenRouter**

Connecting with an Anthropic, OpenAI or Gemini key, or with any OpenAI-compatible endpoint, is folded under **고급: API 키로 직접 연결** ("Advanced: connect with an API key"). From 0.11.1, saving a key immediately sends one short message to check that the service answers, and shows the reason instead of "연결됨" ("Connected") if it does not (in 0.11.0, press "연결 시험" yourself). MergeGuard never asks for or uses your Claude login. Claude Code is used from inside your own Claude Code, through the plugin commands.

Connecting an outside AI is opt-in. Nothing paid is called unless you connect a service, and even then only when you press the button. Keys and tokens stay in files on your machine and are never written to responses, records or logs. What leaves your machine, and when, is listed in [docs/PRIVACY.en.md](docs/PRIVACY.en.md).

To load a private repository by URL, sign in to GitHub on the Connect screen. GitHub OAuth apps have no read-only scope, so MergeGuard asks for `repo`, but the token is stored only on this machine and used only to clone and refresh the repository. Public repositories, or a machine whose git is already signed in, do not need it.

### Claude Code plugin

| Command | What it does |
|---|---|
| `/mergeguard:setup` | Reads the repository's API and both branches, writes a connection-file draft, and tries it once |
| `/mergeguard:rules` | Turns requirements into rule drafts |
| `/mergeguard:check` | Checks two branches before they are merged |

Start MergeGuard first (`mergeguard start`), then type in Claude Code:

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

`/mcp` should show `mergeguard` as connected. If the server runs on another address, set `MERGEGUARD_URL` before starting Claude Code. More in [plugin/mergeguard/README.md](plugin/mergeguard/README.md) (Korean).

### The free local model

"무료 모델 설치하고 연결" downloads `qwen2.5-coder:1.5b` (about 1GB) and connects it. No account, no key, and your code never leaves the machine. It is a small model, so its proposals are weak: some do not match the input format, and on the examples it did not find the inputs that expose the conflict. For that reason, with the free model the server builds the connection-file draft from the source itself, and offers conditions that held in both branches' tests as rule candidates. You can pick the larger `qwen2.5-coder:7b` (about 4.7GB, slower) under "받을 모델" ("Model to download") on the Connect screen.

The model runs on [Ollama](https://ollama.com). If Ollama is not running, the installed build downloads it with the same click:

- **Windows** downloads 1.8GB that unpacks to 2.3GB. Keep about 7GB free while it downloads.
- **macOS** downloads 0.2GB.
- **Linux** downloads 1.8GB, but only if `zstd` is installed. Without `zstd`, install it with `sudo apt install zstd` (`sudo dnf install zstd` on Fedora), or install and start Ollama yourself. From 0.11.1, the Connect screen shows this command, and the button appears once you install it and press "다시 확인" ("Check again").
- A server started from the source folder never downloads Ollama. Install and start it yourself.

Only files with a pinned version and sha256 are downloaded, and a download that grows past the pinned size is stopped and deleted. If the connection drops, the download resumes where it stopped. If the disk fills up, the Connect screen says how much space is free, how much it needs, and what to clear; press the button again after freeing space and it continues. Nothing is installed system-wide: Ollama is unpacked into `data/ollama` in the work folder. Delete that folder to remove it.

MergeGuard starts and stops the Ollama it downloaded:

- If the free model is connected, Ollama starts together with MergeGuard.
- It stops as soon as you press "AI 없이 쓰기" ("Use without AI") on the Connect screen or switch to another AI.
- An Ollama you installed and started yourself is never stopped by MergeGuard.
- To turn off downloading and starting Ollama entirely, start with `mergeguard start --mergeguard.local-runtime=off` or set `MERGEGUARD_LOCAL_RUNTIME=off`.

If another AI is already connected, MergeGuard asks before switching.

### Connect an AI with environment variables

On a server or in CI, where nobody clicks the Connect screen, set `MERGEGUARD_AI_API_KEY` (and optionally `MERGEGUARD_AI_PROVIDER`, `MERGEGUARD_AI_MODEL`) before `mergeguard start`. The provider is picked from the key's shape: an Anthropic key (`sk-ant-…`) uses Claude, an OpenAI key (`sk-proj-…`, `sk-svcacct-…`, `sk-admin-…`) uses GPT (`gpt-5-nano` by default), `sk-or-…` uses OpenRouter and `AIza…` uses Gemini. A key of any other shape, including a bare `sk-…` (several companies use it), is not guessed: MergeGuard refuses to start until you set `MERGEGUARD_AI_PROVIDER`, so the key never goes to the wrong company. Set `MERGEGUARD_AI_PROVIDER` to override the guess too. `MERGEGUARD_AI_MAX_TOKENS` caps the length, and so the cost, of each Claude or OpenAI answer. A connection made on the Connect screen takes precedence; the key field there picks the service the same way, asks you to choose when it can't tell, and lets you change it. The key is not passed to the build or run of the app being checked. All variables are listed in [.env.example](.env.example). The key is never shown on screen or written to logs; each Claude or OpenAI call logs only its token counts.

The `screen-e2e-claude` workflow uses this to run the whole AI path on the real screen with the Claude or OpenAI API, nightly and on manual runs only, with the cheapest model of that service by default. It reads the repository secret `AI_API_KEY` and skips when the secret is not set.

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
      - uses: actions/checkout@v5
        with:
          fetch-depth: 0   # the common ancestor is needed
      - uses: mergeguard-dev/MergeGuard@v0.16.0
        with:
          language: en     # language of the summary comment: en (default) or ko
```

The repository needs two files: `mergeguard/adapter.json` (the requests to send and where to read the result) and `mergeguard/rules.json` (the rules to hold). If you already set the project up on your machine, `mergeguard export <project id> --workflow` writes both files and this workflow into the repository folder, with only the rules you approved. The project screen offers the same files under "CI용 파일 받기" (get the CI files).

- If a rule breaks only in the merged result, the check fails and the PR gets a comment with the four versions and the violated rules.
- The rules come from the base branch, so a PR cannot loosen its own rules to pass.
- A rule file that was reviewed and merged counts as approved. Nobody has to click in CI.
- With a merge queue, add `merge_group` to the triggers: the PR is checked against the PRs ahead of it in the queue. Checking against other open PRs is an optional extra job. Both from 0.16.0; see the guide.
- Run it on `pull_request`. The action refuses to run on `pull_request_target`, because it builds and runs the PR's code.
- Pin a release tag such as `@v0.16.0`. A moving `@v0` tag follows the newest 0.x release, starting with 0.11.1. `@main` works too, but it runs the action steps from `main` with the latest released bundle, not the tip of `main`. Use `version: source` to build from source.

Inputs, outputs and what has been verified are in [docs/GITHUB-ACTION.en.md](docs/GITHUB-ACTION.en.md).

## Scope and limits

- Targets are Spring Boot projects built with the Gradle Wrapper or Maven. In a multi-module repository the build runs from the top folder and the runnable jar is found in a module folder; if there is more than one, name it with `artifact` in the adapter file. When the project itself sits in a subfolder of the repository, choose that folder in the adapter form (it is saved as `projectDir`) and the build runs there. When a build or start fails, the connection test says what to do next (Java version, compile error, team tests, dependency download, missing database or settings). MergeGuard does not change the repository it checks.
- One check can run several inputs (up to 20). A pass means the inputs you gave showed no problem; it does not prove that inputs you did not give are safe.
- MergeGuard checks approved rules. It does not find problems nobody wrote a rule for.
- A rule is one of seven fixed kinds. A rule can carry conditions so that it looks at some rows only (`where`, "paid orders only"), and two tables can be compared item by item (`compare`, "ordered quantity per product stays within that product's stock"). Computed values such as ratios and day counts, conditions that filter rows by a value in another table, references between rows of one table, and change over time cannot be written as a rule yet. The format is in [docs/QUICKSTART.en.md](docs/QUICKSTART.en.md).
- A request that succeeds on a branch but is refused after the merge (200 becomes 403) is a violation when a "request must succeed" rule covers it. Without such a rule MergeGuard points it out, and if the refusal is neither listed in `accept` in the connection file nor confirmed as expected, the result is inconclusive instead of a pass.
- A request that the input itself makes the app refuse, such as an order for more than the stock, does not stop the check when every version that received it refused it the same way. The check runs to the end, and the result notes that the request was refused in every version and shows the app's answer. If the versions answer differently, or the response is a 404, a 5xx or a 401 (not logged in), the result is still inconclusive with an environment error.
- The repository's own tests are not part of the verdict. But when they fail only in the merged result, the result screen and the terminal say "규칙 위반 없음, 확인 필요" (no rule broken, needs a look) instead of "문제 없음" (no problem). The verdict and the exit code stay the same.
- When a check cannot finish, the reason is reported separately. Docker being off and Docker being on but unable to download the runtime image (Docker Hub pull limit, offline, proxy) get different guidance. The runtime image is pinned by digest, so Intel and Apple Silicon machines get the same build. You can download it ahead of time with `docker pull eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b`.
- The app under check runs in a container without outside network access. Inside the container it runs as a non-root user with all Linux capabilities dropped, and it cannot gain new privileges while running (`--user`, `--cap-drop ALL`, `--security-opt no-new-privileges`, read-only root). Database containers started next to it keep only the five capabilities they need to start. Its build and its own tests run on your machine with the repository's build tool.
- Only synthetic data and mock notifications are used. No real mail, text message or push notification is sent.
- The server accepts requests from this machine only (`localhost`, `127.0.0.1`). Requests that other sites send through your browser are refused, and requests that handle keys or tokens are accepted only from the MergeGuard screen.
- AI keys and GitHub tokens are stored only in files on this machine. They are never written to responses, records or logs.
- Evaluation answer data, secrets and submission documents are not kept in this repository.
- Most screens and the command output are in Korean for now. In English: this README, the install, quick start, AI setup and GitHub Action guides, the menu, getting-started guide and Help screen (language switch in the top bar), and the action's PR comment (`language: en`). The other documents are Korean only.

## Build from source and tests

You need Java 21 and Node 20 or newer, in addition to the requirements above.

```bash
server/bin/mergeguard start
```

This builds the runner, the server and the screens, then starts them. Open `http://127.0.0.1:8080` in your browser.

Run the tests per module, each in its own folder:

```bash
(cd backend && ./gradlew test)
(cd runner && ./gradlew test)
(cd inputgen && ./gradlew test)
(cd server && ./gradlew test)
(cd web && npm install && npm run fixtures && npm test)
```

A new error code needs its cause, steps and shortcut in `server/src/main/resources/guides.json`. The screens and the terminal commands both use that one file. If a code has no guide, the server's `GuidesTest` and the screen's `guides.test.tsx` fail.

Scripts that run all four versions end to end with Docker are `runner/verify-m2.sh`, `runner/verify-booking.sh` and `server/verify-server.sh`. Their logs go to each module's `evidence/` folder.

```mermaid
flowchart TB
    subgraph user["You"]
        WEB["web<br>result comparison screen"]
        PLUGIN["plugin<br>Claude Code commands"]
    end
    SERVER["server<br>HTTP API, mergeguard command"]
    RUNNER["runner<br>builds and runs four versions"]
    BACKEND["backend<br>rule verdicts"]
    INPUTGEN["inputgen<br>input generation and evaluation"]
    REPO[("repository under check<br>Docker container")]

    WEB --> SERVER
    PLUGIN --> SERVER
    SERVER --> RUNNER
    RUNNER --> BACKEND
    RUNNER --> REPO
    INPUTGEN --> RUNNER
    INPUTGEN --> BACKEND
```

| Folder | What it holds |
|---|---|
| [backend/](backend) | The verdict module: notice, booking and user-defined rules |
| [runner/](runner/README.md) | Builds and runs the four versions and collects what they did |
| [server/](server/README.md) | The HTTP API that the screens and the plugin call, and the `mergeguard` command. API reference: [server/API.md](server/API.md) |
| [web/](web/README.md) | The React screen that compares the results |
| [inputgen/](inputgen/README.md) | Imports AI-proposed inputs, generates random inputs, runs and tallies batches per method |
| [plugin/](plugin/mergeguard/README.md) | The Claude Code plugin |
| [lab/](lab) | Scripts that create the example Spring Boot repositories |
| [examples/](examples/README.md), [prompts/](prompts) | Input schema, example inputs, and the prompts for input generation |
| [docs/](docs) | Plan, verdict contract, evaluation method, quick start |
| [records/](records), [runs/](runs) | AI usage log, decision log, run records and screenshots |
| [packaging/](packaging) | The install bundle, install scripts and the GitHub Action's helpers |

Verdict rules live only in `backend/`. The runner and the server use them and never reimplement them.

Built with Java 21, Spring Boot, Gradle, JUnit, React, TypeScript, Vite and Docker.

## Contributing

Do not commit to `main` directly. Create a feature branch such as `feature/server-repo-import`, commit as `feat(server): ...`, and merge through a pull request. The rules are in [CONTRIBUTING.md](CONTRIBUTING.md) (Korean).

Progress is in [STATUS.md](STATUS.md), and the working rules for Claude Code are in [CLAUDE.md](CLAUDE.md) (both Korean).

## License

Released under the [MIT License](LICENSE). Anyone may use, change and redistribute it as long as the copyright notice and the license text are kept. There is no warranty.

The install bundle also contains other people's libraries, such as Spring Boot, Jackson and React, under their own licenses, mostly Apache License 2.0 and MIT. The list and the license texts are in the bundle's `THIRD_PARTY_NOTICES` file. That file is built from the files that actually went into the bundle, and the bundle is not built if any library's license could not be confirmed.
