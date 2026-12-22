import { useState } from 'react'
import { useApi } from '../hooks'
import { ErrorBox } from './ui'

/**
 * 끝난 점검 기록 지우기. 되돌릴 수 없으므로 한 번 더 묻는다.
 * 서버가 지우기를 지원하지 않거나(예전 서버, 고정 기록 모드) 아직 끝나지 않은 점검이면 아무것도 그리지 않는다.
 */
export function DeleteRun({ runId, finished, onDeleted, label = '기록 지우기' }: { runId: string; finished: boolean; onDeleted: () => void; label?: string }) {
  const api = useApi()
  const [asking, setAsking] = useState(false)
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState<Error | null>(null)
  if (!api.deleteRun || !finished) return null
  const remove = async () => {
    setBusy(true)
    setErr(null)
    try {
      await api.deleteRun!(runId)
      onDeleted()
    } catch (e) {
      setErr(e as Error)
      setAsking(false)
    } finally {
      setBusy(false)
    }
  }
  return (
    <span className="delete-run">
      {!asking ? (
        <button className="link" onClick={() => setAsking(true)} aria-label={`${runId} ${label}`}>
          {label}
        </button>
      ) : (
        <span role="group" aria-label="기록 지우기 확인">
          <span className="dim">이 점검의 기록과 로그를 지웁니다. 되돌릴 수 없습니다.</span>{' '}
          <button className="btn btn-sm" onClick={remove} disabled={busy}>
            {busy ? '지우는 중…' : '지우기'}
          </button>{' '}
          <button className="link" onClick={() => setAsking(false)} disabled={busy}>
            취소
          </button>
        </span>
      )}
      {err && <ErrorBox error={err} title="기록을 지우지 못했습니다" />}
    </span>
  )
}
