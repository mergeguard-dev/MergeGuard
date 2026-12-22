import { useEffect, useState } from 'react'
import { ApiError } from '../api/client'
import type { AiProvider, AiStatus, ClaudeCodeStatus, GithubStatus, LocalAiStatus } from '../api/types'
import { CommandLine } from '../components/Ai'
import { GuideHint } from '../components/Guide'
import { ActionButton, Badge, ErrorBox, Loading } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'
import { currentPath } from '../guides/guides'

/** 이 앱의 선택 로그인 두 가지: AI 연결과 GitHub 로그인. 둘 다 없어도 점검은 된다. */
export function SettingsScreen({ params }: { params: URLSearchParams }) {
  const api = useApi()
  if (!api.getAi || !api.getGithub) {
    return (
      <div className="page">
        <h1>연결</h1>
        <p className="lead">이 화면은 저장된 기록만 보여 주는 중이라 연결 설정이 없습니다.</p>
      </div>
    )
  }
  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>연결</h1>
          <p className="lead">둘 다 선택입니다. 연결하지 않아도 점검과 시험 상황 자동 만들기는 그대로 됩니다. 키와 토큰은 이 PC에만 저장됩니다.</p>
        </div>
      </div>
      <AiPanel back={params.get('ai')} />
      <GithubPanel />
    </div>
  )
}

