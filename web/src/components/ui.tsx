import { useEffect, useState, type ReactNode } from 'react'
import { currentPath, rememberError } from '../guides/guides'
import { GuideHint } from './Guide'
import type { Tone } from '../model/labels'

const PATH: Record<Tone, ReactNode> = {
  ok: <path d="M4.5 8.3l2.4 2.4 4.6-5" />,
  bad: <path d="M5.3 5.3l5.4 5.4M10.7 5.3l-5.4 5.4" />,
  warn: <path d="M8 4.4v4.4M8 11.3v.2" />,
  info: <path d="M8 7.4v4M8 4.7v.2" />,
  muted: <path d="M5 8h6" />,
  busy: <path d="M8 4.8V8l2 1.4" />,
}

const ICON = {
  sun: <><circle cx="12" cy="12" r="3.6" /><path d="M12 3.5v2M12 18.5v2M3.5 12h2M18.5 12h2M6 6l1.4 1.4M16.6 16.6L18 18M6 18l1.4-1.4M16.6 7.4L18 6" /></>,
  moon: <path d="M19.5 14.2A8 8 0 0 1 9.8 4.5a7.2 7.2 0 1 0 9.7 9.7z" />,
  monitor: <><rect x="3.5" y="5" width="17" height="11.5" rx="2" /><path d="M9 20h6M12 16.5V20" /></>,
} as const

export function Icon({ name }: { name: keyof typeof ICON }) {
  return (
    <svg className="icon" viewBox="0 0 24 24" width="16" height="16" aria-hidden>
      {ICON[name]}
    </svg>
  )
}

/** 첫 화면에 아직 점검이 없을 때 보이는 병합 그림의 윤곽 */
export function GhostGraph() {
  return (
    <svg className="ghost-graph" viewBox="0 0 320 120" aria-hidden>
      <path className="gn" d="M30 60h30" />
      <path className="ln-a" d="M60 60c30 0 24-34 54-34h72c30 0 24 34 54 34" />
      <path className="ln-b" d="M60 60c30 0 24 34 54 34h72c30 0 24-34 54-34" />
      <path className="gn" d="M240 60h34" />
      <circle className="gn" cx="30" cy="60" r="7" />
      <circle className="ln-a" cx="150" cy="26" r="7" />
      <rect className="ln-b" x="143" y="87" width="14" height="14" rx="3" />
      <circle className="gn" cx="284" cy="60" r="12" />
    </svg>
  )
}

export function StatusIcon({ tone }: { tone: Tone }) {
  return (
    <svg className={`st-icon st-${tone}`} viewBox="0 0 16 16" width="16" height="16" aria-hidden>
      <circle cx="8" cy="8" r="7.5" />
      {PATH[tone]}
    </svg>
  )
}

/** 색과 함께 반드시 글자를 쓰는 상태 표시 */
export function Badge({ tone, children, title, size = 'md' }: { tone: Tone; children: ReactNode; title?: string; size?: 'sm' | 'md' | 'lg' }) {
  return (
    <span className={`badge badge-${tone} badge-${size}`} title={title}>
      <StatusIcon tone={tone} />
      {/* 글자는 한 요소로 묶어 줄바꿈과 화면 읽기가 끊기지 않게 한다 */}
      <span>{children}</span>
    </span>
  )
}

/** 누르면 바로 반응하고, 처리 중에는 폭을 유지한 채 진행을 알리는 버튼 */
export function ActionButton({ run, busyLabel, children, className = 'btn', disabled, title }: { run: () => Promise<void>; busyLabel: string; children: ReactNode; className?: string; disabled?: boolean; title?: string }) {
  const [busy, setBusy] = useState(false)
  return (
    <button
      className={className}
      title={title}
      disabled={disabled}
      aria-busy={busy}
      onClick={() => {
        if (busy) return
        setBusy(true)
        run().finally(() => setBusy(false))
      }}
    >
      {busy ? (
        <>
          <span className="spinner" aria-hidden /> {busyLabel}
        </>
      ) : (
        children
      )}
    </button>
  )
}

export function Panel({ title, aside, children, className = '' }: { title?: ReactNode; aside?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={`panel ${className}`}>
      {(title || aside) && (
        <header className="panel-head">
          {title && <h2>{title}</h2>}
          {aside && <div className="panel-aside">{aside}</div>}
        </header>
      )}
      {children}
    </section>
  )
}

/** 누르면 펼쳐지는 근거 묶음 */
export function Fold({ title, hint, open, children }: { title: ReactNode; hint?: ReactNode; open?: boolean; children: ReactNode }) {
  return (
    <details className="fold" open={open}>
      <summary>
        <span className="fold-title">{title}</span>
        {hint && <span className="dim">{hint}</span>}
      </summary>
      <div className="fold-body">{children}</div>
    </details>
  )
}

export function Loading({ what = '불러오는 중' }: { what?: string }) {
  return (
    <div className="state state-loading" role="status">
      <span className="spinner" aria-hidden /> {what}…
    </div>
  )
}

export function ErrorBox({ error, onRetry, title = '불러오지 못했습니다' }: { error: Error; onRetry?: () => void; title?: string }) {
  const e = error as Error & { code?: string; details?: string[] }
  // 안내 화면이 방금 난 오류의 문장을 그대로 보여 줄 수 있게 적어 둔다
  useEffect(() => rememberError(e), [e])
  return (
    <div className="state state-error" role="alert">
      <strong>{title}</strong>
      <p>{e.message}</p>
      {e.code && (
        <p className="dim">
          오류 코드 <code>{e.code}</code>
        </p>
      )}
      {e.details && e.details.length > 0 && (
        <ul>
          {e.details.map((d) => (
            <li key={d}>
              <code>{d}</code>
            </li>
          ))}
        </ul>
      )}
      {e.code && <GuideHint code={e.code} from={currentPath()} />}
      {onRetry && (
        <button className="btn" onClick={onRetry}>
          다시 시도
        </button>
      )}
    </div>
  )
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="state state-empty">
      <strong>{title}</strong>
      {children && <div>{children}</div>}
    </div>
  )
}

export function IdChips({ ids, tone = 'bad', max = 12, onPick }: { ids: string[]; tone?: Tone; max?: number; onPick?: (id: string) => void }) {
  if (ids.length === 0) return <span className="dim">없음</span>
  const shown = ids.slice(0, max)
  return (
    <span className="chips">
      {shown.map((id) =>
        onPick ? (
          <button key={id} className={`chip chip-${tone}`} onClick={() => onPick(id)} title={`${id} 상세 보기`}>
            {id}
          </button>
        ) : (
          <span key={id} className={`chip chip-${tone}`}>
            {id}
          </span>
        ),
      )}
      {ids.length > max && <span className="chip chip-muted">+{ids.length - max}</span>}
    </span>
  )
}

export function Mono({ children, title }: { children: ReactNode; title?: string }) {
  return (
    <code className="mono" title={title}>
      {children}
    </code>
  )
}

/** 브랜치 이름. A와 B는 화면 어디서나 같은 색을 쓴다. */
export function Branch({ side, name }: { side?: 'A' | 'B' | 'FIXED'; name: string | null }) {
  return (
    <span className={`branch branch-${side ?? 'none'}`}>
      <i aria-hidden />
      {name ?? '—'}
    </span>
  )
}

export function KV({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="kv">
      {items.map(([k, v]) => (
        <div key={k}>
          <dt>{k}</dt>
          <dd>{v}</dd>
        </div>
      ))}
    </dl>
  )
}
