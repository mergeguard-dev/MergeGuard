import { useEffect, useState } from 'react'
import type { Analysis, RunDetail } from '../api/types'
import { useApi, useAsync } from '../hooks'
import { href, navigate } from '../router'
import { CommandLine, DecisionLine, EvidenceList, ProposalCard, engineName } from './Ai'
import { ActionButton, ErrorBox, Fold } from './ui'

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
  return (
    <section className="block ai-block" id="ai-work">
      <div className="block-head">
        <h2>{a.engine?.tool === 'mergeguard' ? '이 점검의 입력을 만든 방법' : 'Claude가 한 일'}</h2>
        <a href={href(`/analyses/${a.id}`)}>변경 분석 전체 보기</a>
      </div>
      <ol className="ai-steps">
        <li>
          <h3>변경을 읽고 부딪힐 곳을 짚었습니다</h3>
          <p>{inter ? `${inter.title}: ${inter.reason}` : (a.ai?.summary ?? '아직 분석이 끝나지 않았습니다.')}</p>
          {inter && inter.evidence?.length > 0 && <EvidenceList items={inter.evidence} />}
        </li>
        {input && input.type === 'input' && (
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
            {explanations.map((p) => (
              <ProposalCard key={p.id} analysis={a} p={p} onChange={setChanged} />
            ))}
          </li>
        )}
        {fixes.length > 0 && (
          <li>
            <h3>고칠 코드를 제안했습니다</h3>
            {fixes.map((p) => (
              <ProposalCard key={p.id} analysis={a} p={p} onChange={setChanged} />
            ))}
          </li>
        )}
      </ol>
      {needs && (
        <div className="handoff">
          <p>원인 설명과 수정안은 아직 없습니다. Claude Code에서 이어서 맡길 수 있습니다.</p>
          <CommandLine text={`/mergeguard:check ${a.id}`} />
        </div>
      )}
      <p className="hint">
        {a.engine?.tool === 'mergeguard'
          ? `${engineName(a)}가 AI 없이 만들었습니다. 규칙 위반 판정은 실행 결과로 합니다.`
          : `${engineName(a)}가 작성했습니다. 규칙 위반 판정은 AI가 아니라 실행 결과로 합니다.`}
      </p>
    </section>
  )
}