function AiPanel({ back }: { back: string | null }) {
  const api = useApi()
  const [loaded, reload] = useAsync(() => api.getAi!(), [api])
  const [status, setStatus] = useState<AiStatus | null>(null)
  const [provider, setProvider] = useState('openrouter')
  const [model, setModel] = useState('')
  const [baseUrl, setBaseUrl] = useState('')
  const [apiKey, setApiKey] = useState('')
  // 서비스를 손으로 고른 뒤에는 키 모양으로 바꾸지 않는다. 키 모양으로 고른 서비스는 알려 준다
  const [picked, setPicked] = useState(false)
  const [detected, setDetected] = useState<string | null>(null)
  const [error, setError] = useState<Error | null>(null)
  const [note, setNote] = useState<string | null>(back === 'connected' ? 'OpenRouter에 연결했습니다.' : null)
  // 저장은 했지만 시험 요청에 답이 오지 않았을 때 그 이유. 답이 오기 전에는 "연결됨"이라고 하지 않는다
  const [unverified, setUnverified] = useState<string | null>(null)
  useEffect(() => {
    if (loaded.state !== 'ready' || !loaded.data) return
    setStatus(loaded.data)
    if (loaded.data.connected && loaded.data.provider) {
      setProvider(loaded.data.provider)
      setModel(loaded.data.model ?? '')
      setBaseUrl(loaded.data.baseUrl ?? '')
    }
  }, [loaded])
  if (loaded.state === 'loading' && !status) return <Loading what="AI 연결 상태를 불러오는 중" />
  if (loaded.state === 'error') return <ErrorBox error={loaded.error} onRetry={reload} />
  if (!status) return null
  const p: AiProvider | undefined = status.providers.find((x) => x.id === provider)
  const attempt = async (fn: () => Promise<void>) => {
    setError(null)
    setNote(null)
    try {
      await fn()
    } catch (e) {
      setError(e as Error)
    }
  }
  // 키 모양으로 서비스를 알 수 없고 사람이 서비스를 고르지도 않았으면 키를 어디로도 보내지 않는다
  const unknownKey = !picked && apiKey.trim() !== '' && providerOfKey(apiKey) === null
  const save = () =>
    attempt(async () => {
      if (unknownKey) throw new Error('연결하지 않았습니다. 서비스를 직접 고른 뒤 다시 눌러 주세요.')
      const next = await api.connectAi!({ provider, model: model.trim() || undefined, baseUrl: baseUrl.trim() || undefined, apiKey: apiKey.trim() || undefined })
      setStatus(next)
      setApiKey('')
      setModel(next.model ?? '')
      setUnverified(null)
      if (!next.connected) return
      if (!api.testAi) {
        setNote('저장했습니다.')
        return
      }
      // 틀린 키도 저장은 되므로, 저장하자마자 짧은 글 하나를 보내 실제로 답이 오는지 본다
      try {
        const r = await api.testAi()
        setNote(`연결했습니다. ${r.model}에서 답이 왔습니다.`)
      } catch (e) {
        setUnverified((e as Error).message)
      }
    })
  const refresh = () =>
    void api.getAi!().then((n) => {
      if (!n) return
      setStatus(n)
      setUnverified(null)
      if (n.connected && n.provider) {
        setProvider(n.provider)
        setModel(n.model ?? '')
        setBaseUrl(n.baseUrl ?? '')
      }
    })
  const sameProvider = status.connected && status.provider === provider
  // 저장된 키는 같은 서비스의 같은 주소에서만 다시 쓴다. 주소를 바꾸면 키를 다시 넣어야 한다.
  const keyKept = sameProvider && !!status.keySet && (!baseUrl.trim() || baseUrl.trim().replace(/\/$/, '') === (status.baseUrl ?? ''))
  const editableUrl = !!p && (p.baseUrl == null || p.id === 'local') && p.id !== 'anthropic'
  return (
    <section className="panel" aria-labelledby="h-ai">
      <div className="panel-head">
        <h2 id="h-ai">AI 연결</h2>
        {!status.connected ? (
          <Badge tone="muted">AI 없이 쓰는 중</Badge>
        ) : unverified ? (
          <Badge tone="warn">저장했지만 답이 오지 않음: {status.title} ({status.model})</Badge>
        ) : (
          <Badge tone="ok">연결됨: {status.title} ({status.model})</Badge>
        )}
      </div>
      {status.fromEnv && (
        <p className="field-help">서버를 켤 때 준 환경 변수(MERGEGUARD_AI_API_KEY)로 연결돼 있습니다. 아래에서 다른 AI를 연결하면 그쪽을 먼저 씁니다.</p>
      )}
      <p className="settings-lead">
        아래에서 하나를 고르면 "연결한 AI에게 맡기기"로 두 브랜치의 변경을 읽고 시험할 상황을 제안받습니다. 고르지 않아도 점검과 시험 상황 자동 만들기는 그대로
        됩니다.{' '}
        <a href={AI_SETUP_GUIDE} target="_blank" rel="noreferrer">
          단계별 안내
        </a>
      </p>
      {back === 'failed' && !note && !error && (
        <p className="banner banner-warn" role="alert">
          OpenRouter 로그인을 끝내지 못했습니다. 다시 눌러 주세요. 10분 안에 끝내야 합니다.
        </p>
      )}
      {note && (
        <p className="banner banner-ok" role="status">
          {note}
        </p>
      )}
      {status.connected && unverified && (
        <div className="banner banner-warn banner-stack" role="alert">
          <p>
            <strong>저장했지만 시험 요청에 답이 오지 않았습니다.</strong> {unverified}
          </p>
          <p>
            키를 잘못 붙여 넣었거나 서비스, 모델 이름이 맞지 않을 때 이렇게 됩니다. 아래 "고급: API 키로 직접 연결"에서 고쳐 다시 저장하거나, 고친 것이 없으면 "연결
            시험"을 다시 눌러 보세요.
          </p>
        </div>
      )}
      {error && <ErrorBox error={error} title="하지 못했습니다" />}

      {status.connected && (
        <div className="settings-row">
            <ActionButton
              className="btn"
              busyLabel="보내는 중…"
              title="짧은 글 하나를 보내 봅니다. 요금이 아주 조금 들 수 있습니다"
              run={() =>
                attempt(async () => {
                  const r = await api.testAi!()
                  setUnverified(null)
                  setNote(`${r.model}에서 답이 왔습니다.`)
                })
              }
            >
              연결 시험
            </ActionButton>
            <ActionButton
              className="btn"
              busyLabel="끊는 중…"
              run={() =>
                attempt(async () => {
                  setStatus(await api.disconnectAi!())
                  setUnverified(null)
                  setNote('연결을 끊고 이 PC에서 키를 지웠습니다.')
                })
              }
            >
              AI 없이 쓰기
            </ActionButton>
        </div>
      )}

      <div className="connect-ways">
        {api.getLocalAi && (
          <div className="connect-way">
            <h3>
              무료 모델 쓰기 <small>키와 계정 없이, 요금 없음</small>
            </h3>
            <LocalModel connected={status.connected && status.provider === 'local'} onConnected={refresh} />
          </div>
        )}
        {api.getClaudeCode && (
          <div className="connect-way">
            <h3>
              Claude Code로 쓰기 <small>Claude Code를 쓰고 있다면</small>
            </h3>
            <ClaudeCodeWay />
          </div>
        )}
        <div className="connect-way">
          <h3>
            OpenRouter 계정으로 로그인 <small>계정 하나로 여러 회사의 모델</small>
          </h3>
          <div className="settings-row">
            <ActionButton
              className="btn"
              busyLabel="여는 중…"
              run={() =>
                attempt(async () => {
                  const r = await api.openRouterLogin!()
                  window.location.assign(r.url)
                })
              }
            >
              로그인해서 연결
            </ActionButton>
            <span className="field-help">
              OpenRouter 페이지에서 로그인하고 허락하면 이 화면으로 돌아옵니다. 변경 내용이 그 서비스로 전송되고, 요금은 OpenRouter의 내 계정에서 나갑니다.
            </span>
          </div>
        </div>
      </div>

      <details className="fold" open={status.connected && status.provider !== 'local' ? true : undefined}>
        <summary>
          <span className="fold-title">고급: API 키로 직접 연결</span>
          <span className="dim">Anthropic, OpenAI, Gemini 같은 서비스의 키가 이미 있을 때</span>
        </summary>
        <div className="fold-body connect-advanced">
          <p className="field-help">
            키를 넣어 연결하면 입력 형식, 승인한 규칙, 두 브랜치의 변경 내용이 그 서비스로 전송되고, 요금은 그 서비스의 내 계정에서 나갑니다.
          </p>
          <ol className="connect-steps">
            <li>
              Claude는{' '}
              <a href="https://platform.claude.com/settings/keys" target="_blank" rel="noreferrer">
                platform.claude.com
              </a>
              , OpenAI는{' '}
              <a href="https://platform.openai.com/api-keys" target="_blank" rel="noreferrer">
                platform.openai.com
              </a>
              에서 키를 만듭니다. 쓰는 돈에 월 한도를 걸어 두기를 권합니다.
            </li>
            <li>아래 키 칸에 붙여 넣으면 키 모양을 보고 서비스가 골라집니다. 알 수 없는 모양이거나 다르면 서비스를 직접 고릅니다.</li>
            <li>싸게 쓰려면 모델에 claude-haiku-5-5나 gpt-5-nano를 적고 연결을 누릅니다.</li>
            <li>위의 "연결 시험"으로 답이 오는지 봅니다. 그만 쓰려면 "AI 없이 쓰기"를 누르면 이 PC에서 키가 지워집니다.</li>
          </ol>
      <div className="field">
        <label className="field-label" htmlFor="ai-provider">
          서비스
        </label>
        <div className="field-body">
          <select id="ai-provider" value={provider} onChange={(e) => { setProvider(e.target.value); setModel(''); setBaseUrl(''); setApiKey(''); setPicked(true); setDetected(null) }}>
            {status.providers.map((x) => (
              <option key={x.id} value={x.id}>
                {x.title}
              </option>
            ))}
          </select>
        </div>
      </div>
      {editableUrl && (
        <div className="field">
          <label className="field-label" htmlFor="ai-url">
            주소
          </label>
          <div className="field-body">
            <input id="ai-url" className="text" type="text" inputMode="url" autoComplete="off" spellCheck={false} placeholder={p?.baseUrl ?? 'https://…/v1'} value={baseUrl} onChange={(e) => setBaseUrl(e.target.value)} />
            <span className="field-help">OpenAI와 같은 형식(/chat/completions)을 받는 주소입니다. https만 되고, 이 PC 안의 주소는 http도 됩니다. 주소를 바꾸면 키를 다시 넣어야 합니다.</span>
          </div>
        </div>
      )}
      <div className="field">
        <label className="field-label" htmlFor="ai-model">
          모델
        </label>
        <div className="field-body">
          <input id="ai-model" className="text" type="text" autoComplete="off" spellCheck={false} placeholder={p?.defaultModel ?? '모델 이름'} value={model} onChange={(e) => setModel(e.target.value)} />
          <span className="field-help">{p?.defaultModel ? `비워 두면 ${p.defaultModel} 모델을 씁니다.` : '그 서비스에서 쓰는 모델 이름을 그대로 적습니다.'}</span>
        </div>
      </div>
      <div className="field">
        <label className="field-label" htmlFor="ai-key">
          키 {p && !p.keyRequired && <small>없어도 됨</small>}
        </label>
        <div className="field-body">
          <input id="ai-key" className="text" type="password" autoComplete="off" spellCheck={false} placeholder={keyKept ? '저장된 키를 그대로 씁니다' : '키 붙여 넣기'} value={apiKey}
            onChange={(e) => {
              const key = e.target.value
              setApiKey(key)
              const guess = picked ? null : providerOfKey(key)
              if (guess && status.providers.some((x) => x.id === guess)) {
                if (guess !== provider) {
                  setProvider(guess)
                  setModel('')
                  setBaseUrl('')
                }
                setDetected(guess)
              } else {
                setDetected(null)
              }
            }}
          />
          {unknownKey && (
            <span className="field-help" role="alert">
              키 모양으로 서비스를 알 수 없습니다. 키가 엉뚱한 곳으로 가지 않게, 위의 "서비스"에서 이 키를 만든 곳을 직접 골라 주세요.
            </span>
          )}
          {detected && detected === provider && (
            <span className="field-help" role="status">
              키 모양을 보고 {p?.title}로 골랐습니다{p?.defaultModel ? `(모델 ${p.defaultModel})` : ''}. 다른 서비스의 키라면 위에서 서비스를 바꿔 주세요.
            </span>
          )}
          <span className="field-help">
            이 PC의 파일에만 저장되고 화면에 다시 보여 주지 않습니다.{' '}
            {p?.keyPage && (
              <a href={p.keyPage} target="_blank" rel="noreferrer">
                키 만드는 곳
              </a>
            )}
          </span>
        </div>
      </div>
      <div className="settings-row">
        <ActionButton className="btn btn-primary" busyLabel="저장하고 답이 오는지 확인하는 중…" run={save}>
          {sameProvider ? '바꾼 내용 저장' : '연결'}
        </ActionButton>
        <span className="field-help">저장한 뒤 짧은 글 하나를 보내 답이 오는지 바로 확인합니다. 키를 쓰는 서비스는 요금이 아주 조금 들 수 있습니다.</span>
          </div>
        </div>
      </details>
    </section>
  )
}

