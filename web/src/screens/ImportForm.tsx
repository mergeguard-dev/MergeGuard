import { useState } from 'react'
import { ApiError } from '../api/client'
import type { ImportResult } from '../api/types'
import { ActionButton, ErrorBox } from '../components/ui'
import { currentPath, guidePath, rememberError } from '../guides/guides'
import { useApi } from '../hooks'
import { href, navigate } from '../router'

/** 원인 한 줄과 할 일 하나로 충분한 오류. 그 밖의 오류는 git이 남긴 글까지 보여 준다 */
const PLAIN = new Set(['IMPORT_URL', 'IMPORT_AUTH'])

/**
 * GitHub 저장소 주소를 넣어 이 PC로 받아 오고 등록한다. 끝나면 그 프로젝트의 준비 상태 화면으로 간다.
 * 받아 온 저장소가 지금 점검할 수 없는 종류면 넘어가지 않고 이유를 보여 주며, 그 자리에서 지울 수 있다.
 */
export function ImportForm({ onChanged }: { onChanged?: () => void }) {
  const api = useApi()
  const [url, setUrl] = useState('')
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState<Error | null>(null)
  const [unfit, setUnfit] = useState<ImportResult | null>(null)
  const [note, setNote] = useState<string | null>(null)
  const run = () => {
    if (busy || !url.trim() || !api.importRepo) return
    setBusy(true)
    setErr(null)
    setUnfit(null)
    setNote(null)
    api
      .importRepo(url.trim())
      .then(
        (r) => {
          if (r.unsupported && r.unsupported.length > 0) {
            setUnfit(r)
            onChanged?.()
          } else navigate(`/projects/${r.id}`)
        },
        (e: Error) => {
          rememberError(e as ApiError)
          setErr(e)
        },
      )
      .finally(() => setBusy(false))
  }
  const code = err instanceof ApiError ? err.code : null
  return (
    <div className="import">
    <form
      className="import-form"
      onSubmit={(e) => {
        e.preventDefault()
        run()
      }}
    >
      <label htmlFor="f-import">GitHub 저장소 주소</label>
      <div className="import-row">
        <input id="f-import" type="text" inputMode="url" autoComplete="off" spellCheck={false} placeholder="https://github.com/소유자/저장소" value={url} onChange={(e) => setUrl(e.target.value)} disabled={busy} />
        <button type="submit" className="btn btn-primary" disabled={busy || !url.trim()} aria-busy={busy}>
          {busy ? (
            <>
              <span className="spinner" aria-hidden /> 받는 중…
            </>
          ) : (
            '불러오기'
          )}
        </button>
      </div>
      <p className="hint">
        브라우저 주소창의 주소를 그대로 붙여 넣으면 됩니다. 이 PC로 받아 와 등록하며, 저장소를 바꾸거나 어디로 올리지 않습니다. 비공개 저장소는{' '}
        <a href={href('/settings')}>연결 화면에서 GitHub에 로그인</a>하면 받을 수 있습니다.
      </p>
    </form>
      {note && (
        <p className="banner banner-ok" role="status">
          {note}
        </p>
      )}
      {err && code && PLAIN.has(code) && (
        <div className="state state-error" role="alert">
          <strong>불러오지 못했습니다</strong>
          <p>{err.message}</p>
          <div className="import-actions">
            {code === 'IMPORT_AUTH' && (
              <a className="btn" href={href('/settings')}>
                GitHub 로그인하기
              </a>
            )}
            <a href={href(guidePath(code, currentPath()))}>해결 방법 보기</a>
          </div>
        </div>
      )}
      {err && !(code && PLAIN.has(code)) && <ErrorBox error={err} title="불러오지 못했습니다" />}
      {unfit && (
        <div className="state state-warn" role="alert">
          <strong>이 저장소는 아직 점검하지 못합니다</strong>
          <ul>
            {unfit.unsupported!.map((why) => (
              <li key={why}>{why}</li>
            ))}
          </ul>
          <p className="dim">받아 온 것은 이 PC의 {unfit.repoDir}에 있습니다. 지워도 GitHub의 저장소는 그대로입니다.</p>
          <div className="import-actions">
            {api.removeProject && (
              <ActionButton
                className="btn"
                busyLabel="지우는 중…"
                run={async () => {
                  setErr(null)
                  try {
                    await api.removeProject!(unfit.id)
                    setUnfit(null)
                    setNote('받아 온 저장소를 이 PC에서 지웠습니다.')
                    onChanged?.()
                  } catch (e) {
                    setErr(e as Error)
                  }
                }}
              >
                이 PC에서 지우기
              </ActionButton>
            )}
            <a href={href(`/projects/${unfit.id}`)}>그래도 열어 보기</a>
          </div>
        </div>
      )}
    </div>
  )
}
