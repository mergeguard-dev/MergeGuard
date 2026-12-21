import { useState } from 'react'
import type { ProjectDetail, ProjectRule, RuleSet } from '../api/types'
import { CommandLine, DecisionLine } from '../components/Ai'
import { ActionButton, Badge, Empty, ErrorBox, Loading } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'

/** 서버 등록 점검 항목(API.md checks[].name)의 화면 이름 */
const CHECK_LABEL: Record<string, string> = { repo: '저장소', gradle: '빌드 도구', adapter: '연결 파일', features: '기능 구분', services: '함께 띄울 서비스', exampleInput: '예시 입력', rules: '규칙' }

/** #/projects/<id>: 등록 상태와 규칙 승인 */
export function ProjectScreen({ id }: { id: string }) {
  const api = useApi()
  const [list, reload] = useAsync(() => api.listProjects(), [api])
  const [detail] = useAsync(() => api.getProject(id), [api, id])
  const [loaded] = useAsync(() => api.getRules(id), [api, id])
  const [changed, setChanged] = useState<RuleSet | null>(null)
  // 규칙을 승인하거나 거절하면 등록 상태(승인된 규칙 유무)도 달라진다. 화면을 비우지 않고 뒤에서 다시 읽어 바꾼다
  const [fresh, setFresh] = useState<ProjectDetail | null>(null)
  const onRules = (s: RuleSet) => {
    setChanged(s)
    void api.getProject(id).then((x) => x && setFresh(x), () => {})
  }
  if (list.state === 'loading') return <Loading what="프로젝트를 불러오는 중" />
  if (list.state === 'error')
    return (
      <div className="page">
        <ErrorBox error={list.error} onRetry={reload} />
      </div>
    )
  const p = list.data.find((x) => x.id === id)
  if (!p)
    return (
      <Empty title="등록되지 않은 프로젝트입니다">
        <a href={href('/')}>점검 이력으로</a>
      </Empty>
    )
  const rules = changed ?? (loaded.state === 'ready' ? loaded.data : null)
  const d = fresh?.id === id ? fresh : detail.state === 'ready' ? detail.data : null
  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="crumbs">
            <a href={href('/')}>내 저장소</a>
            <span aria-hidden>/</span>
            {p.example && (
              <>
                <a href={href('/examples')}>예제</a>
                <span aria-hidden>/</span>
              </>
            )}
            <span>{p.id}</span>
          </div>
          <h1>{p.title}</h1>
        </div>
        <a className="btn btn-primary" href={href(`/new?project=${p.id}`)}>
          병합 전 점검
        </a>
      </div>
      {d?.checks && d.checks.length > 0 && (
        <section className="block">
          <h2>등록 상태</h2>
          <ul className="checks">
            {d.checks.map((c) => (
              <li key={c.name}>
                <Badge tone={c.ok ? 'ok' : 'warn'}>{CHECK_LABEL[c.name] ?? c.name}</Badge> <span>{c.message}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
      {p.origin && <Origin id={id} origin={p.origin} d={d} onDone={reload} />}
      <section className="block">
        <h2>지켜야 할 규칙</h2>
        {loaded.state === 'loading' && <Loading />}
        {loaded.state === 'error' && <ErrorBox error={loaded.error} />}
        {loaded.state === 'ready' && !rules && <p className="hint">이 서버는 프로젝트별 규칙 보기를 지원하지 않습니다.</p>}
        {rules && !rules.editable && <p>이 프로젝트의 규칙은 판정 모듈에 고정되어 있습니다. 점검 결과의 실행 근거에서 규칙별 기대와 실제를 볼 수 있습니다.</p>}
        {rules?.editable && (
          <>
            <p className="block-detail">초안은 Claude가 쓰거나 직접 써 넣을 수 있고, 사람이 승인한 규칙만 판정에 씁니다.</p>
            {rules.rules.length === 0 ? <Empty title="아직 규칙 초안이 없습니다" /> : rules.rules.map((r) => <RuleRow key={r.id} projectId={id} r={r} onChange={onRules} />)}
          </>
        )}
      </section>
      <section className="block">
        <h2>브랜치 {p.branches.length}개</h2>
        <p className="branch-list">
          {p.branches.map((b) => (
            <code key={b}>{b}</code>
          ))}
        </p>
      </section>
    </div>
  )
}

/** GitHub에서 받아 온 프로젝트: 어디서 왔는지, 이 PC의 어디에 있는지, 새로 받기 */
function Origin({ id, origin, d, onDone }: { id: string; origin: string; d: ProjectDetail | null; onDone: () => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const [done, setDone] = useState(false)
  const refresh = async () => {
    setErr(null)
    setDone(false)
    await api.refreshProject?.(id).then(
      () => {
        setDone(true)
        onDone()
      },
      (e: Error) => setErr(e),
    )
  }
  return (
    <section className="block">
      <div className="block-head">
        <h2>GitHub 저장소</h2>
        {api.refreshProject && (
          <ActionButton run={refresh} busyLabel="받는 중…" className="btn btn-sm">
            GitHub에서 다시 받기
          </ActionButton>
        )}
      </div>
      <dl className="origin">
        <dt>주소</dt>
        <dd>
          <code>{origin}</code>
        </dd>
        {d?.repoDir && (
          <>
            <dt>받아 둔 폴더</dt>
            <dd>
              <code>{d.repoDir}</code>
            </dd>
          </>
        )}
        {d?.adapterFile && (
          <>
            <dt>연결 파일</dt>
            <dd>
              <code>{d.adapterFile}</code>
            </dd>
          </>
        )}
      </dl>
      <p className="hint">새 브랜치나 커밋이 올라왔으면 다시 받으세요. 연결 파일은 이 PC에만 두고 저장소에는 넣지 않습니다. 고치면 이 화면의 등록 상태에 바로 반영됩니다.</p>
      {done && <p className="hint">다시 받았습니다.</p>}
      {err && <ErrorBox error={err} title="받지 못했습니다" />}
    </section>
  )
}

/** 초안을 누가 넣었는지. 터미널에서 직접 넣은 규칙을 AI가 쓴 것처럼 보이지 않게 한다. */
function draftSource(by: { tool: string; model: string | null }): string {
  if (by.tool === 'terminal') return '직접 작성(터미널에서 넣음)'
  if (by.tool === 'claude-code') return by.model ? `Claude Code (${by.model})` : 'Claude Code'
  return by.model ? `${by.tool} (${by.model})` : by.tool
}

function RuleRow({ projectId, r, onChange }: { projectId: string; r: ProjectRule; onChange: (s: RuleSet) => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const decide = (d: 'adopted' | 'rejected') => async () => {
    setErr(null)
    await api.decideRule(projectId, r.id, d).then(onChange, setErr)
  }
  return (
    <article className="proposal">
      <header>
        <h3>{r.requirement}</h3>
        <DecisionLine d={r.decision} />
      </header>
      <p className="dim">검사 방법: {r.readable}</p>
      {r.draftedBy && <p className="dim">초안: {draftSource(r.draftedBy)}</p>}
      {r.decision.status === 'pending' && (
        <div className="proposal-actions">
          <ActionButton run={decide('adopted')} busyLabel="저장 중…" className="btn btn-primary">
            규칙 승인
          </ActionButton>
          <ActionButton run={decide('rejected')} busyLabel="저장 중…">
            거절
          </ActionButton>
        </div>
      )}
      {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
    </article>
  )
}

/**
 * 내 저장소를 연결하는 순서. 저장소 경로는 화면에서 받지 않으므로 이 컴퓨터의 터미널과 Claude Code에서 한다.
 * 서버가 자기 위치를 알려 주면(API v1.3 /api/system) 그대로 붙여 넣을 수 있는 명령을 보여 준다.
 */
export function RegisterHelp({ supported }: { supported: boolean }) {
  const api = useApi()
  const [sys] = useAsync(() => api.getSystem?.() ?? Promise.resolve(null), [api])
  if (!supported)
    return (
      <div className="register">
        <p className="hint">지금 켜진 서버는 터미널 등록을 지원하지 않습니다. 서버 설정(application.yml)의 projects에 추가하세요.</p>
      </div>
    )
  const s = sys.state === 'ready' ? sys.data : null
  const cli = s?.cli ?? 'server/bin/mergeguard'
  return (
    <div className="register">
      <p>Spring Boot 저장소면 됩니다(Gradle 또는 Maven). 저장소 코드는 바꾸지 않고, 등록하면 이 목록에 나타납니다.</p>
      <ol className="steps">
        <li>
          <strong>Claude Code 안에서 MergeGuard 플러그인 설치</strong> <span className="dim">처음 한 번</span>
          <CommandLine text={`/plugin marketplace add ${s?.plugin ?? '<MergeGuard 폴더>/plugin'}`} />
          <CommandLine text="/plugin install mergeguard@mergeguard-local" />
        </li>
        <li>
          <strong>내 저장소에서 Claude Code를 열고 입력</strong>
          <CommandLine text="/mergeguard:setup" />
          <span className="dim">Claude가 API와 두 브랜치를 읽고 연결 파일을 만들어 등록하고, 한 브랜치를 실제로 띄워 연결을 확인합니다.</span>
        </li>
        <li>
          <strong>지켜야 할 규칙을 말로 적기</strong>
          <CommandLine text="/mergeguard:rules 재고는 입고한 수량보다 많아질 수 없다" />
          <span className="dim">Claude가 초안을 쓰고, 이 화면에서 읽고 승인한 규칙만 판정에 씁니다. 규칙을 직접 썼다면 mergeguard draft-rule로 넣습니다.</span>
        </li>
      </ol>
      <p className="dim">연결 파일을 직접 썼다면 저장소 폴더에서 등록하고 연결을 시험합니다.</p>
      <CommandLine text={`${cli} register`} />
      <CommandLine text={`${cli} try <프로젝트 ID> <브랜치>`} />
    </div>
  )
}
