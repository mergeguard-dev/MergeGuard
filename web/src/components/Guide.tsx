import { Component, type ReactNode } from 'react'
import { OS_NAME, detectOs, findGuide, guidePath, hasGuide, rememberError, seenError, type Guide, type Os } from '../guides/guides'
import { href } from '../router'

const OSES: Os[] = ['mac', 'windows', 'linux']

/** 오류가 난 화면의 주소에서 프로젝트 화면 주소를 찾는다. 없으면 null */
function projectPath(from: string | null) {
  if (!from) return null
  const direct = from.match(/^\/projects\/[^/?]+/)
  if (direct) return direct[0]
  const id = new URLSearchParams(from.split('?')[1] ?? '').get('project')
  return id ? `/projects/${encodeURIComponent(id)}` : null
}

/** 안내의 바로 가기 버튼 하나. 갈 곳이 정해지지 않으면 첫 화면으로 보낸다 */
function GuideButton({ guide, from, onRetry }: { guide: Guide; from: string | null; onRetry?: () => void }) {
  const a = guide.action
  if (!a) return null
  if (a.href)
    return (
      <a className="btn btn-primary" href={a.href} target="_blank" rel="noreferrer">
        {a.label}
      </a>
    )
  if (a.to === 'retry') {
    if (onRetry)
      return (
        <button className="btn btn-primary" onClick={onRetry}>
          {a.label}
        </button>
      )
    return (
      <a className="btn btn-primary" href={href(from ?? '/')}>
        {from ? '오류가 난 화면으로 돌아가 다시 시도' : '첫 화면으로'}
      </a>
    )
  }
  if (a.to === 'project') {
    const p = projectPath(from)
    return (
      <a className="btn btn-primary" href={href(p ?? '/')}>
        {p ? a.label : '내 저장소에서 프로젝트 고르기'}
      </a>
    )
  }
  const to = a.to === 'settings' ? '/settings' : a.to === 'new' ? '/new' : '/'
  return (
    <a className="btn btn-primary" href={href(to)}>
      {a.label}
    </a>
  )
}

/** 코드 하나의 원인, 할 일, 바로 가기. AI를 부르지 않는 고정된 글이다 */
export function GuideBody({ guide, from = null, onRetry, os = detectOs() }: { guide: Guide; from?: string | null; onRetry?: () => void; os?: Os }) {
  const mine = guide.stepsByOs?.[os] ?? []
  const others = OSES.filter((o) => o !== os && guide.stepsByOs?.[o]?.length)
  return (
    <div className="guide">
      <div className="guide-part">
        <h3>왜 생겼나</h3>
        <p>{guide.cause}</p>
      </div>
      <div className="guide-part">
        <h3>이렇게 하세요</h3>
        <ol className="guide-steps">
          {guide.steps.map((s) => (
            <li key={s}>{s}</li>
          ))}
          {mine.map((s) => (
            <li key={s}>
              <span className="guide-os">{OS_NAME[os]}</span> {s}
            </li>
          ))}
        </ol>
        {others.length > 0 && (
          <details className="guide-others">
            <summary>다른 운영체제에서는</summary>
            <ul>
              {others.flatMap((o) =>
                (guide.stepsByOs?.[o] ?? []).map((s) => (
                  <li key={o + s}>
                    <span className="guide-os">{OS_NAME[o]}</span> {s}
                  </li>
                )),
              )}
            </ul>
          </details>
        )}
      </div>
      <div className="guide-actions">
        <GuideButton guide={guide} from={from} onRetry={onRetry} />
      </div>
    </div>
  )
}

/** 오류 안내 화면의 본문. 방금 난 오류의 문장과 세부 항목이 남아 있으면 함께 보여 준다 */
export function ErrorGuide({ code, from = null, onRetry }: { code: string; from?: string | null; onRetry?: () => void }) {
  const guide = findGuide(code)
  const seen = seenError(code)
  return (
    <section className="block error-guide">
      <div className="block-head">
        <h2>오류 안내</h2>
        <code>{code}</code>
      </div>
      {seen && (seen.message || seen.details.length > 0) && (
        <div className="guide-seen" role="alert">
          <strong>방금 난 오류</strong>
          {seen.message && <p>{seen.message}</p>}
          {seen.details.length > 0 && (
            <ul>
              {seen.details.map((d) => (
                <li key={d}>
                  <code>{d}</code>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
      {!hasGuide(code) && guide.code === 'UNKNOWN' && <p className="dim">코드 {code}에 맞춘 안내가 아직 없어 공통 안내를 보여 드립니다.</p>}
      <GuideBody guide={guide} from={from} onRetry={onRetry} />
    </section>
  )
}

/** 오류 옆에 붙이는 한 줄: 원인과 안내 화면으로 가는 링크 */
export function GuideHint({ code, from }: { code: string; from: string }) {
  const guide = findGuide(code)
  return (
    <p className="guide-hint">
      <span>{guide.cause}</span>{' '}
      <a href={href(guidePath(code, from))}>해결 방법 보기</a>
    </p>
  )
}

/** 화면을 그리다 난 오류를 잡아 빈 화면 대신 안내를 보여 준다 */
export class ErrorBoundary extends Component<{ resetKey: string; children: ReactNode }, { error: Error | null }> {
  state: { error: Error | null } = { error: null }
  static getDerivedStateFromError(error: Error) {
    return { error }
  }
  componentDidCatch(error: Error) {
    rememberError({ code: 'SCREEN_CRASHED', message: error.message })
  }
  componentDidUpdate(prev: { resetKey: string }) {
    // 다른 화면으로 옮기면 다시 그려 본다
    if (prev.resetKey !== this.props.resetKey && this.state.error) this.setState({ error: null })
  }
  render() {
    if (!this.state.error) return this.props.children
    return (
      <div className="page">
        <ErrorGuide code="SCREEN_CRASHED" from={this.props.resetKey} onRetry={() => this.setState({ error: null })} />
      </div>
    )
  }
}
