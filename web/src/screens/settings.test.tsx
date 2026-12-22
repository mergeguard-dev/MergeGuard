import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { AiStatus, GithubStatus, LocalAiStatus } from '../api/types'
import { fakeApi } from '../test/fakeApi'

const providers = [
  { id: 'openrouter', title: 'OpenRouter', baseUrl: 'https://openrouter.ai/api/v1', defaultModel: 'openrouter/auto', keyRequired: true, keyPage: 'https://openrouter.ai/keys' },
  { id: 'anthropic', title: 'Anthropic (Claude)', baseUrl: null, defaultModel: 'claude-opus-5-5', keyRequired: true, keyPage: null },
  { id: 'compatible', title: 'OpenAI 호환 주소', baseUrl: null, defaultModel: null, keyRequired: false, keyPage: null },
]

it('연결 화면에서 키를 넣어 AI를 연결하고, 넣은 키는 화면에 남지 않는다', async () => {
  const calls: unknown[] = []
  let ai: AiStatus = { connected: false, providers }
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ai,
        connectAi: async (req) => {
          calls.push(req)
          ai = { connected: true, provider: req.provider, title: 'Anthropic (Claude)', model: req.model ?? 'claude-opus-5-5', baseUrl: null, keySet: true, providers }
          return ai
        },
        testAi: async () => ({ ok: true, provider: 'anthropic', model: 'claude-opus-5-5' }),
        disconnectAi: async () => (ai = { connected: false, providers }),
        getGithub: async () => ({ connected: false }),
      })}
    />,
  )
  expect(await screen.findByText('AI 없이 쓰는 중')).toBeTruthy()
  expect(screen.getByText('로그인 안 함')).toBeTruthy()
  // 길마다 처음부터 끝까지 적은 안내서로 가는 길이 있다
  expect((screen.getByRole('link', { name: '단계별 안내' }) as HTMLAnchorElement).href).toContain('docs/AI-SETUP.ko.md')
  // 로그인으로 연결하는 길은 늘 보이고, 키를 넣는 곳은 "고급" 안에 접혀 있다.
  expect(screen.getByRole('button', { name: '로그인해서 연결' })).toBeTruthy()
  const advanced = screen.getByText('고급: API 키로 직접 연결').closest('details') as HTMLDetailsElement
  expect(advanced.open).toBe(false)
  expect(advanced.contains(screen.getByLabelText(/^키/))).toBe(true)
  fireEvent.change(screen.getByLabelText('서비스'), { target: { value: 'anthropic' } })
  expect(screen.queryByLabelText('주소')).toBeNull()
  const key = screen.getByLabelText(/^키/) as HTMLInputElement
  expect(key.type).toBe('password')
  fireEvent.change(key, { target: { value: 'sk-test-123' } })
  fireEvent.click(screen.getByRole('button', { name: '연결' }))
  expect(await screen.findByText('연결됨: Anthropic (Claude) (claude-opus-5-5)')).toBeTruthy()
  expect(calls).toEqual([{ provider: 'anthropic', model: undefined, baseUrl: undefined, apiKey: 'sk-test-123' }])
  expect((screen.getByLabelText(/^키/) as HTMLInputElement).value).toBe('')
  expect(document.body.textContent).not.toContain('sk-test-123')

  fireEvent.click(screen.getByRole('button', { name: '연결 시험' }))
  expect(await screen.findByText('claude-opus-5-5에서 답이 왔습니다.')).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: 'AI 없이 쓰기' }))
  expect(await screen.findByText('AI 없이 쓰는 중')).toBeTruthy()
})

