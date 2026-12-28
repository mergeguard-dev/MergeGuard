import { useState } from 'react'
import type { ProjectDetail, ProjectRule, RuleSet, TrialState } from '../api/types'
import { CommandLine } from '../components/Ai'
import { ActionButton, Badge, Empty, ErrorBox, Loading } from '../components/ui'
import { CiExport } from '../components/CiExport'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'
import { AdapterEditor, AdapterSummary, AutoSetup, TrialBox } from './ProjectAdapter'
import { RuleForm, RuleRow, draftSource, openRuleForm, stepNames } from './ProjectRules'

/** 서버 등록 점검 항목(API.md checks[].name)의 화면 이름 */
const CHECK_LABEL: Record<string, string> = { repo: '저장소', gradle: '빌드 도구', adapter: '연결 파일', features: '기능 구분', services: '함께 띄울 서비스', exampleInput: '예시 입력', rules: '규칙' }

/** #/projects/<id>: 등록 상태와 규칙 승인 */
export function ProjectScreen({ id }: { id: string }) {
  const api = useApi()
  const [list, reload] = useAsync(() => api.listProjects(), [api])
  const [detail] = useAsync(() => api.getProject(id), [api, id])
  const [loaded] = useAsync(() => api.getRules(id), [api, id])
  const [changed, setChanged] = useState<RuleSet | null>(null)
  // 고치는 중인 규칙. 아래 양식에 그 내용을 채워 연다
  const [editing, setEditing] = useState<ProjectRule | null>(null)
  // 마지막 연결 시험. 규칙 양식이 관측한 필드 이름을 고르게 한다
  const [trial, setTrial] = useState<TrialState | null>(null)
  const startEdit = (r: ProjectRule) => {
    setEditing(r)
    window.setTimeout(openRuleForm, 0)
  }
  // 규칙을 승인하거나 거절하면 등록 상태(승인된 규칙 유무)도 달라진다. 화면을 비우지 않고 뒤에서 다시 읽어 바꾼다
  const [fresh, setFresh] = useState<ProjectDetail | null>(null)
  const onRules = (s: RuleSet) => {
    setChanged(s)
    void api.getProject(id).then((x) => x && setFresh(x), () => {})
  }
  // 자동 준비가 끝나면 연결 파일 초안과 규칙 후보가 생긴다. 둘 다 다시 읽는다
  const onSetupDone = () => {
    void api.getProject(id).then((x) => x && setFresh(x), () => {})
    void api.getRules(id).then((x) => x && setChanged(x), () => {})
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
  // 직접 등록한 프로젝트는 연결 파일과 승인한 규칙이 있어야 점검할 수 있다. 예제는 언제나 된다
  const adapterOk = d?.checks?.find((c) => c.name === 'adapter')?.ok ?? false
  const approvedCount = rules?.rules.filter((r) => r.decision.status === 'adopted').length ?? 0
  const notReady = !d?.adapterState ? null : !adapterOk ? '아래 1단계의 연결 파일을 먼저 마쳐야 합니다' : approvedCount === 0 && rules ? '아래 2단계에서 규칙을 하나 이상 승인해야 합니다' : null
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
        {notReady ? (
          // 준비가 안 됐으면 눌러서 가 봐야 못 한다는 것을 안다. 미리 끄고 이유를 적는다
          <span className="head-action">
            <button type="button" className="btn btn-primary" disabled aria-describedby="not-ready-why">
              병합 전 점검
            </button>
            <small id="not-ready-why" className="dim">
              {notReady}
            </small>
          </span>
        ) : (
          <a className="btn btn-primary" href={href(`/new?project=${p.id}`)}>
            병합 전 점검
          </a>
        )}
      </div>
      {d?.adapterState && <Prepare id={id} d={d} rules={rules} available={p.available} branches={p.branches} onChange={setFresh} onSetupDone={onSetupDone} onTrial={setTrial} />}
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
      <section className="block" id="rules">
        <h2>지켜야 할 규칙</h2>
        {loaded.state === 'loading' && <Loading />}
        {loaded.state === 'error' && <ErrorBox error={loaded.error} />}
        {loaded.state === 'ready' && !rules && <p className="hint">이 서버는 프로젝트별 규칙 보기를 지원하지 않습니다.</p>}
        {rules && !rules.editable && <p>이 프로젝트의 규칙은 판정 모듈에 고정되어 있습니다. 점검 결과의 실행 근거에서 규칙별 기대와 실제를 볼 수 있습니다.</p>}
        {rules?.editable && (
          <>
            <p className="block-detail">초안은 AI가 쓰거나 직접 써 넣을 수 있고, 사람이 승인한 규칙만 판정에 씁니다. 승인한 뒤에도 승인을 취소하거나 고치거나 지울 수 있습니다.</p>
            <RepoRulesOffer id={id} d={d} ready={adapterOk} onDone={onRules} />
            {rules.rules.length === 0 ? <Empty title="아직 규칙 초안이 없습니다" /> : rules.rules.map((r) => <RuleRow key={r.id} projectId={id} r={r} onChange={onRules} onEdit={d?.adapterState && (d.observe?.length ?? 0) > 0 ? startEdit : undefined} />)}
            {d?.adapterState && (d.observe?.length ?? 0) > 0 && (
              <div id="rule-form">
                <RuleForm
                  key={editing ? `edit:${editing.id}:${editing.createdAt}` : 'new'}
                  id={id}
                  tables={(d.observe ?? []).map((o) => o.split(':')[0].trim())}
                  steps={stepNames(d.steps ?? [])}
                  taken={rules.rules.map((r) => r.id)}
                  open={rules.rules.length === 0}
                  onAdded={onRules}
                  editing={editing}
                  onCancelEdit={() => setEditing(null)}
                  observed={trial?.status === 'passed' ? trial.observed : undefined}
                  observedOn={trial?.branch}
                />
              </div>
            )}
            {d?.adapterState && rules.rules.some((r) => r.decision.status === 'adopted') && <CiExport id={id} local={!p.origin} />}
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

/**
 * 점검까지 남은 일을 순서대로: 연결 파일, 규칙, 점검. AI가 쓴 것은 AI 초안으로 표시하고 사람이 승인해야 다음으로 넘어간다.
 * AI 작업은 연결한 AI에게 이 화면에서 맡기거나(자동 준비) 사용자의 Claude Code가 한다. 초안이 오면 검토하게 한다.
 */
function Prepare({
  id,
  d,
  rules,
  available,
  branches,
  onChange,
  onSetupDone,
  onTrial,
}: {
  id: string
  d: ProjectDetail
  rules: RuleSet | null
  available: boolean
  branches: string[]
  onChange: (d: ProjectDetail) => void
  onSetupDone: () => void
  onTrial?: (t: TrialState) => void
}) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const st = d.adapterState!
  const src = st.source
  const decide = (decision: 'adopted' | 'rejected' | 'pending') => async () => {
    setErr(null)
    await api.decideAdapter?.(id, decision).then(onChange, (e: Error) => setErr(e))
  }
  const adapterOk = d.checks?.find((c) => c.name === 'adapter')?.ok ?? false
  const approved = rules?.rules.filter((r) => r.decision.status === 'adopted').length ?? 0
  const pending = rules?.rules.filter((r) => r.decision.status === 'pending').length ?? 0
  const ready = available && adapterOk && approved > 0
  const needsDraft = src === 'none' || src === 'skeleton' || src === 'ai-rejected'
  const who = st.draftedBy ? draftSource(st.draftedBy) : 'AI'
  // 무료 모델로 준비할 때는 서버가 소스에서 읽은 것으로 초안을 만든다. AI가 썼다고 하지 않는다
  const bySource = st.draftedBy?.tool === 'source'
  return (
    <section className="block">
      <h2>점검 준비</h2>
      <ol className="prep">
        <li className={adapterOk ? 'is-done' : 'is-now'}>
          <div className="prep-head">
            <strong>1. 연결 파일</strong>
            {src === 'ai-draft' && <Badge tone="warn">{bySource ? '소스에서 만든 초안, 승인 필요' : 'AI 초안, 승인 필요'}</Badge>}
            {src === 'ai-approved' && <Badge tone="ok">{bySource ? '소스에서 만든 초안을 승인함' : 'AI 초안을 승인함'}</Badge>}
            {src === 'human' && <Badge tone={adapterOk ? 'ok' : 'warn'}>{adapterOk ? '직접 쓴 파일' : '직접 쓴 파일, 고칠 곳 있음'}</Badge>}
            {src === 'skeleton' && <Badge tone="warn">자동 뼈대, 내용 없음</Badge>}
            {src === 'none' && <Badge tone="warn">아직 없음</Badge>}
            {src === 'ai-rejected' && <Badge tone="warn">초안을 거절함</Badge>}
          </div>
          <p className="dim">네 버전에 똑같이 보낼 요청과, 결과로 읽을 주소를 적은 파일입니다.</p>
          {/* 초안이 생겨 상태가 바뀌어도 같은 자리에 두어 진행과 결과가 이어지게 한다 */}
          {(needsDraft || src === 'ai-draft') && <AutoSetup id={id} branches={branches} onDone={onSetupDone} again={src === 'ai-draft'} />}
          <AdapterEditor id={id} open={needsDraft} onSaved={onChange} />
          {needsDraft && (
            <div className="prep-body">
              <p>Claude Code를 쓴다면 거기에 맡겨도 됩니다. 저장소의 소스와 두 브랜치를 읽어 초안을 쓰고 한 브랜치를 실제로 띄워 시험합니다. 초안은 여기에 올라오고, 승인해야 점검에 쓰입니다.</p>
              {d.repoDir && <CommandLine text={`cd ${d.repoDir} && claude`} />}
              <CommandLine text={`/mergeguard:setup ${id}`} />
              {d.adapterFile && (
                <p className="dim">
                  파일을 직접 열어 고쳐도 됩니다: <code>{d.adapterFile}</code>
                </p>
              )}
            </div>
          )}
          {!needsDraft && <TrialBox id={id} branches={branches} onTrial={onTrial} />}
          {(src === 'ai-draft' || src === 'ai-approved') && (
            <div className="prep-body">
              <p className="ai-note">
                <span className="ai-tag">{bySource ? '자동 초안' : 'AI 초안'}</span> {bySource ? 'MergeGuard가 소스에서 찾은 주소와 필드로 만들었습니다. AI가 쓴 것이 아닙니다' : `${who}가 썼습니다`}{st.at ? ` (${new Date(st.at).toLocaleString('ko-KR')})` : ''}. 서버는 형식만 검사했습니다. 요청과 관측이 이 프로젝트에 맞는지 읽어 보세요.
                {st.note && <span className="ai-basis">{bySource ? '만든 내용' : 'AI의 메모'}: {st.note}</span>}
              </p>
              {(st.serverRepairs?.length ?? 0) > 0 && (
                // AI의 메모와 섞이지 않게 서버가 준 필드만 보인다. 메모 글로는 이 목록을 흉내 낼 수 없다
                <div className="ai-note" aria-label="서버가 AI 초안에서 자동으로 고친 것">
                  <strong>서버가 AI 초안에서 자동으로 고친 것</strong> <span className="dim">승인하기 전에 맞는지 보세요</span>
                  <ul>
                    {st.serverRepairs!.map((x, i) => (
                      <li key={i}>{x}</li>
                    ))}
                  </ul>
                </div>
              )}
              <AdapterSummary d={d} />
              {src === 'ai-draft' ? (
                <div className="proposal-actions">
                  <ActionButton run={decide('adopted')} busyLabel="저장 중…" className="btn btn-primary">
                    연결 파일 승인
                  </ActionButton>
                  <ActionButton run={decide('rejected')} busyLabel="저장 중…">
                    거절
                  </ActionButton>
                </div>
              ) : (
                <div className="proposal-actions">
                  <ActionButton run={decide('pending')} busyLabel="저장 중…" className="btn btn-sm">
                    승인 취소
                  </ActionButton>
                </div>
              )}
            </div>
          )}
          {src === 'human' && (
            <div className="prep-body">
              <AdapterSummary d={d} />
            </div>
          )}
          {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
        </li>
        <li className={approved > 0 ? 'is-done' : adapterOk ? 'is-now' : ''}>
          <div className="prep-head">
            <strong>2. 규칙</strong>
            {approved > 0 ? <Badge tone="ok">승인한 규칙 {approved}개</Badge> : pending > 0 ? <Badge tone="warn">검토할 초안 {pending}개</Badge> : <Badge tone="warn">아직 없음</Badge>}
            {approved > 0 && pending > 0 && <span className="dim">검토할 초안 {pending}개</span>}
          </div>
          <p className="dim">합친 결과가 지켜야 할 것입니다. 사람이 승인한 규칙만 판정에 씁니다.</p>
          {pending > 0 && (
            <p>
              <a href="#rules" onClick={(e) => (e.preventDefault(), document.getElementById('rules')?.scrollIntoView({ behavior: 'smooth' }))}>
                아래에서 초안을 읽고 승인하기
              </a>
            </p>
          )}
          {approved === 0 && pending === 0 && (
            <div className="prep-body">
              <p>
                <a className="btn btn-primary btn-sm" href="#rule-form" onClick={(e) => (e.preventDefault(), openRuleForm())}>
                  양식으로 규칙 쓰러 가기
                </a>
              </p>
              <p>
                AI 없이 쓰려면 아래 "지켜야 할 규칙"의 "양식으로 규칙 쓰기"에서 종류를 고르고 칸을 채웁니다. 지켜야 할 것을 말로 적어 Claude Code에 주면 규칙 초안으로 바꿔 주고, 연결을 맡길 때 AI가 후보를
                함께 제안하기도 합니다.
              </p>
              <CommandLine text={`/mergeguard:rules ${id} <지켜야 할 것을 한 문장으로>`} />
            </div>
          )}
        </li>
        <li className={ready ? 'is-now' : ''}>
          <div className="prep-head">
            <strong>3. 점검</strong>
            {ready ? (
              <a className="btn btn-primary btn-sm" href={href(`/new?project=${id}`)}>
                두 브랜치 골라 점검
              </a>
            ) : (
              <span className="dim">위의 단계를 마치면 시작할 수 있습니다</span>
            )}
          </div>
        </li>
      </ol>
    </section>
  )
}

/** 저장소에 규칙 파일이 있으면 초안으로 넣을지 묻는다. 규칙은 연결 파일의 표를 가리키므로 연결 파일을 마친 뒤에 넣는다 */
function RepoRulesOffer({ id, d, ready, onDone }: { id: string; d: ProjectDetail | null; ready: boolean; onDone: (s: RuleSet) => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const [refused, setRefused] = useState<{ id: string | null; reason: string }[]>([])
  const r = d?.repoRules
  if (!r || !api.draftRepoRules) return null
  if (r.problem)
    return (
      <p className="af-warn" role="status">
        {r.problem}. 고친 뒤 이 화면을 다시 여세요.
      </p>
    )
  if (r.fresh.length === 0) return null
  const add = async () => {
    setErr(null)
    try {
      const x = await api.draftRepoRules!(id)
      setRefused(x.refused)
      onDone(x.rules)
    } catch (e) {
      setErr(e as Error)
    }
  }
  return (
    <div className="prep-body" role="group" aria-label="저장소의 규칙 파일">
      <p>
        <strong>저장소에 규칙 파일이 있습니다.</strong> <code>{r.file}</code>에 아직 여기에 없는 규칙이 {r.fresh.length}개 있습니다. 초안으로 넣을까요? 넣은 뒤 읽고 승인해야 판정에 쓰입니다.
      </p>
      <ul>
        {r.fresh.map((x, i) => (
          <li key={i}>{x}</li>
        ))}
      </ul>
      <div className="proposal-actions">
        <ActionButton run={add} busyLabel="넣는 중…" className="btn btn-primary btn-sm" disabled={!ready}>
          초안으로 넣기
        </ActionButton>
        {!ready && <span className="dim">위 1단계의 연결 파일을 마치면 넣을 수 있습니다</span>}
      </div>
      {refused.length > 0 && (
        <ul className="af-todo" aria-label="넣지 못한 규칙">
          {refused.map((x, i) => (
            <li key={i}>
              {x.id ?? '이름 없는 규칙'}: {x.reason}
            </li>
          ))}
        </ul>
      )}
      {err && <ErrorBox error={err} title="넣지 못했습니다" />}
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

/**
 * 내 저장소를 연결하는 순서. 저장소 경로는 화면에서 받지 않으므로 등록만 이 컴퓨터의 터미널에서 하고, 나머지는 화면 양식으로 잇는다.
 * Claude Code 플러그인은 같은 일을 맡기는 다른 길로 뒤에 둔다.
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
          <strong>저장소 폴더에서 등록</strong> <span className="dim">터미널</span>
          <CommandLine text={`${cli} register`} />
          <span className="dim">연결 파일이 없어도 됩니다. 등록하면 이 목록에 나타납니다.</span>
        </li>
        <li>
          <strong>이 화면에서 프로젝트를 열어 연결 채우기</strong>
          <span className="dim">소스에서 찾은 주소를 골라 넣는 양식이 나옵니다. AI를 연결했다면 "AI로 자동 준비"에 맡길 수도 있습니다. 저장하면 한 브랜치를 실제로 띄워 연결을 시험합니다.</span>
        </li>
        <li>
          <strong>지켜야 할 규칙을 적고 승인</strong>
          <span className="dim">프로젝트 화면의 규칙 양식으로 씁니다. 읽고 승인한 규칙만 판정에 씁니다.</span>
        </li>
      </ol>
      <p className="dim">Claude Code를 쓴다면 플러그인으로 같은 일을 맡길 수 있습니다. Claude Code 안에서 한 번 설치한 뒤 내 저장소에서 입력합니다.</p>
      <CommandLine text={`/plugin marketplace add ${s?.plugin ?? '<MergeGuard 폴더>/plugin'}`} />
      <CommandLine text="/plugin install mergeguard@mergeguard-local" />
      <CommandLine text="/mergeguard:setup" />
      <CommandLine text="/mergeguard:rules 재고는 입고한 수량보다 많아질 수 없다" />
      <p className="dim">연결 파일을 직접 썼다면 등록한 뒤 터미널에서도 연결을 시험할 수 있습니다.</p>
      <CommandLine text={`${cli} try <프로젝트 ID> <브랜치>`} />
    </div>
  )
}
