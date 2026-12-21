import { useEffect, useState } from 'react'
import { ApiError } from '../api/client'
import type { AiProvider, AiStatus, GithubStatus, LocalAiStatus } from '../api/types'
import { ActionButton, Badge, ErrorBox, Loading } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'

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
  const [error, setError] = useState<Error | null>(null)
  const [note, setNote] = useState<string | null>(back === 'connected' ? 'OpenRouter에 연결했습니다.' : null)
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
  const save = () =>
    attempt(async () => {
      const next = await api.connectAi!({ provider, model: model.trim() || undefined, baseUrl: baseUrl.trim() || undefined, apiKey: apiKey.trim() || undefined })
      setStatus(next)
      setApiKey('')
      setModel(next.model ?? '')
      setNote('저장했습니다. "연결 시험"으로 실제로 답이 오는지 확인할 수 있습니다.')
    })
  const sameProvider = status.connected && status.provider === provider
  // 저장된 키는 같은 서비스의 같은 주소에서만 다시 쓴다. 주소를 바꾸면 키를 다시 넣어야 한다.
  const keyKept = sameProvider && !!status.keySet && (!baseUrl.trim() || baseUrl.trim().replace(/\/$/, '') === (status.baseUrl ?? ''))
  const editableUrl = !!p && (p.baseUrl == null || p.id === 'local') && p.id !== 'anthropic'
  return (
    <section className="panel" aria-labelledby="h-ai">
      <div className="panel-head">
        <h2 id="h-ai">AI 연결</h2>
        {status.connected ? <Badge tone="ok">연결됨: {status.title} ({status.model})</Badge> : <Badge tone="muted">AI 없이 쓰는 중</Badge>}
      </div>
      <p className="settings-lead">
        가진 AI를 연결하면 "연결한 AI에게 맡기기"로 두 브랜치의 변경을 읽고 시험할 상황을 제안받습니다. 그때 입력 형식, 승인한 규칙, 두 브랜치의 변경 내용이
        연결한 서비스로 전송되고, 요금은 그 서비스의 내 계정에서 나갑니다. 가진 AI가 없다면 서비스에서 "이 PC에서 도는 모델"을 고르면 무료 모델을 받아 쓸 수
        있습니다. Claude Code를 쓴다면 연결 없이 <code>/mergeguard:check</code>로도 됩니다.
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
      {error && <ErrorBox error={error} title="하지 못했습니다" />}

      <div className="field">
        <label className="field-label" htmlFor="ai-provider">
          서비스
        </label>
        <div className="field-body">
          <select id="ai-provider" value={provider} onChange={(e) => { setProvider(e.target.value); setModel(''); setBaseUrl(''); setApiKey('') }}>
            {status.providers.map((x) => (
              <option key={x.id} value={x.id}>
                {x.title}
              </option>
            ))}
          </select>
          {provider === 'openrouter' && (
            <div className="settings-row">
              <ActionButton
                className="btn btn-primary"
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
              <span className="field-help">OpenRouter 페이지에서 로그인하고 허락하면 이 화면으로 돌아옵니다. 계정 하나로 여러 회사의 모델을 고를 수 있습니다. 아래에 키를 직접 넣어도 됩니다.</span>
            </div>
          )}
          {provider === 'local' && api.getLocalAi && <LocalModel onConnected={() => void api.getAi!().then((s) => s && (setStatus(s), setModel(s.model ?? ''), setBaseUrl(s.baseUrl ?? '')))} />}
          {provider === 'local' && <span className="field-help">Ollama처럼 이 PC에서 도는 모델 서버에 연결합니다. localhost나 127.0.0.1 주소만 받으므로 변경 내용이 이 PC 밖으로 나가지 않습니다. 모델 서버는 따로 설치해 켜 두어야 합니다.</span>}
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
          <input id="ai-key" className="text" type="password" autoComplete="off" spellCheck={false} placeholder={keyKept ? '저장된 키를 그대로 씁니다' : '키 붙여 넣기'} value={apiKey} onChange={(e) => setApiKey(e.target.value)} />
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
        <ActionButton className="btn btn-primary" busyLabel="저장 중…" run={save}>
          {sameProvider ? '바꾼 내용 저장' : '연결'}
        </ActionButton>
        {status.connected && (
          <>
            <ActionButton
              className="btn"
              busyLabel="보내는 중…"
              title="짧은 글 하나를 보내 봅니다. 요금이 아주 조금 들 수 있습니다"
              run={() =>
                attempt(async () => {
                  const r = await api.testAi!()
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
                  setNote('연결을 끊고 이 PC에서 키를 지웠습니다.')
                })
              }
            >
              AI 없이 쓰기
            </ActionButton>
          </>
        )}
      </div>
    </section>
  )
}

