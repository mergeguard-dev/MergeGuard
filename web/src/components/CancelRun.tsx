import { useState } from 'react'
import type { RunDetail } from '../api/types'
import { useApi } from '../hooks'
import { ErrorBox } from './ui'

/** 기다리거나 돌고 있는 점검 취소. 화면은 몇 초마다 상태를 다시 읽으므로 누른 뒤에는 그 상태를 따라간다. */
export function CancelRun({ run }: { run: RunDetail }) {
  const api = useApi()
  const [sent, setSent] = useState(false)
  const [err, setErr] = useState<Error | null>(null)
  if (!api.cancelRun) return null
  const cancel = async () => {
    setSent(true)
    setErr(null)
    try {
      await api.cancelRun!(run.runId)
    } catch (e) {
      setErr(e as Error)
      setSent(false)
    }
  }
  const busy = sent || !!run.cancelling
  return (
    <div className="verdict-detail">
      <button className="btn btn-sm" onClick={cancel} disabled={busy}>
        {busy ? '취소하는 중…' : '점검 취소'}
      </button>
      {err && <ErrorBox error={err} title="점검을 취소하지 못했습니다" />}
    </div>
  )
}