it('키를 붙여 넣으면 키 모양으로 서비스를 고르고, 서비스를 손으로 고르면 그대로 둔다', async () => {
  const calls: { provider: string }[] = []
  const withOpenai = [
    ...providers,
    { id: 'openai', title: 'OpenAI', baseUrl: 'https://api.openai.com/v1', defaultModel: 'gpt-5-nano', keyRequired: true, keyPage: null },
  ]
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: false, providers: withOpenai }),
        connectAi: async (req) => {
          calls.push(req)
          return { connected: false, providers: withOpenai }
        },
        getGithub: async () => ({ connected: false }),
      })}
    />,
  )
  await screen.findByText('AI 없이 쓰는 중')
  const service = screen.getByLabelText('서비스') as HTMLSelectElement
  // 진짜 키처럼 보이지 않게 둘로 나눠 적는다
  fireEvent.change(screen.getByLabelText(/^키/), { target: { value: 'sk-' + 'ant-fake' } })
  expect(service.value).toBe('anthropic')
  expect(screen.getByText(/키 모양을 보고 Anthropic \(Claude\)로 골랐습니다\(모델 claude-opus-5-5\)/)).toBeTruthy()
  fireEvent.change(screen.getByLabelText(/^키/), { target: { value: 'sk-' + 'proj-fake' } })
  expect(service.value).toBe('openai')
  expect(screen.getByText(/키 모양을 보고 OpenAI로 골랐습니다\(모델 gpt-5-nano\)/)).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: '연결' }))
  await waitFor(() => expect(calls.map((c) => c.provider)).toEqual(['openai']))

  // 그냥 sk-로 시작하는 키는 여러 회사가 쓰므로 짐작하지 않고, 서비스를 고르기 전에는 보내지 않는다
  fireEvent.change(screen.getByLabelText(/^키/), { target: { value: 'sk-' + 'fake' } })
  expect(screen.getByText(/키 모양으로 서비스를 알 수 없습니다/)).toBeTruthy()
  expect(screen.queryByText(/키 모양을 보고 .*로 골랐습니다/)).toBeNull()
  fireEvent.click(screen.getByRole('button', { name: '연결' }))
  expect(await screen.findByText(/연결하지 않았습니다/)).toBeTruthy()
  expect(calls).toHaveLength(1)

  // 손으로 고른 뒤에는 키 모양으로 바꾸지 않는다
  fireEvent.change(service, { target: { value: 'compatible' } })
  fireEvent.change(screen.getByLabelText(/^키/), { target: { value: 'sk-' + 'ant-fake' } })
  expect(service.value).toBe('compatible')
  expect(screen.queryByText(/키 모양을 보고 .*로 골랐습니다/)).toBeNull()
})

it('GitHub 로그인은 넣을 코드를 보여 주고, 허락되면 로그인한 이름을 보여 준다', async () => {
  let gh: GithubStatus = { connected: false }
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: false, providers }),
        getGithub: async () => gh,
        githubLogin: async () => (gh = { connected: false, pending: { userCode: 'WDJB-MJHT', verificationUri: 'https://github.com/login/device', expiresAt: '2099-01-01T00:00:00Z' } }),
        githubLogout: async () => (gh = { connected: false }),
      })}
    />,
  )
  fireEvent.click(await screen.findByRole('button', { name: 'GitHub 로그인' }))
  expect(await screen.findByText('WDJB-MJHT')).toBeTruthy()
  expect(screen.getByRole('link', { name: 'github.com/login/device' }).getAttribute('href')).toBe('https://github.com/login/device')
  // 사용자가 GitHub에서 허락했다. 화면은 상태를 다시 읽어 바뀐다.
  gh = { connected: true, login: 'octo' }
  await waitFor(() => expect(screen.getByText('로그인됨: octo')).toBeTruthy(), { timeout: 4000 })
  expect(screen.queryByText('WDJB-MJHT')).toBeNull()
  fireEvent.click(screen.getByRole('button', { name: '로그아웃' }))
  expect(await screen.findByText('로그인 안 함')).toBeTruthy()
})

it('OpenRouter 로그인에서 돌아오면 결과를 알려 준다', async () => {
  window.location.hash = '#/settings?ai=failed'
  render(<App api={fakeApi({}, [], { getAi: async () => ({ connected: false, providers }), getGithub: async () => ({ connected: false }) })} />)
  expect(await screen.findByText(/OpenRouter 로그인을 끝내지 못했습니다/)).toBeTruthy()
})

it('가진 AI가 없으면 이 PC에 무료 모델을 받아 연결한다', async () => {
  const local = [...providers, { id: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', baseUrl: 'http://127.0.0.1:11434/v1', defaultModel: null, keyRequired: false, keyPage: null }]
  let ai: AiStatus = { connected: false, providers: local }
  let lm: LocalAiStatus = { state: 'no_model', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434' }
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ai,
        getGithub: async () => ({ connected: false }),
        getLocalAi: async () => lm,
        setupLocalAi: async () => (lm = { ...lm, state: 'pulling', status: 'pulling abc', completed: 400, total: 1000 }),
      })}
    />,
  )
  // 서비스를 고르지 않아도 맨 위에 있다. 누르기 전에 무엇을 얼마나 받는지 알려 준다.
  expect(await screen.findByText(/qwen2.5-coder:1.5b 모델을 이 PC에 내려받습니다\(약 1GB\)/)).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: '무료 모델 설치하고 연결' }))
  expect(await screen.findByText(/받는 중 40%/)).toBeTruthy()
  // 받기가 끝나면 서버가 연결해 둔다.
  lm = { ...lm, state: 'ready', status: undefined }
  ai = { connected: true, provider: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', model: 'qwen2.5-coder:1.5b', baseUrl: 'http://127.0.0.1:11434/v1', keySet: false, providers: local }
  await waitFor(() => expect(screen.getByText(/연결됨: 이 PC에서 도는 모델/)).toBeTruthy(), { timeout: 4000 })
})