/** 키도 계정도 없이 쓰는 무료 모델. Ollama가 켜져 있으면 작은 모델을 받아 연결한다. */
function LocalModel({ onConnected }: { onConnected: () => void }) {
  const api = useApi()
  const [s, setS] = useState<LocalAiStatus | null>(null)
  const [error, setError] = useState<Error | null>(null)
  const [asked, setAsked] = useState(false)
  // 다른 AI가 연결돼 있으면 서버가 먼저 묻게 한다. 그 안내문을 그대로 보여 준다.
  const [confirming, setConfirming] = useState<string | null>(null)
  useEffect(() => {
    void api.getLocalAi!().then(setS).catch(() => undefined)
  }, [api])
  const pulling = s?.state === 'pulling'
  useEffect(() => {
    if (!pulling) return
    const t = window.setInterval(() => {
      void api.getLocalAi!().then((n) => n && setS(n)).catch(() => undefined)
    }, 1500)
    return () => window.clearInterval(t)
  }, [pulling, api])
  // 받기가 끝나면 서버가 연결까지 해 둔다. 위쪽 상태를 다시 읽게 한다.
  useEffect(() => {
    if (asked && s?.state === 'ready') {
      setAsked(false)
      onConnected()
    }
  }, [asked, s?.state, onConnected])
  if (!s) return null
  const start = async (replace: boolean) => {
    setError(null)
    setConfirming(null)
    try {
      setAsked(true)
      setS(await api.setupLocalAi!(replace))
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
  return (
    <div className="local-model">
      {s.state === 'not_running' && (
        <p>
          이 PC에서 Ollama가 켜져 있지 않습니다.{' '}
          <a href="https://ollama.com/download" target="_blank" rel="noreferrer">
            ollama.com/download
          </a>
          에서 설치해 켠 뒤 이 화면을 다시 열어 주세요. 무료이고 계정이 필요 없습니다.
        </p>
      )}
      {s.state === 'no_model' && (
        <div className="settings-row">
          <ActionButton className="btn btn-primary" busyLabel="시작하는 중…" run={setup}>
            무료 모델 받아서 연결
          </ActionButton>
          <span className="field-help">
            {s.model} 모델을 이 PC에 내려받습니다(약 1GB). 작은 모델이라 제안이 서툴고 설명이 틀릴 수 있습니다. 입력 값을 직접 보고 실행할지 정하세요.
          </span>
        </div>
      )}
      {s.state === 'pulling' && (
        <p role="status">
          <span className="spinner" aria-hidden /> {s.model} 받는 중{pct != null ? ` ${pct}%` : ''} <span className="dim">{s.status}</span>
        </p>
      )}
      {s.state === 'ready' && (
        <div className="settings-row">
          <ActionButton className="btn" busyLabel="연결하는 중…" run={setup}>
            받아 둔 무료 모델로 연결
          </ActionButton>
          <span className="field-help">{s.model} 모델이 이 PC에 있습니다.</span>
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
      {s.error && s.state !== 'pulling' && (
        <p className="field-error" role="alert">
          {s.error}
        </p>
      )}
      {error && <ErrorBox error={error} title="하지 못했습니다" />}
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
