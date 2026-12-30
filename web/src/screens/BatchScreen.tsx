import { useEffect, useRef, useState } from 'react'
import type { BatchDetail } from '../api/types'
import { Badge, Branch, Empty, ErrorBox, Loading, Mono } from '../components/ui'
import { POLL_MS, useApi, type Async } from '../hooks'
import { batchRunWord, batchVerdict, undecided } from '../model/batch'
import { formatMs, formatTime, shortSha } from '../model/labels'
import { href, navigate } from '../router'

/** 끝날 때까지 다시 읽는다 */
function useBatch(id: string): Async<BatchDetail> {
  const api = useApi()
  const [s, setS] = useState<Async<BatchDetail>>({ state: 'loading' })
  const timer = useRef<number | undefined>(undefined)
  useEffect(() => {
    let alive = true
    if (!api.getBatch) {
      setS({ state: 'error', error: new Error('이 서버는 입력 여러 개를 한 번에 점검하는 기능을 지원하지 않습니다.') })
      return
    }
    const load = () =>
      api.getBatch!(id).then(
        (data) => {
          if (!alive) return
          setS({ state: 'ready', data })
          if (data.status !== 'done') timer.current = window.setTimeout(load, POLL_MS)
        },
        (error: Error) => alive && setS({ state: 'error', error }),
      )
    load()
    return () => {
      alive = false
      window.clearTimeout(timer.current)
    }
  }, [api, id])
  return s
}

/**
 * 묶음 점검 결과: 두 브랜치를 입력 여러 개로 한 번에 점검한 것.
 * 위에 전체 결과, 아래에 입력별 결과를 둔다. 입력 한 줄을 누르면 그 입력의 보통 점검 결과 화면으로 간다.
 */