it('더 큰 무료 모델을 고르면 크기와 느리다는 것을 보여 주고 그 모델을 받는다', async () => {
  const picked: (string | undefined)[] = []
  const local = [...providers, { id: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', baseUrl: 'http://127.0.0.1:11434/v1', defaultModel: null, keyRequired: false, keyPage: null }]
  const choices = [
    { model: 'qwen2.5-coder:1.5b', bytes: 986_000_000, license: 'Apache 2.0', slow: false, standard: true },
    { model: 'qwen2.5-coder:7b', bytes: 4_683_000_000, license: 'Apache 2.0', slow: true, standard: false },
  ]
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: false, providers: local }),
        getGithub: async () => ({ connected: false }),
        getLocalAi: async () => ({ state: 'ready', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434', choices }),
        setupLocalAi: async (_replace?: boolean, model?: string) => {
          picked.push(model)
          return { state: 'pulling', model: model ?? 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434', status: 'pulling', completed: 0, total: 0, choices }
        },
      })}
    />,
  )
  // 기본은 작은 모델이고, 받아 둔 것이 있으면 그것으로 바로 연결한다
  expect((await screen.findByRole('radio', { name: /qwen2.5-coder:1.5b/ }) as HTMLInputElement).checked).toBe(true)
  expect(screen.getByRole('button', { name: '받아 둔 무료 모델로 연결' })).toBeTruthy()
  expect(screen.getByText(/더 크고 느립니다/)).toBeTruthy()
  fireEvent.click(screen.getByRole('radio', { name: /qwen2.5-coder:7b/ }))
  // 큰 모델은 아직 없으니 받는다고 알리고 크기를 보여 준다
  expect(await screen.findByText(/qwen2.5-coder:7b 모델을 이 PC에 내려받습니다\(약 4.7GB\)/)).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: '무료 모델 설치하고 연결' }))
  await waitFor(() => expect(picked).toEqual(['qwen2.5-coder:7b']))
})

it('다른 AI가 연결돼 있으면 무료 모델로 바꾸기 전에 묻는다', async () => {
  const local = [...providers, { id: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', baseUrl: 'http://127.0.0.1:11434/v1', defaultModel: null, keyRequired: false, keyPage: null }]
  const calls: boolean[] = []
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: true, provider: 'openrouter', title: 'OpenRouter', model: 'm', baseUrl: null, keySet: true, providers: local }),
        getGithub: async () => ({ connected: false }),
        getLocalAi: async () => ({ state: 'ready', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434' }),
        setupLocalAi: async (replace?: boolean) => {
          calls.push(!!replace)
          if (!replace) throw new ApiError(409, 'AI_ALREADY_CONNECTED', '이미 OpenRouter에 연결돼 있습니다. 무료 모델로 바꾸면 그 연결과 저장된 키가 지워집니다')
          return { state: 'ready', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434' }
        },
      })}
    />,
  )
  fireEvent.click(await screen.findByRole('button', { name: '받아 둔 무료 모델로 연결' }))
  expect(await screen.findByText(/이미 OpenRouter에 연결돼 있습니다.*저장된 키가 지워집니다\. 바꿀까요\?/)).toBeTruthy()
  // 그대로 두면 바꾸는 요청이 나가지 않는다.
  fireEvent.click(screen.getByRole('button', { name: '그대로 두기' }))
  expect(screen.queryByRole('button', { name: '무료 모델로 바꾸기' })).toBeNull()
  expect(calls).toEqual([false])
  // 다시 눌러 바꾸겠다고 하면 그때 바꾼다.
  fireEvent.click(screen.getByRole('button', { name: '받아 둔 무료 모델로 연결' }))
  fireEvent.click(await screen.findByRole('button', { name: '무료 모델로 바꾸기' }))
  await waitFor(() => expect(calls).toEqual([false, false, true]))
})

