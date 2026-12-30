import { useEffect, useState } from 'react'
import type { AiStatus, Analysis, RunDetail } from '../api/types'
import { useApi, useAsync } from '../hooks'
import { href, navigate } from '../router'
import { CommandLine, DecisionLine, EvidenceList, ProposalCard, engineName, serviceName } from './Ai'
import { ActionButton, ErrorBox, Fold } from './ui'

/**
 * 연결한 AI에게 이 점검의 위반 원인을 묻는 버튼. 누른 때에만 AI를 부른다.
 * 무엇이 어디로 가는지를 버튼 옆에 적는다. 답은 서버가 근거를 확인해 "왜 깨졌는지 설명했습니다"에 붙인다.
 */
function AskCause({ run, ai, again, onDone }: { run: RunDetail; ai: AiStatus; again?: boolean; onDone: (a: Analysis) => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  if (!api.explainRun || !ai.connected) return null
  const local = ai.provider === 'local'
  const name = ai.title ?? serviceName(ai.provider ?? '')
  const ask = async () => {
    setErr(null)
    await api.explainRun!(run.runId).then(onDone, setErr)
  }
  return (
    <div className="ask-cause">
      <p>
        <ActionButton run={ask} busyLabel={local ? 'AI가 읽는 중… 이 PC의 모델은 몇 분 걸릴 수 있습니다' : 'AI가 읽는 중…'} className={again ? 'btn btn-sm' : 'btn btn-primary'}>
          {again ? 'AI에게 원인 다시 묻기' : 'AI에게 원인 묻기'}
        </ActionButton>
      </p>
      <p className="hint">
        누르면 두 브랜치의 변경, 승인한 규칙, 이 점검의 입력과 네 버전의 실행 기록을 {name}에 보냅니다.{' '}
        {local
          ? '이 PC에서 도는 모델이라 밖으로 나가지 않습니다.'
          : '비밀번호나 키로 보이는 값은 가리고 보내지만 모두 찾아내지는 못합니다. 점검 입력과 실행 기록에 든 이름이나 연락처 같은 값은 가리지 않고 그대로 갑니다.'}
        {!again && ' AI는 원인을 설명할 뿐이고 판정은 실행 결과 그대로입니다. AI가 든 근거는 저장소와 실행 기록에서 직접 확인해 표시합니다.'}
      </p>
      {err && <ErrorBox error={err} title="원인을 묻지 못했습니다" />}
    </div>
  )
}

/**
 * 연결한 AI에게 이 위반을 고칠 코드를 묻는 버튼. 누른 때에만 AI를 부른다.
 * 받은 수정안은 제안으로만 붙는다. 사람이 변경을 읽고 채택해야 브랜치가 생기고, 그 뒤에 같은 입력으로 다시 점검할 수 있다.
 */
function AskFix({ run, ai, again, onDone }: { run: RunDetail; ai: AiStatus; again?: boolean; onDone: (a: Analysis) => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  if (!api.fixRun || !ai.connected) return null
  const local = ai.provider === 'local'
  const name = ai.title ?? serviceName(ai.provider ?? '')
  const ask = async () => {
    setErr(null)
    await api.fixRun!(run.runId).then(onDone, setErr)
  }
  return (
    <div className="ask-cause">
      <p>
        <ActionButton run={ask} busyLabel={local ? 'AI가 고치는 중… 이 PC의 모델은 몇 분 걸릴 수 있습니다' : 'AI가 고치는 중…'} className={again ? 'btn btn-sm' : 'btn btn-primary'}>
          {again ? 'AI에게 수정안 다시 받기' : 'AI에게 수정안 받기'}
        </ActionButton>
      </p>
      <p className="hint">
        누르면 원인을 물을 때 보내는 것(두 브랜치의 변경, 승인한 규칙, 이 점검의 입력, 네 버전의 실행 기록)에 더해 두 브랜치가 바꾼 소스 파일의 합친 내용과 위의 원인 설명을 {name}에 보냅니다.{' '}
        {local
          ? '이 PC에서 도는 모델이라 밖으로 나가지 않습니다.'
          : '비밀번호나 키로 보이는 값은 가리고 보내지만 모두 찾아내지는 못합니다. 점검 입력과 실행 기록에 든 이름이나 연락처 같은 값은 가리지 않고 그대로 갑니다.'}
        {!again && ' 받은 수정안은 제안일 뿐입니다. 변경을 읽고 채택해야 새 브랜치가 생기고, 그 브랜치를 같은 입력으로 다시 점검한 결과로만 고쳐졌는지 말합니다.'}
      </p>
      {err && <ErrorBox error={err} title="수정안을 받지 못했습니다" />}
    </div>
  )
}

/** 결과 화면에서 이 점검에 대해 Claude가 한 일. 기록이 있는 것만 보여 준다. */
export function AiSection({ run, onLoad }: { run: RunDetail; onLoad?: (a: Analysis | null) => void }) {
  const api = useApi()
  const [tick, setTick] = useState(0)
  const [changed, setChanged] = useState<Analysis | null>(null)
  const [last, setLast] = useState<Analysis | null>(null)
  // 분석과 이어진 점검만 기록을 요청한다. 이어지지 않은 점검에 물으면 서버가 404를 주고 브라우저 콘솔에 오류가 남는다
  const [loaded] = useAsync(async () => {
    if (run.analysisId) return api.getRunAi(run.runId)
    const own = [run.runId, run.parentRunId].filter(Boolean)
    const list = await api.listAnalyses().catch(() => null)
    const linked = list?.some((x) => x.proposals.some((p) => own.some((id) => p.runIds.includes(id as string) || p.explanation?.runId === id || p.fix?.runId === id)))
    return linked ? api.getRunAi(run.runId) : null
  }, [api, run.runId, run.analysisId, run.parentRunId, run.status, tick])
  const [support] = useAsync(() => api.listAnalyses().then((l) => l !== null, () => false), [api])
  // AI를 연결하지 않은 사람에게는 빠진 것이 있는 것처럼 보이지 않게, 접힌 한 줄 안내만 보인다
  const [ai] = useAsync(() => (api.getAi ? api.getAi().catch(() => null) : Promise.resolve(null)), [api])
  const [err, setErr] = useState<Error | null>(null)
  useEffect(() => {
    if (loaded.state !== 'ready') return
    setLast(loaded.data)
    setChanged(null)
    if (!loaded.data) return
    // 원인 설명과 수정안은 실행 뒤에 Claude Code가 덧붙인다
    const t = window.setTimeout(() => setTick((x) => x + 1), 10000)
    return () => window.clearTimeout(t)
  }, [loaded])
  // 막 읽은 기록을 바로 쓴다. last를 기다리면 "연결되어 있지 않습니다"가 한 번 깜빡인다
  const a = changed ?? (loaded.state === 'ready' ? loaded.data : last)
  useEffect(() => onLoad?.(a), [a, onLoad])

  if (loaded.state === 'error') return <ErrorBox error={loaded.error} title="AI 작업 기록을 불러오지 못했습니다" />
  if (!a) {
    if (loaded.state !== 'ready' || support.state !== 'ready' || !support.data || run.status !== 'done' || ai.state === 'loading') return null
    const ask = async () => {
      setErr(null)
      try {
        const n = await api.createAnalysis({ projectId: run.projectId ?? '', a: run.refs.a ?? '', b: run.refs.b ?? '' })
        navigate(`/analyses/${n.id}`)
      } catch (e) {
        setErr(e as Error)
      }
    }
    const button = (
      <ActionButton run={ask} busyLabel="요청 중…" disabled={!run.projectId}>
        Claude에게 변경 분석 맡기기
      </ActionButton>
    )
    if (!(ai.state === 'ready' && ai.data?.connected)) {
      // AI 없이 끝낸 사람에게는 빠진 것처럼 읽히지 않게 접어 둔다. 맡기기 버튼은 Claude Code에 넘기는 길이라 AI 연결 없이도 된다
      return (
        <div className="ai-hint">
          <Fold title="AI를 연결하면 변경 분석도 받을 수 있어요" hint="선택">
            <p>
              이 점검 결과는 AI 없이도 그대로 쓸 수 있습니다. AI를 연결하면 두 브랜치의 변경을 읽어 왜 깨졌는지 설명하고 고칠 방법을 제안합니다. <a href={href('/settings')}>AI 연결하기</a>
            </p>
            <p>Claude Code를 쓰고 있다면 연결하지 않고도 이 점검을 넘겨 분석을 맡길 수 있습니다.</p>
            <p>{button}</p>
            {err && <ErrorBox error={err} title="분석을 요청하지 못했습니다" />}
          </Fold>
        </div>
      )
    }
    return (
      <section className="block ai-block">
        <h2>이 점검은 아직 Claude가 보지 않았습니다</h2>
        <p className="block-detail">이 점검은 사람이 고른 입력으로 실행했고 AI 분석이 연결되어 있지 않습니다.</p>
        {run.violations.length > 0 && <AskCause run={run} ai={ai.data!} onDone={setChanged} />}
        <p>{button}</p>
        {err && <ErrorBox error={err} title="분석을 요청하지 못했습니다" />}
      </section>
    )
  }

  const input = a.proposals.find((p) => p.id === run.proposalId || (p.type === 'input' && p.runIds.includes(run.runId)))
  const own = new Set([run.runId, run.parentRunId])
  const explanations = a.proposals.filter((p) => p.type === 'explanation' && own.has(p.explanation?.runId ?? null))
  const fixes = a.proposals.filter((p) => p.type === 'fix' && own.has(p.fix?.runId ?? null))
  const inter = a.ai?.interactions.find((i) => i.id === input?.interactionId)
  const needs = run.status === 'done' && run.violations.length > 0 && explanations.length === 0 && fixes.length === 0
  // 사람이 고른 입력으로 한 점검에 원인만 물은 기록. 변경 분석과 입력 제안은 AI가 한 일이 아니다
  const askedOnly = a.requestedBy === 'explain'
  const connected = ai.state === 'ready' && ai.data?.connected ? ai.data : null
  const violated = run.status === 'done' && run.violations.length > 0
  return (
    <section className="block ai-block" id="ai-work">
      <div className="block-head">
        <h2>{a.engine?.tool === 'mergeguard' && explanations.length === 0 ? '이 점검의 입력을 만든 방법' : askedOnly || a.engine?.tool === 'mergeguard' ? 'AI가 한 일' : 'Claude가 한 일'}</h2>
        <a href={href(`/analyses/${a.id}`)}>변경 분석 전체 보기</a>
      </div>
      <ol className="ai-steps">
        {askedOnly ? (
          <li>
            <h3>사람이 고른 입력으로 점검했습니다</h3>
            <p>{a.ai?.summary}</p>
          </li>
        ) : (
          <li>
            <h3>변경을 읽고 부딪힐 곳을 짚었습니다</h3>
            <p>{inter ? `${inter.title}: ${inter.reason}` : (a.ai?.summary ?? '아직 분석이 끝나지 않았습니다.')}</p>
            {inter && inter.evidence?.length > 0 && <EvidenceList items={inter.evidence} />}
          </li>
        )}
        {!askedOnly && input && input.type === 'input' && (
          <li>
            <h3>이 점검의 시험 상황을 제안했습니다</h3>
            <p>
              {input.title}. {input.reason}
            </p>
            <DecisionLine d={input.decision} />
          </li>
        )}
        {explanations.length > 0 && (
          <li>
            <h3>왜 깨졌는지 설명했습니다</h3>
            {explanations
              .filter((p) => !p.supersededBy)
              .map((p) => (
                <ProposalCard key={p.id} analysis={a} p={p} onChange={setChanged} />
              ))}
            {connected && violated && <AskCause run={run} ai={connected} again onDone={setChanged} />}
          </li>
        )}
        {fixes.length > 0 && (
          <li>
            <h3>고칠 코드를 제안했습니다</h3>
            {fixes.map((p) => (
              <ProposalCard key={p.id} analysis={a} p={p} onChange={setChanged} />
            ))}
            {connected && violated && <AskFix run={run} ai={connected} again onDone={setChanged} />}
          </li>
        )}
      </ol>
      {connected && violated && api.fixRun && fixes.length === 0 && explanations.some((p) => !p.supersededBy && p.decision.status !== 'rejected') && (
        <div className="handoff">
          <p>수정안은 아직 없습니다. 연결한 AI에게 바로 받을 수 있습니다.</p>
          <AskFix run={run} ai={connected} onDone={setChanged} />
        </div>
      )}
      {needs && connected && api.explainRun ? (
        <div className="handoff">
          <p>원인 설명은 아직 없습니다. 연결한 AI에게 바로 물을 수 있습니다.</p>
          <AskCause run={run} ai={connected} onDone={setChanged} />
          <Fold title="Claude Code에서 이어서 맡기기" hint="수정안까지">
            <p>{api.fixRun ? '원인을 받은 뒤에는 이 화면에서 수정안도 받을 수 있습니다. Claude Code에 한 번에 맡길 수도 있습니다.' : '수정안은 Claude Code에서 받을 수 있습니다.'}</p>
            <CommandLine text={`/mergeguard:check ${a.id}`} />
          </Fold>
        </div>
      ) : (
        needs && (
          <div className="handoff">
            <p>원인 설명과 수정안은 아직 없습니다. Claude Code에서 이어서 맡길 수 있습니다.</p>
            <CommandLine text={`/mergeguard:check ${a.id}`} />
            {api.explainRun && (
              <p className="hint">
                Claude Code가 없어도 <a href={href('/settings')}>AI를 연결하면</a> 이 화면에서 원인을 물을 수 있습니다. 위반 내용과 버전별 기록은 AI 없이도 위에서 그대로 볼 수 있습니다.
              </p>
            )}
          </div>
        )
      )}
      <p className="hint">
        {askedOnly
          ? `시험 상황은 사람이 골랐고, 원인 설명${fixes.length > 0 ? '과 수정안' : ''}은 ${engineName(a)}가 썼습니다. 규칙 위반 판정은 AI가 아니라 실행 결과로 합니다.`
          : a.engine?.tool === 'mergeguard'
          ? explanations.length > 0
            ? `시험 상황은 ${engineName(a)}가 AI 없이 만들었고, 원인 설명${fixes.length > 0 ? '과 수정안' : ''}만 AI가 썼습니다. 규칙 위반 판정은 실행 결과로 합니다.`
            : `${engineName(a)}가 AI 없이 만들었습니다. 규칙 위반 판정은 실행 결과로 합니다.`
          : `${engineName(a)}가 작성했습니다. 규칙 위반 판정은 AI가 아니라 실행 결과로 합니다.`}
      </p>
    </section>
  )
}
