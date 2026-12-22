[English](AI-SETUP.md) · **한국어**

# AI 연결 단계별 안내

MergeGuard는 AI 없이도 끝까지 쓸 수 있습니다. AI는 연결 파일 초안, 규칙 후보, 시험할 입력을 **제안**만 하고, 합쳐도 되는지는 AI와 상관없는 점검기가 승인된 규칙으로 판정합니다. AI가 낸 것은 사람이 읽고 승인해야 점검에 쓰입니다.

AI를 쓰는 길은 다섯 가지입니다. 하나만 고르면 됩니다.

| 길 | 이럴 때 | 돈 | 내 코드가 나가는 곳 |
|---|---|---|---|
| [1. 무료 모델](#1-무료-모델-버튼-하나) | 키도 계정도 없을 때 | 없음 | 나가지 않음(이 PC에서 돎) |
| [2. Claude Code](#2-claude-code-내-구독으로) | Claude Code를 이미 쓰거나 Claude 요금제가 있을 때 | 내 Claude 요금제 | Anthropic |
| [3. 내 API 키](#3-내-api-키-claude-또는-openai) | Claude나 OpenAI API 키가 있거나 만들 수 있을 때 | 쓴 만큼, 내 계정 | 키의 회사(Anthropic 또는 OpenAI) |
| [4. AI 없이](#4-ai-없이-화면-양식으로) | AI를 쓰고 싶지 않을 때 | 없음 | 나가지 않음 |
| [5. GitHub Action](#5-내-저장소의-github-action) | PR마다 자동으로 점검하고 싶을 때 | 없음(AI를 부르지 않음) | 나가지 않음 |

시작하기 전에 MergeGuard를 설치하고 켜 둡니다(README의 "빠른 시작"). 브라우저에서 `http://localhost:8080`이 열리면 준비된 것입니다. AI는 위쪽 메뉴의 **연결** 화면에서 고릅니다.

---

## 1. 무료 모델 (버튼 하나)

키, 계정, 요금이 없고 코드가 이 PC 밖으로 나가지 않습니다. 대신 작은 모델이라 제안의 질이 낮습니다. 초안이 입력 형식에 맞지 않을 때가 많으니, 맞지 않으면 4번처럼 화면 양식으로 고쳐 씁니다.

1. **연결** 화면을 엽니다.
2. "무료 모델 쓰기"에서 **무료 모델 설치하고 연결**을 누릅니다.
3. 기다립니다. 처음에는 모델(약 1GB)을 받고, 필요하면 모델을 돌리는 프로그램(Ollama)도 받습니다. 받는 중에는 몇 MB를 받았는지 보입니다.
4. "qwen2.5-coder:1.5b 모델로 연결돼 있습니다"가 보이면 끝입니다.

- 더 나은 제안이 필요하면 "받을 모델"에서 `qwen2.5-coder:7b`(약 4.7GB, 느림)를 고를 수 있습니다. 그래픽 카드가 없는 PC에서는 답 하나에 몇십 분이 걸릴 수 있습니다.
- 디스크가 모자라면 화면이 남은 공간과 필요한 공간을 알려 줍니다. 공간을 비우고 같은 버튼을 다시 누르면 이어 받습니다.
- 지우려면: **AI 없이 쓰기**를 누른 뒤, 작업 폴더의 `data/ollama` 폴더를 지웁니다.

## 2. Claude Code (내 구독으로)

Claude Code는 Anthropic의 터미널용 AI 도구입니다. MergeGuard 플러그인을 넣으면 Claude Code가 저장소를 읽고 연결 파일과 규칙 후보를 써 줍니다. MergeGuard는 Claude 로그인을 받거나 대신 쓰지 않습니다. 요금과 사용량은 내 Claude 계정의 것입니다.

준비물: Claude Pro 이상의 요금제, 또는 Claude Console 계정.

1. **Claude Code 설치.** 터미널(Windows는 PowerShell)을 열고 칩니다.
   - macOS, Linux: `curl -fsSL https://claude.ai/install.sh | bash`
   - Windows: `irm https://claude.ai/install.ps1 | iex`
2. **로그인.** 새 터미널에서 `claude`를 실행하면 브라우저가 열립니다. 거기서 로그인합니다.
3. **MergeGuard 켜기.** 다른 터미널에서 `mergeguard start`.
4. **플러그인 넣기.** Claude Code 안에서 칩니다.
   ```text
   /plugin marketplace add mergeguard-dev/MergeGuard
   /plugin install mergeguard@mergeguard
   ```
5. **연결 확인.** Claude Code에서 `/mcp`를 쳐서 `mergeguard`가 connected로 보이면 됩니다. MergeGuard를 나중에 켰다면 `/mcp`에서 다시 연결합니다.
6. **쓰기.** 점검할 저장소 폴더에서 Claude Code를 열고 칩니다.
   - `/mergeguard:setup` 연결 파일을 쓰고 등록하고, 한 브랜치를 띄워 시험합니다.
   - `/mergeguard:rules` 지켜야 할 규칙 후보를 제안합니다.
   - `/mergeguard:check` 두 브랜치를 점검합니다.
7. Claude Code가 낸 초안과 후보는 MergeGuard 화면에 "AI 초안", "AI가 제안한 후보"로 보입니다. 읽고 승인합니다.

연결 화면의 "Claude Code로 쓰기"는 이 PC에 Claude Code가 있는지 확인하고, 위 명령을 복사할 수 있게 보여 줍니다.

## 3. 내 API 키 (Claude 또는 OpenAI)

키를 한 번 넣으면 MergeGuard 화면에서 "AI에게 준비 맡기기"와 "연결한 AI에게 맡기기"를 쓸 수 있습니다. 쓴 만큼 내 계정에서 요금이 나갑니다. 입력 형식, 승인한 규칙, 두 브랜치의 변경 내용이 그 회사로 전송됩니다.

### 3-1. 키 만들기

**Claude(Anthropic) 키**

1. [platform.claude.com](https://platform.claude.com/)에 가입하거나 로그인합니다. claude.ai 채팅 계정과는 따로입니다.
2. 결제 수단을 넣고 크레딧을 충전합니다(Billing).
3. [API keys](https://platform.claude.com/settings/keys)에서 **Create Key**를 누르고 이름(예: mergeguard)을 붙입니다.
4. `sk-ant-`로 시작하는 키가 한 번만 보입니다. 복사해 둡니다.

**OpenAI 키**

1. [platform.openai.com](https://platform.openai.com/)에 가입하거나 로그인합니다. ChatGPT 구독과는 따로입니다.
2. 결제 수단을 넣고 크레딧을 충전합니다(Billing).
3. [API keys](https://platform.openai.com/api-keys)에서 **Create new secret key**를 누릅니다.
4. `sk-proj-`로 시작하는 키가 한 번만 보입니다. 복사해 둡니다.

### 3-2. 쓰는 돈에 한도 걸기 (권장)

- Claude: Console에서 작업 공간(Workspace)을 하나 만들고 그 작업 공간의 **Spend limits**에서 월 한도를 정한 뒤, 그 작업 공간에서 키를 만듭니다. 기본 작업 공간에는 따로 한도를 걸 수 없고 조직 한도를 따릅니다.
- OpenAI: 설정의 **Limits**(프로젝트의 Budget)에서 월 한도를 정합니다.
- 메뉴 이름은 바뀔 수 있습니다. 못 찾으면 각 Console에서 "limit"를 검색합니다.

### 3-3. 키 넣기

1. **연결** 화면을 열고 맨 아래 **고급: API 키로 직접 연결**을 펼칩니다.
2. **키** 칸에 붙여 넣습니다.
3. 키 모양을 보고 서비스가 저절로 골라집니다. 키 칸 아래에 "키 모양을 보고 … 로 골랐습니다"가 나옵니다.
   - `sk-ant-…` → Anthropic (Claude). 모델을 비우면 `claude-opus-5-5`
   - `sk-proj-…`, `sk-svcacct-…`, `sk-admin-…` → OpenAI. 모델을 비우면 가장 싼 `gpt-5-nano`
   - `sk-or-…` → OpenRouter, `AIza…` → Google Gemini
   - 그 밖의 모양은 짐작하지 않습니다. 그냥 `sk-…`로 시작하는 키는 여러 회사가 쓰기 때문입니다. 짐작이 틀리면 키가 엉뚱한 회사로 가므로, "키 모양으로 서비스를 알 수 없습니다"가 나오고 서비스를 직접 고르기 전에는 연결하지 않습니다.
   - 맞지 않으면 위의 **서비스**에서 직접 고릅니다. 직접 고른 뒤에는 키 모양으로 바꾸지 않습니다.
4. 싸게 쓰려면 **모델** 칸에 `claude-haiku-5-5`(Claude)나 `gpt-5-nano`(OpenAI)를 적습니다.
5. **연결**을 누릅니다.

키는 이 PC의 파일(작업 폴더의 `data/ai.json`, 소유자만 읽기)에만 저장되고, 화면, 기록, 로그에 다시 나오지 않습니다.

### 3-4. 대략 얼마나 드나

"AI에게 준비 맡기기" 한 번은 AI에게서 답을 많아야 4개 받고, 답 하나는 16000 토큰(생각 포함)까지입니다. 한도(429), 서버 오류, 끊긴 연결 때는 요청을 다시 보내므로 실제로 나가는 요청은 더 많을 수 있습니다. 끊긴 연결로 다시 보낸 요청에는 서비스 쪽에서 요금이 붙었을 수도 있습니다. 답 4개를 기준으로 한 번에 드는 돈의 상한은 대략 이렇습니다(2026년 12월 가격, 1M 토큰당 입력/출력).

| 모델 | 가격 | 한 번에 많아야(어림) |
|---|---|---|
| `gpt-5-nano` | $0.05 / $0.40 | 약 $0.03 |
| `claude-haiku-5-5` | $0.10 / $0.50 | 약 $0.04 |
| `claude-sonnet-5-5` | $2 / $10 | 약 $0.80 |
| `claude-opus-5-5` | $4 / $20 | 약 $1.60 |

실제로는 대개 이보다 적습니다. 이 표는 측정이 아니라 상한을 계산한 것입니다. 정확한 사용량은 각 Console의 Usage 화면에서 봅니다.

### 3-5. 화면 없이 서버에서 쓰기

서버나 CI처럼 화면을 누를 사람이 없으면 `mergeguard start` 전에 환경 변수로 줍니다. 서비스는 같은 규칙으로 키 모양을 보고 고르고, 알 수 없는 모양이면 `MERGEGUARD_AI_PROVIDER`(anthropic, openai, openrouter, gemini)를 적어야 켜집니다. 키는 점검하는 앱의 빌드와 실행에는 넘어가지 않습니다.

```bash
export MERGEGUARD_AI_API_KEY=...        # 키
export MERGEGUARD_AI_MODEL=claude-haiku-5-5   # 선택
mergeguard start
```

변수는 저장소의 [.env.example](../.env.example)에 모두 있습니다. 화면에서 연결한 것이 있으면 그쪽이 먼저입니다.

## 4. AI 없이 (화면 양식으로)

1. 저장소를 불러오면 프로젝트 화면의 "점검 준비"가 남은 일을 순서대로 보여 줍니다.
2. 연결 파일: 1단계의 **화면에서 직접 쓰기**가 양식입니다. "저장소에서 찾은 주소"에서 보낼 요청과 읽을 표를 골라 넣으면 본문 칸과 입력 값이 함께 채워집니다. 예시 값을 고치고 **저장**합니다. 형식이 틀리면 틀린 곳을 하나씩 알려 줍니다. **이 브랜치로 연결 시험**으로 한 브랜치를 실제로 띄워 보면 읽은 표가 그대로 나옵니다.
3. 규칙: **양식으로 규칙 쓰기**에서 고릅니다. 필드 이름은 연결 시험에서 본 것 가운데 고를 수 있고, 없는 이름을 적으면 넣기 전에 알려 줍니다. 승인한 뒤에도 **승인 취소**, **고치기**, **지우기**로 바로잡을 수 있습니다.
4. 점검: **두 브랜치 골라 점검**. "시험 상황 자동 만들기"는 AI 없이 변경 내용과 입력 형식만 읽고 만듭니다.

## 5. 내 저장소의 GitHub Action

MergeGuard Action은 PR마다 저장소에 올린 연결 파일(`mergeguard/adapter.json`)과 규칙 파일(`mergeguard/rules.json`)로 점검합니다. **AI를 부르지 않으므로 Action에는 AI 키가 필요 없습니다.** AI는 1~4번 가운데 하나로 이 PC에서 연결 파일과 규칙을 만들 때 쓰고, 사람이 읽은 파일을 저장소에 올립니다.

1. 위 방법으로 연결 파일과 규칙을 만들고 승인합니다.
2. 두 파일을 저장소의 `mergeguard/` 폴더에 커밋합니다.
3. [docs/GITHUB-ACTION.md](GITHUB-ACTION.md)의 워크플로를 `.github/workflows/`에 넣습니다.
4. PR을 열면 결과가 PR 댓글과 작업 요약에 남습니다.

참고: MergeGuard 저장소 자체는 저장소 시크릿 `AI_API_KEY`로 밤마다 실제 API 모델을 써서 AI 경로를 끝까지 돌려 봅니다(`screen-e2e-claude` 워크플로). 이 키는 MergeGuard 개발용 검사에만 쓰이고, 사용자가 설치한 MergeGuard나 다른 저장소에는 전달되지 않습니다.

---

## 연결됐는지 확인하기

- **연결** 화면 맨 위에 "연결됨: 서비스 (모델)"이 보입니다.
- 키로 연결하면 저장하자마자 짧은 글 하나를 보내 답이 오는지 확인합니다(0.11.0 다음 판부터). 답이 오지 않으면 "연결됨" 대신 "저장했지만 답이 오지 않음"과 이유가 나옵니다.
- **연결 시험**을 누르면 언제든 짧은 글 하나를 보내고 "… 에서 답이 왔습니다"가 나옵니다(키를 쓰는 서비스는 요금이 아주 조금 듭니다).
- Claude Code는 `/mcp`에서 `mergeguard`가 connected인지 봅니다.

## 자주 보는 오류

| 화면에 나오는 말 | 뜻과 할 일 |
|---|---|
| 키가 맞지 않거나 만료됐습니다(401) | 키를 잘못 붙였거나 지운 키입니다. 새 키를 만들어 다시 넣습니다 |
| 사용 한도에 걸렸습니다(429) | 잠깐 뒤 다시 합니다. 계속되면 Console의 한도나 크레딧을 봅니다 |
| 오류를 돌려주었습니다(상태 400): … credit balance … | 크레딧이 없습니다. Console의 Billing에서 충전합니다 |
| 키 형식이 맞지 않습니다 | 앞뒤 빈칸이나 줄바꿈이 섞였습니다. 다시 복사해 붙입니다 |
| 모델 이름을 적어 주세요 | Gemini처럼 기본 모델이 없는 서비스입니다. 모델 칸을 채웁니다 |
| AI 서비스에 닿지 못했습니다 | 인터넷 연결, 회사 방화벽, 주소를 확인합니다 |
| 답이 오지 않아 기다리기를 그만두었습니다 | 무료 모델이 느린 PC입니다. 작은 모델을 쓰거나 `--mergeguard.ai-timeout=20m`으로 켭니다 |
| 자동 준비를 끝내지 못했습니다 | 모델이 쓸 만한 초안을 못 썼습니다. 더 큰 모델을 쓰거나 "화면에서 직접 쓰기"로 이어 갑니다 |

## 연결 끊기와 키 지우기

1. **연결** 화면에서 **AI 없이 쓰기**를 누릅니다. 이 PC에 저장한 키 파일(`data/ai.json`)이 지워집니다.
2. 키 자체를 없애려면 만든 곳의 API keys 화면에서 그 키를 지웁니다(Claude: platform.claude.com, OpenAI: platform.openai.com). 지운 키는 다시 쓸 수 없습니다.
3. 환경 변수(`MERGEGUARD_AI_API_KEY`)로 연결했다면 그 변수를 지우고 MergeGuard를 다시 켭니다.
4. 무료 모델을 지우려면 작업 폴더의 `data/ollama`를 지웁니다.

무엇이 언제 이 PC 밖으로 나가는지는 [PRIVACY.md](PRIVACY.md)에 있습니다.