it('서버가 실행기를 직접 받을 수 없는 PC에서는 받기 버튼 대신 Ollama를 설치할 곳을 알려 준다', async () => {
  const local = [{ id: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', baseUrl: 'http://127.0.0.1:11434/v1', defaultModel: null, keyRequired: false, keyPage: null }]
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: false, providers: local }),
        getGithub: async () => ({ connected: false }),
        getLocalAi: async () => ({ state: 'not_running', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434' }),
      })}
    />,
  )
  expect(await screen.findByText(/Ollama가 켜져 있지 않습니다/)).toBeTruthy()
  expect(screen.getByRole('link', { name: 'ollama.com/download' }).getAttribute('href')).toBe('https://ollama.com/download')
  expect(screen.queryByRole('button', { name: '무료 모델 설치하고 연결' })).toBeNull()
})

it('Ollama가 없어도 버튼 하나로 실행기와 모델을 받아 연결한다', async () => {
  const local = [...providers, { id: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', baseUrl: 'http://127.0.0.1:11434/v1', defaultModel: null, keyRequired: false, keyPage: null }]
  let ai: AiStatus = { connected: false, providers: local }
  let lm: LocalAiStatus = { state: 'not_running', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434', runtime: { installed: false, canInstall: true, bytes: 1_808_000_000 } }
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ai,
        getGithub: async () => ({ connected: false }),
        getLocalAi: async () => lm,
        setupLocalAi: async () => (lm = { ...lm, state: 'installing', status: '모델 실행기를 받는 중', completed: 452_000_000, total: 1_808_000_000 }),
      })}
    />,
  )
  // 누르기 전에 받는 것 두 가지와 크기를 알려 준다. Ollama를 따로 설치하라고 하지 않는다.
  expect(await screen.findByText(/Ollama, 약 1\.8GB.*qwen2.5-coder:1.5b 모델\(약 1GB\)을 이 PC에 받아 켭니다/)).toBeTruthy()
  expect(screen.queryByRole('link', { name: 'ollama.com/download' })).toBeNull()
  fireEvent.click(screen.getByRole('button', { name: '무료 모델 설치하고 연결' }))
  expect(await screen.findByText(/모델을 돌리는 프로그램 받는 중 25%/)).toBeTruthy()
  expect(screen.getByText(/0\.5 \/ 1\.8GB/)).toBeTruthy()
  lm = { ...lm, state: 'starting', status: undefined, completed: 0, total: 0 }
  await waitFor(() => expect(screen.getByText(/프로그램을 켜는 중/)).toBeTruthy(), { timeout: 4000 })
  lm = { ...lm, state: 'pulling', status: 'pulling abc', completed: 400, total: 1000 }
  await waitFor(() => expect(screen.getByText(/qwen2.5-coder:1.5b 받는 중 40%/)).toBeTruthy(), { timeout: 4000 })
  lm = { ...lm, state: 'ready', status: undefined, runtime: { installed: true, canInstall: true, bytes: 0 } }
  ai = { connected: true, provider: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', model: 'qwen2.5-coder:1.5b', baseUrl: 'http://127.0.0.1:11434/v1', keySet: false, providers: local }
  await waitFor(() => expect(screen.getByText(/연결됨: 이 PC에서 도는 모델/)).toBeTruthy(), { timeout: 4000 })
  expect(screen.getByText(/qwen2.5-coder:1.5b 모델로 연결돼 있습니다/)).toBeTruthy()
})

it('Claude Code가 있으면 쓰는 순서를, 없으면 설치와 로그인 순서를 보여 준다', async () => {
  let cc = { installed: false, os: 'windows' as const, install: 'irm https://claude.ai/install.ps1 | iex', start: 'claude --plugin-dir "C:\\mg\\plugin\\mergeguard"', check: '/mergeguard:check' }
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: false, providers }),
        getGithub: async () => ({ connected: false }),
        getClaudeCode: async () => cc,
      })}
    />,
  )
  expect(await screen.findByText(/Claude Code를 찾지 못했습니다/)).toBeTruthy()
  expect(screen.getByText('irm https://claude.ai/install.ps1 | iex')).toBeTruthy()
  expect(screen.getByText(/PowerShell을 열고/)).toBeTruthy()
  // MergeGuard가 Claude 로그인을 받지 않는다는 것을 적어 둔다.
  expect(screen.getByText(/Claude 로그인을 받거나 대신 쓰지 않습니다/)).toBeTruthy()
  cc = { ...cc, installed: true, version: '2.1.353' } as typeof cc
  fireEvent.click(screen.getByRole('button', { name: '다시 확인' }))
  expect(await screen.findByText(/Claude Code 2\.1\.353가 있습니다/)).toBeTruthy()
  expect(screen.getByText('claude --plugin-dir "C:\\mg\\plugin\\mergeguard"')).toBeTruthy()
  expect(screen.getByText('/mergeguard:check')).toBeTruthy()
  expect(screen.queryByText(/찾지 못했습니다/)).toBeNull()
})