/** AI 연결을 길마다 처음부터 끝까지 적은 안내서 */
const AI_SETUP_GUIDE = 'https://github.com/mergeguard-dev/MergeGuard/blob/main/docs/AI-SETUP.ko.md'

/**
 * 키의 앞부분으로 어느 서비스의 키인지 짐작한다. 서버의 AiSettings.providerOfKey와 같은 규칙이다.
 * 모르는 모양이면 null. 그때는 사람이 서비스를 고르기 전까지 연결하지 않는다.
 */
export function providerOfKey(key: string): string | null {
  const k = key.trim()
  if (k.startsWith('sk-ant-')) return 'anthropic'
  if (k.startsWith('sk-or-')) return 'openrouter'
  if (k.startsWith('AIza')) return 'gemini'
  // 그냥 sk-로 시작하는 키는 여러 회사가 쓰므로 짐작하지 않는다. 틀리면 키가 다른 회사로 나간다
  if (k.startsWith('sk-proj-') || k.startsWith('sk-svcacct-') || k.startsWith('sk-admin-')) return 'openai'
  return null
}

const gb = (bytes: number) => (bytes / 1e9).toFixed(1)

/**
 * 키도 계정도 없이 쓰는 무료 모델. 누름 한 번으로 끝까지 간다: 모델을 돌리는 프로그램(Ollama)이 없으면 서버가 받아 켜고,
 * 작은 모델을 받아 연결한다. 서버가 직접 받을 수 없는 PC에서는 Ollama를 설치할 곳을 알려 준다.
 */