export function BatchScreen({ id }: { id: string }) {
  const api = useApi()
  const s = useBatch(id)
  const [busy, setBusy] = useState(false)
  const [asking, setAsking] = useState(false)
  const [err, setErr] = useState<Error | null>(null)
  if (s.state === 'loading') return <Loading />
  if (s.state === 'error') return <ErrorBox error={s.error} />
  const b = s.data
  const v = batchVerdict(b)
  const act = async (what: () => Promise<unknown>, after?: () => void) => {
    setBusy(true)
    setErr(null)
    try {
      await what()
      after?.()
    } catch (e) {
      setErr(e as Error)
    } finally {
      setBusy(false)
      setAsking(false)
    }
  }
  return (
    <div className="page batch">
      <div className="page-head">
        <div>
          <div className="crumbs">
            <a href={href('/')}>점검 이력</a>
            <span aria-hidden>/</span>
            <span>입력 여러 개 점검</span>
          </div>
          <h1>입력 {b.total}개로 한 번에 점검</h1>
          <p className="lead batch-branches">
            <Branch side="A" name={b.refs.a} /> <Mono>{shortSha(b.commits.A)}</Mono>
            <Branch side="B" name={b.refs.b} /> <Mono>{shortSha(b.commits.B)}</Mono>
            {b.refs.fixed && (
              <>
                <Branch side="FIXED" name={b.refs.fixed} /> <Mono>{shortSha(b.commits.FIXED)}</Mono>
              </>
            )}
          </p>
        </div>
      </div>

      <section className={`block batch-verdict batch-${v.tone}`} aria-label="전체 결과">
        <h2>전체 결과</h2>
        <p>
          <Badge tone={v.tone} size="lg">
            {v.word}
          </Badge>
        </p>
        <p className="verdict-detail">{v.detail}</p>
        <div className="stat-row" role="list" aria-label="입력별 결과 수">
          <Stat n={b.counts.PASS ?? 0} label="문제 없음" />
          <Stat n={b.counts.VIOLATION ?? 0} label="규칙 위반" />
          {(b.counts.TEXT_CONFLICT ?? 0) > 0 && <Stat n={b.counts.TEXT_CONFLICT} label="Git 충돌" />}
          <Stat n={undecided(b)} label="판정하지 못함" />
          {(b.counts.unfinished ?? 0) > 0 && <Stat n={b.counts.unfinished} label="아직 안 끝남" />}
        </div>
        <p className="hint">
          전체 결과는 입력별 판정을 센 것입니다. 하나라도 규칙 위반이면 규칙 위반이고, 모든 입력이 문제 없음일 때만 문제 없음입니다. 입력마다 판정은 입력 하나로
          점검할 때와 같은 방법으로 냅니다.
        </p>
        <p className="hint">
          {formatTime(b.startedAt ?? b.createdAt)} 시작{b.durationMs != null ? `, ${formatMs(b.durationMs)} 걸림` : ''}. 모든 입력을 접수한 순간의 같은 커밋에서 돌립니다.
          {b.buildsReused ? ` 같은 커밋의 빌드는 한 번만 하고 다시 썼습니다(${b.buildsReused}번). 앱은 입력마다 새로 띄웁니다.` : ''}
        </p>
        {b.status !== 'done' && api.cancelBatch && (
          <p>
            <button className="btn btn-sm" disabled={busy} onClick={() => act(() => api.cancelBatch!(b.batchId))}>
              {busy ? '취소하는 중…' : '남은 점검 취소'}
            </button>
          </p>
        )}
        {err && <ErrorBox error={err} title="요청을 처리하지 못했습니다" />}
      </section>

      <section className="block">
        <h2>입력별 결과</h2>
        {b.runs.length === 0 ? (
          <Empty title="입력이 없습니다" />
        ) : (
          <div className="table-wrap">
            <table className="table batch-table">
              <thead>
                <tr>
                  <th scope="col">순서</th>
                  <th scope="col">입력</th>
                  <th scope="col">결과</th>
                  <th scope="col">걸린 시간</th>
                  <th scope="col">자세히</th>
                </tr>
              </thead>
              <tbody>
                {b.runs.map((r, i) => {
                  const w = batchRunWord(r)
                  return (
                    <tr key={r.runId}>
                      <td>{i + 1}</td>
                      <td>
                        <strong>{r.caseId}</strong>
                        <div className="dim">{r.source}</div>
                      </td>
                      <td>
                        <Badge tone={w.tone}>{w.word}</Badge>
                        {w.why && <div className="dim">{w.why}</div>}
                      </td>
                      <td>{formatMs(r.durationMs)}</td>
                      <td>
                        <a href={href(`/runs/${r.runId}`)} aria-label={`${i + 1}번째 입력 ${r.caseId} 결과 보기`}>
                          결과 보기
                        </a>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <div className="submit-row">
        <a className="btn" href={href(`/new?project=${encodeURIComponent(b.projectId)}&a=${encodeURIComponent(b.refs.a ?? '')}&b=${encodeURIComponent(b.refs.b ?? '')}`)}>
          같은 브랜치로 새 점검
        </a>
        {b.status === 'done' && api.deleteBatch && (
          <span className="delete-run">
            {!asking ? (
              <button className="link" onClick={() => setAsking(true)}>
                기록 지우기
              </button>
            ) : (
              <span role="group" aria-label="기록 지우기 확인">
                <span className="dim">이 점검의 입력 {b.total}개의 기록과 로그를 모두 지웁니다. 되돌릴 수 없습니다.</span>{' '}
                <button className="btn btn-sm" disabled={busy} onClick={() => act(() => api.deleteBatch!(b.batchId), () => navigate('/'))}>
                  {busy ? '지우는 중…' : '지우기'}
                </button>{' '}
                <button className="link" onClick={() => setAsking(false)} disabled={busy}>
                  취소
                </button>
              </span>
            )}
          </span>
        )}
      </div>
    </div>
  )
}

function Stat({ n, label }: { n: number; label: string }) {
  return (
    <div className="stat" role="listitem">
      <div className="stat-n">{n}</div>
      <div className="stat-label">{label}</div>
    </div>
  )
}
