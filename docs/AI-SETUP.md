**English** · [한국어](AI-SETUP.ko.md)

# Connecting AI, step by step

MergeGuard works end to end without AI. AI only **proposes** connection-file drafts, rule candidates and test inputs. Whether a merge is safe is decided by a checker that is independent of the AI and applies the approved rules. Anything AI proposes is used only after a person reads and approves it.

There are five ways to use AI. Pick one.

| Way | When | Cost | Where your code goes |
|---|---|---|---|
| [1. Free model](#1-free-model-one-button) | You have no key and no account | None | Nowhere (runs on this machine) |
| [2. Claude Code](#2-claude-code-your-own-subscription) | You already use Claude Code or have a Claude plan | Your Claude plan | Anthropic |
| [3. Your own API key](#3-your-own-api-key-claude-or-openai) | You have, or can create, a Claude or OpenAI API key | Pay per use, your account | The key's company (Anthropic or OpenAI) |
| [4. No AI](#4-no-ai-screen-forms) | You don't want AI | None | Nowhere |
| [5. GitHub Action](#5-the-github-action-in-your-repository) | You want every PR checked automatically | None (it calls no AI) | Nowhere |

Before you start, install and start MergeGuard (see "Quick start" in the README). It's ready when `http://localhost:8080` opens in a browser. You choose AI on the **연결** ("Connect") screen, in the top menu.

Button and screen labels are in Korean; the English meaning is in parentheses.

---

## 1. Free model (one button)

No key, no account, no charge, and your code never leaves the machine. It is a small model, so its proposals are weak: drafts often don't match the input format. When they don't, fix them with the forms as in way 4.

1. Open the **연결** ("Connect") screen.
2. Under "무료 모델 쓰기" ("Use a free model"), press **무료 모델 설치하고 연결** ("Install and connect the free model").
3. Wait. The first time it downloads the model (about 1GB), and, if needed, the program that runs it (Ollama). The screen shows how many MB have arrived.
4. You're done when it says the `qwen2.5-coder:1.5b` model is connected.

- For better proposals, pick `qwen2.5-coder:7b` (about 4.7GB, slower) under "받을 모델" ("Model to download"). Without a graphics card, one answer can take tens of minutes.
- If the disk is full, the screen says how much is free and how much is needed. Free up space and press the same button; the download resumes.
- To remove it: press **AI 없이 쓰기** ("Use without AI"), then delete the `data/ollama` folder in the work folder.

## 2. Claude Code (your own subscription)

Claude Code is Anthropic's AI tool for the terminal. With the MergeGuard plugin, Claude Code reads your repository and writes the connection file and rule candidates. MergeGuard never asks for or uses your Claude login. Charges and usage belong to your Claude account.

You need a Claude Pro or higher plan, or a Claude Console account.

1. **Install Claude Code.** Open a terminal (PowerShell on Windows) and run:
   - macOS, Linux: `curl -fsSL https://claude.ai/install.sh | bash`
   - Windows: `irm https://claude.ai/install.ps1 | iex`
2. **Sign in.** Run `claude` in a new terminal. A browser opens; sign in there.
3. **Start MergeGuard** in another terminal: `mergeguard start`.
4. **Add the plugin.** Inside Claude Code, type:
   ```text
   /plugin marketplace add mergeguard-dev/MergeGuard
   /plugin install mergeguard@mergeguard
   ```
5. **Check the connection.** Type `/mcp` in Claude Code; `mergeguard` should show as connected. If you started MergeGuard later, reconnect it from `/mcp`.
6. **Use it.** Open Claude Code in the repository folder you want to check:
   - `/mergeguard:setup` writes the connection file, registers the project and tries one branch.
   - `/mergeguard:rules` proposes rules to keep.
   - `/mergeguard:check` checks two branches.
7. Drafts and candidates from Claude Code appear on the MergeGuard screen as "AI 초안" ("AI draft") and "AI가 제안한 후보" ("AI-proposed candidate"). Read and approve them.

The "Claude Code로 쓰기" ("Use Claude Code") box on the Connect screen checks whether Claude Code is on this machine and shows these commands ready to copy.

## 3. Your own API key (Claude or OpenAI)

Enter a key once and you can use "AI에게 준비 맡기기" ("Let AI prepare"), "연결한 AI에게 맡기기" ("Ask the connected AI"), "AI에게 원인 묻기" ("Ask the AI for the cause") and "AI에게 수정안 받기" ("Get a fix from the AI") on the result screen, and "이 문장으로 AI에게 초안 맡기기" ("Let the AI draft a rule from this sentence") on the rule form. Usage is billed to your account. The input format, approved rules and the changes in both branches are sent to that company; when you ask for a cause, the input and the records of that check are sent too, and when you ask for a fix, so is the merged content of the source files the two branches changed. What each button sends is listed under "What goes to an outside AI" in [Privacy and data](PRIVACY.en.md).

### 3-1. Create a key

**Claude (Anthropic) key**

1. Sign up or sign in at [platform.claude.com](https://platform.claude.com/). This is separate from a claude.ai chat account.
2. Add a payment method and buy credits (Billing).
3. On [API keys](https://platform.claude.com/settings/keys), press **Create Key** and name it (for example mergeguard).
4. The key, starting with `sk-ant-`, is shown once. Copy it.

**OpenAI key**

1. Sign up or sign in at [platform.openai.com](https://platform.openai.com/). This is separate from a ChatGPT subscription.
2. Add a payment method and buy credits (Billing).
3. On [API keys](https://platform.openai.com/api-keys), press **Create new secret key**.
4. The key, starting with `sk-proj-`, is shown once. Copy it.

### 3-2. Set a spending limit (recommended)

- Claude: in the Console, create a workspace, set a monthly limit under that workspace's **Spend limits**, and create the key in that workspace. The default workspace cannot have its own limit; it follows the organization's limit.
- OpenAI: set a monthly budget under **Limits** in settings (or the project's Budget).
- Menu names can change. If you can't find them, search for "limit" in each Console.

### 3-3. Enter the key

1. Open the **연결** ("Connect") screen and expand **고급: API 키로 직접 연결** ("Advanced: connect with an API key") at the bottom.
2. Paste the key into the **키** ("Key") field.
3. The service is picked from the key's shape, and a line under the key field says which one:
   - `sk-ant-…` → Anthropic (Claude). An empty model means `claude-opus-5-5`
   - `sk-proj-…`, `sk-svcacct-…`, `sk-admin-…` → OpenAI. An empty model means the cheapest, `gpt-5-nano`
   - `sk-or-…` → OpenRouter, `AIza…` → Google Gemini
   - Any other shape is not guessed, because a bare `sk-…` is used by several companies and a wrong guess would send the key to the wrong one. The screen says it can't tell the service and won't connect until you choose it yourself.
   - If that's wrong, choose the **서비스** ("Service") yourself. After you choose it by hand, the key's shape no longer changes it.
4. To keep costs low, type `claude-haiku-5-5` (Claude) or `gpt-5-nano` (OpenAI) into the **모델** ("Model") field.
5. Press **연결** ("Connect").

The key is stored only in a file on this machine (`data/ai.json` in the work folder, readable only by you). It is never shown again on screen or written to records or logs.

### 3-4. Rough cost

"Ask the AI for the cause", "Get a fix from the AI" and "Let the AI draft a rule from this sentence" get at most 2 answers per press (an answer in the wrong format, or one that cannot be applied, is asked for once more). One "Let AI prepare" gets at most 4 answers from the AI, and each answer is capped at 16000 tokens (including thinking). On a rate limit (429), a server error or a dropped connection the request is sent again, so more requests can go out; a request resent after a dropped connection may still have been billed by the service. Counting 4 answers, the most one run can cost is roughly (December 2026 prices, input/output per 1M tokens):

| Model | Price | At most per run (estimate) |
|---|---|---|
| `gpt-5-nano` | $0.05 / $0.40 | about $0.03 |
| `claude-haiku-5-5` | $0.10 / $0.50 | about $0.04 |
| `claude-sonnet-5-5` | $2 / $10 | about $0.80 |
| `claude-opus-5-5` | $4 / $20 | about $1.60 |

It is usually less. These are computed upper bounds, not measurements. See the Usage page of each Console for exact usage.

### 3-5. On a server, without the screen

On a server or in CI, where nobody clicks the screen, set environment variables before `mergeguard start`. The service is picked from the key's shape in the same way; for any other shape, MergeGuard won't start until you set `MERGEGUARD_AI_PROVIDER` (anthropic, openai, openrouter, gemini). The key is not passed to the build or run of the app being checked.

```bash
export MERGEGUARD_AI_API_KEY=...              # the key
export MERGEGUARD_AI_MODEL=claude-haiku-5-5   # optional
mergeguard start
```

All variables are in [.env.example](../.env.example). A connection made on the Connect screen takes precedence.

## 4. No AI (screen forms)

1. After you load a repository, "점검 준비" ("Prepare the check") on the project screen lists what is left, in order.
2. Connection file: step 1's **화면에서 직접 쓰기** ("Write it here") is a form. Pick the requests to send and the tables to read from "저장소에서 찾은 주소" ("Addresses found in the repository"); the body fields and input values are filled in with them. Adjust the example values and press **저장** ("Save"). Format errors are listed one by one. **이 브랜치로 연결 시험** ("Try on this branch") starts one branch for real and shows the tables it read.
3. Rules: choose them in **양식으로 규칙 쓰기** ("Rule form"). Field names can be picked from what the connection trial saw, and a name that is not there is flagged before you submit. After approving you can still fix a rule with **승인 취소** ("Undo approval"), **고치기** ("Edit") or **지우기** ("Delete").
4. Check: **두 브랜치 골라 점검** ("Pick two branches and check"). "Generate test situations" reads only the diff and the input format, without AI.

## 5. The GitHub Action in your repository

The MergeGuard Action checks every PR with the connection file (`mergeguard/adapter.json`) and rule file (`mergeguard/rules.json`) committed to your repository. **It calls no AI, so the Action needs no AI key.** Use AI through ways 1 to 4 on your machine to make the connection file and rules, then commit the files a person has read.

1. Make and approve the connection file and rules with one of the ways above.
2. Commit both files to the repository's `mergeguard/` folder.
3. Add the workflow from [docs/GITHUB-ACTION.md](GITHUB-ACTION.md) to `.github/workflows/`.
4. Open a PR. The result appears as a PR comment and in the job summary.

Note: the MergeGuard repository itself uses a repository secret `AI_API_KEY` to run the whole AI path nightly with a real API model (the `screen-e2e-claude` workflow). That key is used only for MergeGuard's own development checks. It is never passed to MergeGuard installations or to other repositories.

---

## How to tell it worked

- The top of the **연결** ("Connect") screen shows "연결됨: service (model)" ("Connected").
- Connecting with a key sends one short message right after saving to check that the service answers (from 0.11.1). If it does not, the screen shows "저장했지만 답이 오지 않음" ("Saved, but no answer") with the reason instead of "연결됨".
- **연결 시험** ("Test connection") sends one short message at any time and says which model answered (key-based services charge a tiny amount).
- For Claude Code, check that `mergeguard` is connected in `/mcp`.

## Common errors

| What the screen says | Meaning and what to do |
|---|---|
| 키가 맞지 않거나 만료됐습니다(401) ("Wrong or expired key") | The key was pasted wrong or deleted. Create a new key and enter it again |
| 사용 한도에 걸렸습니다(429) ("Usage limit reached") | Try again shortly. If it continues, check the limits or credits in the Console |
| 오류를 돌려주었습니다(상태 400): … credit balance … | No credits. Buy credits under Billing in the Console |
| 키 형식이 맞지 않습니다 ("Key format is wrong") | A space or line break got in. Copy and paste the key again |
| 모델 이름을 적어 주세요 ("Enter a model name") | The service, such as Gemini, has no default model. Fill in the model field |
| AI 서비스에 닿지 못했습니다 ("Could not reach the AI service") | Check the internet connection, company firewall and address |
| 답이 오지 않아 기다리기를 그만두었습니다 ("Stopped waiting for an answer") | The free model is slow on this machine. Use the small model or start with `--mergeguard.ai-timeout=20m` |
| 자동 준비를 끝내지 못했습니다 ("Could not finish automatic setup") | The model could not write a usable draft. Use a bigger model, or continue with "Write it here" |

## Disconnecting and deleting the key

1. On the **연결** ("Connect") screen, press **AI 없이 쓰기** ("Use without AI"). The key file stored on this machine (`data/ai.json`) is deleted.
2. To revoke the key itself, delete it on the API keys page where you made it (Claude: platform.claude.com, OpenAI: platform.openai.com). A deleted key cannot be used again.
3. If you connected with the environment variable (`MERGEGUARD_AI_API_KEY`), remove it and restart MergeGuard.
4. To remove the free model, delete `data/ollama` in the work folder.

What leaves your machine, and when, is listed in [PRIVACY.en.md](PRIVACY.en.md).