function LocalModel({ connected, onConnected }: { connected: boolean; onConnected: () => void }) {
  const api = useApi()
  const [s, setS] = useState<LocalAiStatus | null>(null)
  const [error, setError] = useState<Error | null>(null)
  const [asked, setAsked] = useState(false)
  // 다른 AI가 연결돼 있으면 서버가 먼저 묻게 한다. 그 안내문을 그대로 보여 준다.
  const [confirming, setConfirming] = useState<string | null>(null)
  // 받을 모델. 고르지 않으면 지금 모델(연결돼 있으면 그것, 아니면 기본)
  const [pick, setPick] = useState<string | null>(null)
  // zstd를 설치했는지 다시 봤는데 아직 없을 때 알려 준다
  const [rechecked, setRechecked] = useState(false)
  useEffect(() => {
    void api.getLocalAi!().then(setS).catch(() => undefined)
  }, [api])
  const working = s?.state === 'installing' || s?.state === 'starting' || s?.state === 'pulling'
  useEffect(() => {
    if (!working) return
    const t = window.setInterval(() => {
      void api.getLocalAi!().then((n) => n && setS(n)).catch(() => undefined)
    }, 1500)
    return () => window.clearInterval(t)
  }, [working, api])
  // 받기가 끝나면 서버가 연결까지 해 둔다. 위쪽 상태를 다시 읽게 한다.
  useEffect(() => {
    if (asked && s?.state === 'ready') {
      setAsked(false)
      onConnected()
    }
  }, [asked, s?.state, onConnected])
  if (!s) return null
  const choices = s.choices ?? []
  const chosen = pick ?? s.model
  const choice = choices.find((c) => c.model === chosen)
  const modelGb = choice && choice.bytes > 0 ? `약 ${gb(choice.bytes)}GB` : '약 1GB'
  const switching = s.state === 'ready' && connected && chosen !== s.model
  // 연결하지 않은 채 다른 모델을 고르면, 받아 둔 기본 모델이 있어도 고른 모델은 새로 받아야 한다
  const shown = s.state === 'ready' && !connected && chosen !== s.model ? 'no_model' : s.state
  const start = async (replace: boolean) => {
    setError(null)
    setConfirming(null)
    try {
      setAsked(true)
      setS(await api.setupLocalAi!(replace, chosen !== s.model ? chosen : undefined))
    } catch (e) {
      setAsked(false)
      if (!replace && e instanceof ApiError && e.code === 'AI_ALREADY_CONNECTED') {
        setConfirming(e.message)
        return
      }
      setError(e as Error)
    }
  }
  const setup = () => start(false)
  const pct = s.total ? Math.floor(((s.completed ?? 0) / s.total) * 100) : null
  const canInstall = !!s.runtime?.canInstall
  const runtimeGb = s.runtime && !s.runtime.installed && s.runtime.bytes > 0 ? gb(s.runtime.bytes) : null
  const caution = '작은 모델이라 제안이 서툴고 설명이 틀릴 수 있습니다. 입력 값을 직접 보고 실행할지 정하세요.'
  return (
    <div className="local-model">
      {s.state === 'not_running' && !canInstall && s.runtime?.missing === 'zstd' && (
        <div className="need-tool">
          <p>
            이 PC에 압축을 푸는 도구 <code>zstd</code>가 없어서 "무료 모델 설치하고 연결" 단추를 보여 주지 못했습니다. 터미널에서 아래 한 줄로 설치한 뒤 "다시 확인"을
            누르면 단추가 생깁니다. MergeGuard를 다시 켜지 않아도 됩니다.
          </p>
          <CommandLine text="sudo apt install zstd" />
          <p className="field-help">
            Ubuntu와 Debian의 명령입니다. Fedora는 <code>sudo dnf install zstd</code>, Arch는 <code>sudo pacman -S zstd</code>입니다.
          </p>
          <div className="settings-row">
            <ActionButton
              className="btn"
              busyLabel="확인하는 중…"
              run={async () => {
                const n = await api.getLocalAi!().catch(() => null)
                if (!n) return
                setS(n)
                setRechecked(!n.runtime?.canInstall && n.state === 'not_running')
              }}
            >
              다시 확인
            </ActionButton>
            {rechecked && (
              <span className="field-help" role="status">
                아직 zstd를 찾지 못했습니다. 설치가 끝났는지 확인해 주세요.
              </span>
            )}
          </div>
          <p className="field-help">
            zstd를 설치하지 않고{' '}
            <a href="https://ollama.com/download" target="_blank" rel="noreferrer">
              ollama.com/download
            </a>
            에서 Ollama를 직접 설치해 켜 두어도 됩니다.
          </p>
        </div>
      )}
      {s.state === 'not_running' && !canInstall && s.runtime?.missing !== 'zstd' && (
        <p>
          이 PC에서 Ollama가 켜져 있지 않습니다.{' '}
          <a href="https://ollama.com/download" target="_blank" rel="noreferrer">
            ollama.com/download
          </a>
          에서 설치해 켠 뒤 이 화면을 다시 열어 주세요. 무료이고 계정이 필요 없습니다.
        </p>
      )}
      {((shown === 'not_running' && canInstall) || shown === 'no_model') && (
        <div className="settings-row">
          <ActionButton className="btn btn-primary" busyLabel="시작하는 중…" run={setup}>
            무료 모델 설치하고 연결
          </ActionButton>
          <span className="field-help">
            {s.state === 'not_running'
              ? `모델을 돌리는 프로그램(Ollama${runtimeGb ? `, 약 ${runtimeGb}GB` : ''})${runtimeGb ? '과' : '을 켜고'} ${chosen} 모델(${modelGb})을 이 PC에 ${runtimeGb ? '받아 켭니다' : '받습니다'}. `
              : `${chosen} 모델을 이 PC에 내려받습니다(${modelGb}). `}
            변경 내용이 이 PC 밖으로 나가지 않습니다. {caution}
          </span>
        </div>
      )}
      {s.state === 'installing' && (
        <p role="status">
          <span className="spinner" aria-hidden /> 모델을 돌리는 프로그램 받는 중{pct != null ? ` ${pct}%` : ''}{' '}
          {s.total ? <span className="dim">{gb(s.completed ?? 0)} / {gb(s.total)}GB. 이 화면을 닫아도 계속 받습니다.</span> : null}
        </p>
      )}
      {s.state === 'starting' && (
        <p role="status">
          <span className="spinner" aria-hidden /> 모델을 돌리는 프로그램을 켜는 중
        </p>
      )}
      {s.state === 'pulling' && (
        <p role="status">
          <span className="spinner" aria-hidden /> {s.model} 받는 중{pct != null ? ` ${pct}%` : ''} <span className="dim">{s.status}</span>
        </p>
      )}
      {choices.length > 1 && !working && (
        <fieldset className="model-pick">
          <legend>받을 모델</legend>
          {choices.map((c) => (
            <label key={c.model}>
              <input type="radio" name="local-model" value={c.model} checked={chosen === c.model} onChange={() => setPick(c.model)} />{' '}
              <strong>{c.model}</strong>{' '}
              <span className="dim">
                {[c.standard ? '기본' : null, c.bytes > 0 ? `약 ${gb(c.bytes)}GB` : null, c.license ? `${c.license} 라이선스` : null].filter(Boolean).join(', ')}
              </span>
              {c.slow && (
                <span className="field-help">
                  {' '}
                  더 크고 느립니다. 그래픽 카드가 없는 PC에서는 요청 하나에 몇 분씩 걸립니다(그래픽 카드 없는 리눅스에서 5분을 넘겼습니다). 디스크와 메모리도 더 씁니다.
                </span>
              )}
            </label>
          ))}
        </fieldset>
      )}
      {s.state === 'ready' && connected && !switching && <p>{s.model} 모델로 연결돼 있습니다. 변경 내용이 이 PC 밖으로 나가지 않습니다.</p>}
      {switching && (
        <div className="settings-row">
          <ActionButton className="btn btn-primary" busyLabel="바꾸는 중…" run={setup}>
            {chosen}(으)로 바꾸기
          </ActionButton>
          <span className="field-help">지금은 {s.model} 모델로 연결돼 있습니다. 없으면 이 PC에 내려받은 뒤 바꿉니다({modelGb}).</span>
        </div>
      )}
      {shown === 'ready' && !connected && (
        <div className="settings-row">
          <ActionButton className="btn btn-primary" busyLabel="연결하는 중…" run={setup}>
            받아 둔 무료 모델로 연결
          </ActionButton>
          <span className="field-help">
            {s.model} 모델이 이 PC에 있습니다. {caution}
          </span>
        </div>
      )}
      {confirming && (
        <div className="settings-row" role="alertdialog" aria-label="연결 바꾸기 확인">
          <span>{confirming}. 바꿀까요?</span>
          <ActionButton className="btn btn-primary" busyLabel="바꾸는 중…" run={() => start(true)}>
            무료 모델로 바꾸기
          </ActionButton>
          <button type="button" className="btn" onClick={() => setConfirming(null)}>
            그대로 두기
          </button>
        </div>
      )}
      {s.error && !working && (
        <>
          <p className="field-error" role="alert">
            {s.error}
          </p>
          {s.errorCode && <GuideHint code={s.errorCode} from={currentPath()} />}
        </>
      )}
      {error && <ErrorBox error={error} title="하지 못했습니다" />}
    </div>
  )
}

