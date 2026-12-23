import type { RunDetail, RunSummary } from '../api/types'
import { CLASSIFICATION, reasonSummary, ruleLabel, type Tone } from './labels'
import { groupFindings } from './notice'
import { refusedIn, refusedOnly } from './story'

/** docs/01-plan.md: 첫 화면이 답해야 하는 세 질문 */
export interface Answer {
  tone: Tone
  headline: string
  detail: string
  link?: { runId: string; label: string }
}

function notReady(run: RunDetail): Answer | null {
  if (run.status === 'queued' || run.status === 'running') return { tone: 'busy', headline: '실행 중', detail: '네 버전 실행이 끝나면 답합니다.' }
  if (run.cancelled) return { tone: 'warn', headline: '답할 수 없음', detail: '점검을 끝나기 전에 취소했습니다.' }
  if (run.status === 'failed') return { tone: 'bad', headline: '답할 수 없음', detail: `실행 실패: ${run.error?.message ?? '기록 없음'}` }
  if (run.outcome === 'TEXT_CONFLICT') return { tone: 'warn', headline: '답할 수 없음', detail: `Git 텍스트 충돌(${run.reasons.join(', ')}). 해결을 추측하지 않고 실행을 멈췄습니다.` }
  if (run.outcome === 'INCONCLUSIVE') return { tone: 'warn', headline: '판정 보류', detail: `${reasonSummary(run.reasons).join(' / ')} — ${refusedOnly(run) ? '정상적인 거절인지 확인하지 않아' : '네 버전을 비교할 수 없어'} "문제 없음"으로 보지 않습니다.` }
  return null
}

export function q1Existing(run: RunDetail): Answer {
  const nr = notReady(run)
  if (nr) return nr
  const f = run.violations
  if (f.length === 0) return { tone: 'ok', headline: '위반 없음', detail: '네 버전 모두 규칙을 지켰습니다.' }
  const pre = f.filter((x) => x.classification === 'PRE_EXISTING').length
  const br = f.filter((x) => x.classification === 'BRANCH_FAILURE').length
  const mo = f.filter((x) => x.classification === 'MERGE_ONLY').length
  if (pre === 0 && br === 0)
    return { tone: 'bad', headline: '아니요, 합친 결과에서 처음 생겼습니다', detail: `위반 ${mo}건 모두 ${CLASSIFICATION.MERGE_ONLY.hint}.` }
  const parts = [
    pre && `${CLASSIFICATION.PRE_EXISTING.label} ${pre}건`,
    br && `${CLASSIFICATION.BRANCH_FAILURE.label} ${br}건`,
    mo && `${CLASSIFICATION.MERGE_ONLY.label} ${mo}건`,
  ].filter(Boolean)
  return { tone: 'warn', headline: pre ? '예, 기존 버전부터 있었습니다' : '예, 한쪽 브랜치에서 이미 생겼습니다', detail: parts.join(' · ') }
}

export function q2What(run: RunDetail): Answer {
  const nr = notReady(run)
  if (nr) return nr
  if (run.violations.length === 0) return { tone: 'ok', headline: '깨진 규칙 없음', detail: run.domain === 'notice' ? '모든 대상이 기대한 횟수만큼 받았습니다.' : '모든 버전이 규칙을 지켰습니다.' }
  const groups = groupFindings(run.violations)
  const headline = groups.map((g) => `${ruleLabel(g.rule)} ${g.list.length}건`).join(', ')
  const g = groups[0]
  const ids = g.list.map((x) => x.subjectId)
  const shown = ids.length > 6 ? `${ids.slice(0, 6).join(', ')} 외 ${ids.length - 6}${run.domain === 'notice' ? '명' : '건'}` : ids.join(', ')
  return { tone: 'bad', headline, detail: `${shown}: 기대 ${g.list[0].expected}, 실제 ${g.list[0].actual} (${g.list[0].firstSeen}에서 처음)` }
}

export function q3Fixed(run: RunDetail, related: RunSummary[]): Answer {
  const nr = notReady(run)
  const fixedExec = run.record?.executions?.FIXED
  if (nr && !fixedExec) return nr
  if (fixedExec) {
    const check = run.record?.checks?.FIXED
    const fixedOnly = run.record?.verdict?.fixedOnlyViolations ?? []
    if (fixedExec.status !== 'OK') return { tone: 'warn', headline: '확인 못 함', detail: `수정본 실행 상태: ${fixedExec.status}` }
    if (refusedIn(run, 'FIXED')) return { tone: 'warn', headline: '확인 못 함', detail: '브랜치에서 되던 요청이 수정본에서 거절됐습니다. 정상적인 거절인지 먼저 확인하세요.' }
    const unresolved = run.violations.filter((f) => f.resolvedInFixed === false).length
    if (unresolved === 0 && fixedOnly.length === 0 && check?.passed)
      return {
        tone: 'ok',
        headline: '예, 모두 사라졌습니다',
        detail: `원래 위반 ${run.violations.length}건 해결, 수정본에서 새 위반 0건 (${run.domain === 'booking' ? '응답·최종 DB·겹침' : run.domain === 'notice' ? '중복·누락·대상 밖 수신' : '승인한 규칙'} 모두 확인)`,
      }
    return { tone: 'bad', headline: '아니요, 남아 있습니다', detail: `해결 안 됨 ${unresolved}건, 수정본에서 새로 생긴 위반 ${fixedOnly.length}건` }
  }
  const recheck = related.filter((r) => r.kind === 'fixed-recheck' && r.parentRunId === run.runId)
  if (recheck.length > 0) {
    const latest = recheck[0]
    return {
      tone: 'info',
      headline: '수정본 재검증이 따로 있습니다',
      detail: `${latest.refs.fixed ?? '수정 브랜치'} — ${latest.status === 'done' ? '결과를 열어 확인하세요' : '진행 중'}`,
      link: { runId: latest.runId, label: '재검증 결과 보기' },
    }
  }
  if (run.violations.length === 0 && run.outcome === 'PASS') return { tone: 'muted', headline: '수정할 위반 없음', detail: '수정본 재검증이 필요하지 않습니다.' }
  return { tone: 'muted', headline: '아직 확인 안 함', detail: '수정 브랜치를 골라 같은 입력으로 재검증하세요.' }
}