it('연결하면 바로 시험 요청을 보내고, 답이 오지 않으면 연결됨이라고 하지 않는다', async () => {
  let ai: AiStatus = { connected: false, providers }
  let tests = 0
  let good = false
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ai,
        connectAi: async (req) => (ai = { connected: true, provider: req.provider, title: 'Anthropic (Claude)', model: 'claude-opus-5-5', baseUrl: null, keySet: true, providers }),
        testAi: async () => {
          tests++
          if (!good) throw new ApiError(502, 'AI_FAILED', 'AI 서비스가 키를 받지 않았습니다(401)')
          return { ok: true, provider: 'anthropic', model: 'claude-opus-5-5' }
        },
        disconnectAi: async () => (ai = { connected: false, providers }),
        getGithub: async () => ({ connected: false }),
      })}
    />,
  )
  await screen.findByText('AI 없이 쓰는 중')
  fireEvent.change(screen.getByLabelText('서비스'), { target: { value: 'anthropic' } })
  fireEvent.change(screen.getByLabelText(/^키/), { target: { value: 'sk-wrong-1' } })
  fireEvent.click(screen.getByRole('button', { name: '연결' }))
  // 따로 누르지 않아도 시험 요청이 한 번 나가고, 틀린 키는 그 자리에서 드러난다
  expect(await screen.findByText('저장했지만 답이 오지 않음: Anthropic (Claude) (claude-opus-5-5)')).toBeTruthy()
  expect(tests).toBe(1)
  expect(screen.getByRole('alert').textContent).toContain('AI 서비스가 키를 받지 않았습니다(401)')
  expect(screen.queryByText(/^연결됨:/)).toBeNull()

  // 키를 고쳐 다시 저장하면 다시 시험하고, 답이 오면 연결됨이 된다
  good = true
  fireEvent.change(screen.getByLabelText(/^키/), { target: { value: 'sk-right-1' } })
  fireEvent.click(screen.getByRole('button', { name: '바꾼 내용 저장' }))
  expect(await screen.findByText('연결됨: Anthropic (Claude) (claude-opus-5-5)')).toBeTruthy()
  expect(screen.getByText('연결했습니다. claude-opus-5-5에서 답이 왔습니다.')).toBeTruthy()
  expect(tests).toBe(2)
  expect(screen.queryByRole('alert')).toBeNull()
})

it('zstd가 없는 리눅스에서는 설치 명령을 보여 주고, 설치한 뒤 다시 확인하면 받기 단추가 생긴다', async () => {
  const local = [{ id: 'local', title: '이 PC에서 도는 모델 (Ollama 등)', baseUrl: 'http://127.0.0.1:11434/v1', defaultModel: null, keyRequired: false, keyPage: null }]
  let lm: LocalAiStatus = { state: 'not_running', model: 'qwen2.5-coder:1.5b', server: 'http://127.0.0.1:11434', runtime: { installed: false, canInstall: false, bytes: 1_757_000_000, missing: 'zstd' } }
  window.location.hash = '#/settings'
  render(
    <App
      api={fakeApi({}, [], {
        getAi: async () => ({ connected: false, providers: local }),
        getGithub: async () => ({ connected: false }),
        getLocalAi: async () => lm,
      })}
    />,
  )
  expect(await screen.findByText('sudo apt install zstd')).toBeTruthy()
  expect(screen.getByText('sudo dnf install zstd')).toBeTruthy()
  expect(screen.queryByText(/Ollama가 켜져 있지 않습니다/)).toBeNull()
  expect(screen.queryByRole('button', { name: '무료 모델 설치하고 연결' })).toBeNull()
  // Ollama를 직접 설치하는 길도 남겨 둔다
  expect(screen.getByRole('link', { name: 'ollama.com/download' })).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: '다시 확인' }))
  expect(await screen.findByText(/아직 zstd를 찾지 못했습니다/)).toBeTruthy()
  lm = { ...lm, runtime: { installed: false, canInstall: true, bytes: 1_757_000_000 } }
  fireEvent.click(screen.getByRole('button', { name: '다시 확인' }))
  expect(await screen.findByRole('button', { name: '무료 모델 설치하고 연결' })).toBeTruthy()
  expect(screen.queryByText('sudo apt install zstd')).toBeNull()
})