/**
 * Claude Code를 쓰는 사람을 위한 길. MergeGuard가 Claude 로그인을 받거나 대신 쓰지 않는다:
 * 로그인은 Claude Code가 맡고, 사용자가 그 안에서 플러그인 명령을 친다. 여기서는 있는지 보고 순서만 알려 준다.
 */
function ClaudeCodeWay() {
  const api = useApi()
  const [tick, setTick] = useState(0)
  const [loaded] = useAsync(() => api.getClaudeCode!(), [api, tick])
  const [last, setLast] = useState<ClaudeCodeStatus | null>(null)
  useEffect(() => {
    if (loaded.state === 'ready' && loaded.data) setLast(loaded.data)
  }, [loaded])
  const c = last
  if (!c) return loaded.state === 'ready' ? <p className="field-help">이 서버에서는 Claude Code가 있는지 확인할 수 없습니다.</p> : null
  return (
    <div className="local-model">
      {c.installed ? (
        <>
          <p>
            이 PC에 Claude Code{c.version ? ` ${c.version}` : ''}가 있습니다. 로그인은 Claude Code가 맡으므로 여기서 따로 연결할 것은 없습니다.
          </p>
          <ol className="connect-steps">
            <li>
              점검할 저장소 폴더에서 터미널을 열고 아래 명령으로 Claude Code를 엽니다.
              <CommandLine text={c.start} />
            </li>
            <li>
              열린 Claude Code에 아래 명령을 칩니다. 두 브랜치를 읽고 시험할 상황을 제안한 뒤 결과를 이 화면에 남깁니다.
              <CommandLine text={c.check} />
            </li>
          </ol>
        </>
      ) : (
        <>
          <p>이 PC에서 Claude Code를 찾지 못했습니다. 쓰려면 아래 순서로 설치하고 로그인합니다.</p>
          <ol className="connect-steps">
            <li>
              {c.os === 'windows' ? 'PowerShell을 열고' : '터미널을 열고'} 아래 명령으로 설치합니다.
              <CommandLine text={c.install} />
            </li>
            <li>
              새 터미널에서 <code>claude</code>를 실행하고, 열리는 브라우저에서 로그인합니다. Claude Pro 이상의 요금제나 Console 계정이 있어야 합니다.
            </li>
            <li>
              <button type="button" className="btn btn-sm" onClick={() => setTick((x) => x + 1)}>
                다시 확인
              </button>{' '}
              을 누르면 다음 순서가 나옵니다.
            </li>
          </ol>
        </>
      )}
      <p className="field-help">MergeGuard는 Claude 로그인을 받거나 대신 쓰지 않습니다. 요금과 사용량은 내 Claude Code 계정의 것입니다.</p>
    </div>
  )
}

