import { useState } from 'react'
import type { CiExportBundle } from '../api/types'
import { useApi } from '../hooks'
import { CommandLine } from './Ai'
import { ActionButton, ErrorBox, Fold } from './ui'

/** 저장소에 둘 파일마다 한 줄 설명 */
const WHAT: Record<string, string> = {
  'mergeguard/adapter.json': '연결 파일',
  'mergeguard/rules.json': '승인한 규칙',
  '.github/workflows/mergeguard.yml': 'PR마다 점검하는 워크플로 예시',
}

/** 브라우저가 파일로 받게 한다. 서버를 다시 부르지 않고 이미 받은 내용을 쓴다 */
function download(path: string, content: string) {
  const url = URL.createObjectURL(new Blob([content], { type: 'text/plain;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = path.split('/').pop() ?? path
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

function FileRow({ path, content }: { path: string; content: string }) {
  const [done, setDone] = useState(false)
  const copy = () =>
    navigator.clipboard?.writeText(content).then(
      () => {
        setDone(true)
        window.setTimeout(() => setDone(false), 1500)
      },
      () => setDone(false),
    )
  return (
    <Fold
      title={<code>{path}</code>}
      hint={WHAT[path]}
    >
      <div className="proposal-actions">
        <button className="btn btn-sm" onClick={() => download(path, content)}>
          내려받기
        </button>
        <button className="btn btn-sm" onClick={copy}>
          {done ? '복사됨' : '내용 복사'}
        </button>
      </div>
      <pre className="pre">{content}</pre>
    </Fold>
  )
}

/**
 * 화면에서 만든 연결 파일과 승인한 규칙을 GitHub Action이 읽는 저장소 파일로 받는다.
 * 저장소 경로는 화면에서 받지 않으므로, 여기서는 파일을 내려받게 하고 저장소에 바로 쓰는 터미널 명령을 함께 보인다.
 * @param local 이 PC의 폴더를 등록한 프로젝트. 받아 온 저장소면 터미널 명령에 직접 복제한 폴더를 적어야 한다
 */
export function CiExport({ id, local }: { id: string; local: boolean }) {
  const api = useApi()
  const [bundle, setBundle] = useState<CiExportBundle | null>(null)
  const [err, setErr] = useState<Error | null>(null)
  if (!api.getExport) return null
  const load = async () => {
    setErr(null)
    await api.getExport!(id).then(setBundle, setErr)
  }
  return (
    <div className="ci-export" id="ci-export">
      <h3>GitHub Actions에서 PR마다 점검하기</h3>
      <p className="block-detail">
        지금 연결 파일과 승인한 규칙을 저장소에 둘 파일로 받습니다. 저장소의 <code>mergeguard/</code> 폴더에 넣어 PR로 올리면, CI는 리뷰를 거쳐 합쳐진 규칙 파일을 승인된 규칙으로 봅니다.
      </p>
      {!bundle && (
        <ActionButton run={load} busyLabel="만드는 중…">
          CI용 파일 받기
        </ActionButton>
      )}
      {err && <ErrorBox error={err} title="아직 CI용 파일을 만들 수 없습니다" />}
      {bundle && (
        <>
          <p>
            승인한 규칙 {bundle.approved}개를 담았습니다.
            {bundle.pending > 0 && ` 승인을 기다리는 초안 ${bundle.pending}개는 넣지 않았습니다.`} 규칙을 더 승인했으면{' '}
            <button className="btn btn-sm" onClick={() => void load()}>
              다시 만들기
            </button>
          </p>
          {bundle.files.map((f) => (
            <FileRow key={f.path} path={f.path} content={f.content} />
          ))}
          <p className="dim">터미널에서는 저장소 폴더에 바로 씁니다{local ? '' : ' (받아 온 저장소라서 직접 복제해 둔 폴더를 적습니다)'}.</p>
          <CommandLine text={local ? `mergeguard export ${id} --workflow` : `mergeguard export ${id} <저장소 폴더> --workflow`} />
        </>
      )}
    </div>
  )
}