function GithubPanel() {
  const api = useApi()
  const [loaded, reload] = useAsync(() => api.getGithub!(), [api])
  const [status, setStatus] = useState<GithubStatus | null>(null)
  const [error, setError] = useState<Error | null>(null)
  useEffect(() => {
    if (loaded.state === 'ready' && loaded.data) setStatus(loaded.data)
  }, [loaded])
  // 코드를 넣고 허락하는 동안 상태를 다시 읽는다.
  const waiting = !!status?.pending
  useEffect(() => {
    if (!waiting) return
    const t = window.setInterval(() => {
      void api.getGithub!().then((s) => s && setStatus(s)).catch(() => undefined)
    }, 2000)
    return () => window.clearInterval(t)
  }, [waiting, api])
  if (loaded.state === 'loading' && !status) return <Loading what="GitHub 로그인 상태를 불러오는 중" />
  if (loaded.state === 'error') return <ErrorBox error={loaded.error} onRetry={reload} />
  if (!status) return null
  const attempt = async (fn: () => Promise<GithubStatus>) => {
    setError(null)
    try {
      setStatus(await fn())
    } catch (e) {
      setError(e as Error)
    }
  }
  return (
    <section className="panel" aria-labelledby="h-gh">
      <div className="panel-head">
        <h2 id="h-gh">GitHub 로그인</h2>
        {status.connected ? <Badge tone="ok">로그인됨{status.login ? `: ${status.login}` : ''}</Badge> : <Badge tone="muted">로그인 안 함</Badge>}
      </div>
      <p className="settings-lead">
        비공개 저장소를 주소만으로 가져오고 새로 고치려면 로그인합니다. 공개 저장소이거나 이 PC의 git이 이미 로그인돼 있으면 필요 없습니다. MergeGuard 계정은
        없습니다. GitHub는 이런 앱에 비공개 저장소를 읽기만 하는 권한을 따로 두지 않아, 허락 화면에는 저장소 전체 권한(repo)으로 나옵니다. MergeGuard는 이 토큰을
        저장소를 받아 오는 데에만 쓰고 저장소에 아무것도 쓰지 않습니다.
      </p>
      {error && <ErrorBox error={error} title="하지 못했습니다" />}
      {status.error && !status.pending && (
        <p className="banner banner-warn" role="alert">
          {status.error}
        </p>
      )}
      {status.pending && (
        <div className="device-code" role="status">
          <p>
            <a href={status.pending.verificationUri} target="_blank" rel="noreferrer">
              {status.pending.verificationUri.replace(/^https:\/\//, '')}
            </a>
            을 열고 이 코드를 넣어 주세요. 허락하면 이 화면이 자동으로 바뀝니다.
          </p>
          <strong className="device-code-value">{status.pending.userCode}</strong>
        </div>
      )}
      <div className="settings-row">
        {!status.connected && (
          <ActionButton className="btn btn-primary" busyLabel="코드 받는 중…" run={() => attempt(() => api.githubLogin!())}>
            {status.pending ? '코드 새로 받기' : 'GitHub 로그인'}
          </ActionButton>
        )}
        {(status.connected || status.pending) && (
          <ActionButton className="btn" busyLabel="지우는 중…" run={() => attempt(() => api.githubLogout!())}>
            {status.connected ? '로그아웃' : '취소'}
          </ActionButton>
        )}
        {status.connected && (
          <span className="field-help">
            이 PC에서 토큰을 지웁니다. 허락 자체는 GitHub 설정의 Applications에서 거둘 수 있습니다. <a href={href('/')}>저장소 가져오기</a>
          </span>
        )}
      </div>
    </section>
  )
}
