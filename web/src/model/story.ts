import type { Analysis, FailedAfterMerge, Finding, RunDetail, RunSummary, VersionName } from '../api/types'
import { actualValue } from './custom'
import { reasonLabel, reasonSummary, ruleLabel, type Tone } from './labels'
import { groupFindings } from './notice'
import { columnsOf } from './run'

/** 결과 화면 맨 위의 판정 문장과 다음 할 일. 판정은 실행기 결과를 그대로 쓰고, 여기서는 문장으로만 옮긴다. */
export interface Story {
  tone: Tone
  /** 한 마디 결론 */
  word: string
  headline: string
  detail: string
}

export interface NextStep {
  title: string
  why: string
  action?: { label: string; path: string }
  /** 같은 화면의 "Claude가 한 일"로 보낸다 */
  toAi?: boolean
}

export type Side = 'A' | 'B'

/** 기능 코드(DEPARTMENT, EXTEND …)가 어느 브랜치에서 왔는지 실행 기록으로 찾는다. 양쪽에 다 있거나 없으면 null */
export function sideOf(run: RunDetail, feature: string): Side | null {
  const has = (v: 'A' | 'B') => {
    const e = run.record?.executions?.[v]
    return (e?.features ?? e?.expectedFeatures ?? []).includes(feature)
  }
  const a = has('A')
  const b = has('B')
  return a === b ? null : a ? 'A' : 'B'
}

const uniq = (xs: string[]) => [...new Set(xs)]

/** 같은 규칙 위반 묶음을 사람이 겪는 일로 풀어 쓴다 */
export function symptom(rule: string, list: Finding[]): string {
  const n = list.length
  if (rule === 'NOTICE_DUPLICATE') {
    const times = uniq(list.map((f) => f.actual))
    const m = times.length === 1 ? /^(\d+)회$/.exec(times[0]) : null
    return `학생 ${n}명이 같은 알림을 ${m ? `${m[1]}번` : '여러 번'} 받습니다`
  }
  if (rule === 'NOTICE_MISSING') return `학생 ${n}명이 알림을 받지 못합니다`
  if (rule === 'NOTICE_NON_TARGET') return `대상이 아닌 학생 ${n}명이 알림을 받습니다`
  if (rule === 'BOOKING_OVERLAP') {
    const m = /(\d+)분 겹침/.exec(list[0].actual)
    return m ? `같은 실습실 예약이 ${m[1]}분 겹칩니다` : '같은 실습실 예약이 겹칩니다'
  }
  if (rule === 'BOOKING_RESPONSE')
    return list.every((f) => f.expected === 'REJECTED' && f.actual === 'ACCEPTED') ? '거절해야 할 예약 요청을 받아들입니다' : '예약 요청의 응답이 기대와 다릅니다'
  if (rule === 'BOOKING_STATE') return '최종 예약 상태가 기대와 다릅니다'
  // succeeds 규칙: 대상은 요청 이름, 실제 값은 "응답 403"
  const refused = /^응답 (\d{3})$/.exec(list[0].actual)
  if (refused) return `"${list[0].subjectId}" 요청${n > 1 ? ` 외 ${n - 1}건` : ''}이 거절됩니다 (응답 ${refused[1]})`
  const v = actualValue(list[0])
  if (v) return `${list[0].subjectId}${n > 1 ? ` 외 ${n - 1}건` : ''}의 ${v.field} 값이 규칙을 벗어납니다 (실제 ${v.value}${list[0].expected ? `, 기대 ${list[0].expected}` : ''})`
  return `${ruleLabel(rule)} 위반이 ${n}건 생깁니다`
}

/** 수정본에서 무엇이 사라졌는지. 해결된 실행의 제목에 원래 문제를 현재형으로 쓰지 않기 위해 따로 둔다. */
export function resolvedHeadline(rule: string): string {
  const what: Record<string, string> = {
    NOTICE_DUPLICATE: '중복 알림이',
    NOTICE_MISSING: '알림 누락이',
    NOTICE_NON_TARGET: '대상 밖 알림이',
    BOOKING_OVERLAP: '예약 겹침이',
  }
  return `고친 브랜치에서는 ${what[rule] ?? '규칙 위반이'} 사라졌습니다`
}

function origin(f: Finding[]): string {
  if (f.every((x) => x.classification === 'MERGE_ONLY')) return '합치면 '
  if (f.every((x) => x.classification === 'PRE_EXISTING')) return '합치기 전부터 '
  if (f.every((x) => x.classification === 'BRANCH_FAILURE')) return '합치기 전 브랜치에서 이미 '
  return ''
}

const TESTED: VersionName[] = ['BASE', 'A', 'B', 'MERGED']

/**
 * 팀 테스트 실패 알림. 팀 테스트는 판정에 쓰지 않지만(판정은 승인한 규칙만 본다), 실패를 "문제 없음" 뒤에 숨기지 않는다.
 * mergedOnly: 갈라지기 전과 두 브랜치는 통과했는데 합친 결과에서만 실패. 합쳐서 생긴 문제일 수 있어 따로 알린다.
 */
export interface TeamTestWarning {
  mergedOnly: boolean
  /** 실패한 버전 */
  failed: VersionName[]
  /** "5개 중 3개 실패" */
  count: string
  text: string
}

export function teamTestWarning(run: RunDetail): TeamTestWarning | null {
  const tests = (v: VersionName) => run.record?.executions?.[v]?.teamTests
  const failed = TESTED.filter((v) => tests(v)?.status === 'FAILED')
  if (failed.length === 0) return null
  const mergedOnly = failed.length === 1 && failed[0] === 'MERGED' && (['BASE', 'A', 'B'] as VersionName[]).every((v) => tests(v)?.status === 'PASSED')
  const t = tests(failed.includes('MERGED') ? 'MERGED' : failed[0])
  const count = t?.tests != null ? `${t.tests}개 중 ${t.failed ?? 0}개 실패` : '실패'
  const text = mergedOnly
    ? `합친 결과에서만 팀 테스트가 실패했습니다(${count}). 갈라지기 전과 두 브랜치에서는 통과했으므로 합쳐서 생긴 문제일 수 있습니다. 합친 결과의 빌드 로그에서 실패한 테스트를 확인하세요. 팀 테스트는 판정에 쓰지 않아 위 판정은 그대로입니다.`
    : `팀 테스트가 실패한 버전이 있습니다: ${failed.join(', ')}. 팀 테스트는 판정에 쓰지 않아 위 판정은 그대로입니다. 그 버전의 빌드 로그에서 실패한 테스트를 확인하세요.`
  return { mergedOnly, failed, count, text }
}

/**
 * 브랜치에서는 성공했는데 합친 결과에서는 성공하지 못한 요청 알림. 이 알림이 판정을 바꾸지는 않는다.
 * 규칙이 이미 "합친 결과에서만" 위반으로 잡은 요청과, 사람이 똑같은 상황을 정상으로 확인해 둔 요청은 뺀다.
 */
export function unexplainedRefusals(run: RunDetail): FailedAfterMerge[] {
  const found = run.violations.filter((f) => f.classification === 'MERGE_ONLY').map((f) => f.rule)
  return (run.record?.failedAfterMerge ?? []).filter((m) => !m.rules.some((r) => found.includes(r)) && !m.expectedBy?.length)
}

/** 사람이 정상적인 거절로 확인해 둔 요청. 제목은 바꾸지 않지만 숨기지 않고 적는다. */
export function expectedRefusals(run: RunDetail): string[] {
  return (run.record?.failedAfterMerge ?? []).flatMap((m) =>
    (m.expectedBy ?? []).map(
      (by) =>
        `요청 "${m.step}"은(는) 합친 결과에서만 응답 ${m.merged}입니다. 정상적인 거절로 확인해 둔 상황과 같습니다: ${by.title} (${by.id})` +
        (by.changed?.length ? `. 확인한 뒤 코드가 바뀌었습니다(새 커밋: ${by.changed.join(', ')}). 거절된 이유가 그대로인지 확인하세요` : ''),
    ),
  )
}

/**
 * 그 요청을 받은 모든 버전이 똑같이 거절한 요청(재고보다 많은 주문처럼 입력이 원래 거절되는 것).
 * 합쳐서 생긴 일이 아니므로 판정은 그대로지만, 이 입력으로는 그 요청이 성공했을 때를 보지 못했다는 것을 적는다
 */
export function refusedEverywhere(run: RunDetail): string[] {
  return (run.record?.refusedEverywhere ?? []).map((m) => {
    const who = (['BASE', 'A', 'B', 'MERGED'] as const).every((v) => m.versions.includes(v)) ? '네 버전 모두' : `받은 버전(${m.versions.join(', ')}) 모두`
    const count = m.sent > 1 ? `, ${m.sent}번 중 ${m.refused}번` : ''
    return `요청 "${m.step}"은(는) 이 입력에서 ${who}가 똑같이 거절했습니다(응답 ${m.responses}${count}). 합쳐서 생긴 일이 아니므로 판정은 그대로입니다. 이 요청이 성공했을 때의 결과는 이 입력으로 알 수 없습니다.${m.answer ? ` 앱의 답: ${m.answer}` : ''}`
  })
}

/** 앞 요청이 거절돼 뒤따라 거절된 요청. 판정은 그대로지만 이 상황에서 보지 못한 것을 적는다 */
export function followOnRefusals(run: RunDetail): string[] {
  return (run.record?.followOnRefusals ?? []).map((m) => {
    const seen = Object.entries(m.versions).map(([v, s]) => `${v} ${s === 'NOT_SENT' ? '보내지 않음' : s}`)
    return `요청 "${m.step}"은(는) 앞의 "${m.cause}"이(가) 거절돼 대상이 없었습니다(${seen.join(', ')}). "${m.step}"이(가) 성공했을 때의 결과는 이 상황으로 알 수 없습니다.`
  })
}

/** 점검할 때 승인하지 않은 규칙 후보가 있었으면 그 말. 후보는 판정에 쓰지 않으므로 "문제 없음"만 보고 지나치지 않게 한다 */
export function pendingRulesNote(run: RunDetail): string | null {
  const p = run.pendingRules ?? []
  return p.length ? `승인하지 않은 규칙 후보 ${p.length}개는 이 결과에 들어 있지 않습니다: ${p.map((r) => r.title || r.id).join(', ')}` : null
}

/** 이 버전에서 설명되지 않은 거절 때문에 판정을 미뤘는지 */
export function refusedIn(run: RunDetail, v: VersionName): boolean {
  return run.reasons.some((r) => r.startsWith(`${v}:REFUSED_AFTER_MERGE`))
}

/** 판정을 미룬 이유가 합친 결과(나 고친 브랜치)에서만 거절된 요청뿐인지. 빌드나 환경의 문제와 다르게 말한다 */
export function refusedOnly(run: RunDetail): boolean {
  return run.outcome === 'INCONCLUSIVE' && run.reasons.length > 0 && run.reasons.every((r) => /^(MERGED|FIXED):REFUSED_AFTER_MERGE/.test(r))
}

export function failedAfterMerge(run: RunDetail): string[] {
  return unexplainedRefusals(run).map((m) => {
    const worked = (['A', 'B'] as const).filter((v) => /^2\d\d(,2\d\d)*$/.test(m.before[v] ?? ''))
    const next = m.rules.length
      ? `규칙 ${m.rules.join(', ')}이(가) 보는 요청입니다.`
      : /404|5\d\d/.test(m.merged)
        ? '합친 결과의 앱 로그를 확인하세요.'
        : '성공해야 하는 요청이면 규칙 종류 "요청이 성공해야 함"으로 규칙을 승인하고 다시 점검하세요.'
    return `요청 "${m.step}": ${worked.join(', ')}에서는 성공했는데 합친 결과에서는 응답 ${m.merged}입니다. 합쳐서 생긴 문제일 수 있습니다. ${next}${refusedOnly(run) ? '' : ' 이 알림은 판정에 쓰지 않아 위 판정은 그대로입니다.'}`
  })
}

/** Git 병합과 팀 테스트만 봤을 때의 상황. 기록에 있는 것만 말한다. */
export function surface(run: RunDetail): string {
  const clean = run.record?.merge?.clean
  const tests = columnsOf(run).map((v) => run.record?.executions?.[v]?.teamTests?.status)
  const allPassed = tests.length > 0 && tests.every((t) => t === 'PASSED')
  if (clean && allPassed) return 'Git은 충돌 없이 합쳤고 팀 테스트도 모두 통과했습니다.'
  if (clean) return 'Git은 충돌 없이 합쳤습니다.'
  return ''
}

export type FixState = 'none' | 'resolved' | 'remaining' | 'unknown'

/** 수정본 상태. 실행 안 했으면 none, 실행은 했지만 관측이 없으면 unknown */
export function fixState(run: RunDetail): FixState {
  const exec = run.record?.executions?.FIXED
  if (!exec) return 'none'
  if (exec.status !== 'OK' || refusedIn(run, 'FIXED')) return 'unknown'
  const left = run.violations.some((f) => f.resolvedInFixed === false)
  const added = (run.record?.verdict?.fixedOnlyViolations ?? []).length > 0
  return !left && !added && run.record?.checks?.FIXED?.passed ? 'resolved' : 'remaining'
}

/** 지금 어느 버전의 어느 단계인지 한 문장. 모르면 빈 글 */
function runningNow(run: RunDetail): string {
  const v = TESTED.concat('FIXED').find((x) => run.progress?.[x] === 'running')
  if (!v) return ''
  const stage = run.progressStage?.[v]
  const done = TESTED.concat('FIXED').filter((x) => run.progress?.[x] === 'observed' || run.progress?.[x] === 'finished').length
  const total = Object.keys(run.progress ?? {}).length
  return `지금 ${v} 버전${stage === 'build' ? '을 빌드하고 팀 테스트를 돌리는 중' : stage === 'run' ? '의 앱을 띄워 요청을 보내는 중' : '을 돌리는 중'}입니다(${total}개 중 ${done}개 끝남). `
}

export function storyOf(run: RunDetail): Story {
  if (run.status === 'running' && run.cancelling) return { tone: 'busy', word: '취소하는 중', headline: '점검을 멈추고 있습니다', detail: '돌던 빌드와 앱을 끝내고, 띄운 컨테이너와 임시 폴더를 치웁니다.' }
  if (run.status === 'queued') return { tone: 'busy', word: '점검 대기', headline: '앞선 점검이 끝나기를 기다리고 있습니다', detail: '차례가 되면 자동으로 시작합니다.' }
  if (run.status === 'running')
    return { tone: 'busy', word: '점검 중', headline: '두 브랜치를 실제로 합쳐서 돌려 보고 있습니다', detail: `${runningNow(run)}네 버전을 차례로 빌드하고 띄워 봅니다. 보통 1~2분이고, 처음 점검하는 저장소는 의존성을 받느라 몇 분 더 걸릴 수 있습니다.` }
  if (run.cancelled) return { tone: 'warn', word: '점검 취소', headline: '점검을 취소했습니다', detail: '끝까지 돌리지 않아 합쳐도 되는지 아직 알 수 없습니다.' }
  if (run.status === 'failed') return { tone: 'bad', word: '점검 실패', headline: '점검을 끝내지 못했습니다', detail: '판정이 없으므로 합쳐도 되는지 아직 알 수 없습니다.' }
  if (run.outcome === 'TEXT_CONFLICT')
    return { tone: 'warn', word: 'Git 충돌', headline: 'Git이 두 브랜치를 합치지 못했습니다', detail: `같은 부분을 서로 다르게 고친 파일이 ${run.record?.merge?.conflictFiles.length ?? 0}개 있습니다. 합친 결과가 없어 실행하지 않았습니다.` }
  if (run.outcome === 'PASS') {
    const tt = teamTestWarning(run)
    // 규칙은 지켰어도 합친 결과에서만 팀 테스트가 깨졌으면 초록 "문제 없음"으로 말하지 않는다. 판정(PASS)은 바꾸지 않는다
    if (tt?.mergedOnly)
      return {
        tone: 'warn',
        word: run.untested ? '시험이 되지 않음 · 확인 필요' : '규칙 위반 없음 · 확인 필요',
        headline: '규칙은 지켜졌지만, 합친 결과에서만 팀 테스트가 실패했습니다',
        detail: `네 버전 모두 승인한 규칙을 지켰습니다. 그런데 합친 결과의 팀 테스트는 ${tt.count}입니다. 합치기 전에 원인을 확인하세요.${untestedNote(run)}`,
      }
    if (failedAfterMerge(run).length > 0)
      return {
        tone: 'warn',
        word: run.untested ? '시험이 되지 않음 · 확인 필요' : '규칙 위반 없음 · 확인 필요',
        headline: '규칙은 지켜졌지만, 브랜치에서 되던 요청이 합친 결과에서는 성공하지 못했습니다',
        detail: `네 버전 모두 승인한 규칙을 지켰습니다. 그런데 그 요청이 성공해야 한다는 규칙은 없습니다. 합치기 전에 정상적인 거절인지 확인하세요.${untestedNote(run)}`,
      }
    // 보낸 요청이 거의 다 거절됐으면 규칙이 깨질 일도 없었다. 초록 "문제 없음"으로 말하지 않는다. 판정(PASS)은 바꾸지 않는다
    if (run.untested) {
      const steps = (run.untestedSteps ?? []).map((s) => `"${s}"`).join(', ')
      return {
        tone: 'warn',
        word: '시험이 되지 않음',
        headline: '요청이 거절돼 이 상황으로는 시험하지 못했습니다',
        detail: `규칙 위반은 없지만, 요청${steps ? ` ${steps}` : ''}이(가) 받은 모든 버전에서 한 번도 성공하지 못했습니다. 합쳐서 생긴 일이 아니라 입력이 원래 거절되는 것입니다. 합쳐도 되는지는 이 요청들이 성공하는 입력으로 점검해야 알 수 있습니다.`,
      }
    }
    return { tone: 'ok', word: '문제 없음', headline: '이 상황에서는 합쳐도 규칙이 지켜집니다', detail: `${surface(run)} 네 버전 모두 규칙을 지켰습니다. 다른 입력까지 안전하다는 뜻은 아닙니다.`.trim() }
  }
  if (run.outcome === 'VIOLATION' && run.violations.length > 0) {
    const groups = groupFindings(run.violations)
    const headline = origin(run.violations) + symptom(groups[0].rule, groups[0].list)
    const mergeOnly = run.violations.every((f) => f.classification === 'MERGE_ONLY')
    const fix = fixState(run)
    const why = mergeOnly ? `${surface(run)} 문제는 두 기능이 함께 켜진 합친 결과에서만 나타납니다.` : surface(run)
    if (fix === 'resolved') return { tone: 'ok', word: '수정본에서 해결됨', headline: resolvedHeadline(groups[0].rule), detail: `고치기 전 결과는 "${headline}"였습니다. 같은 상황을 수정본에서 다시 돌리자 위반 ${run.violations.length}건이 모두 사라졌고 새 위반도 없습니다.` }
    if (fix === 'remaining') return { tone: 'bad', word: '수정본에도 문제가 있음', headline, detail: `${why} 수정본에서도 규칙이 지켜지지 않았습니다.`.trim() }
    return { tone: 'bad', word: mergeOnly ? '지금 합치면 안 됩니다' : '규칙 위반', headline, detail: why.trim() }
  }
  if (run.outcome === 'INVALID_INPUT') return { tone: 'warn', word: '입력 오류', headline: '입력이 규격에 맞지 않아 실행하지 않았습니다', detail: run.reasons.map(reasonLabel).join(', ') }
  if (refusedOnly(run)) {
    const where = refusedIn(run, 'MERGED') ? '합친 결과' : '고친 브랜치'
    return {
      tone: 'warn',
      word: '판단 보류 · 확인 필요',
      headline: `브랜치에서 되던 요청이 ${where}에서 거절됐습니다`,
      detail: `${reasonSummary(run.reasons).join(' / ')}. 합쳐서 생긴 문제인지 정상적인 거절인지 확인하기 전에는 통과라고 하지 않습니다.`,
    }
  }
  return {
    tone: 'warn',
    word: '판단 보류',
    headline: '네 버전을 비교할 수 없어 판단을 미뤘습니다',
    detail: `${reasonSummary(run.reasons).join(' / ') || '관측값이 부족합니다'}. 문제가 없다는 뜻이 아닙니다.`,
  }
}

export function nextStep(run: RunDetail, related: RunSummary[], ai: Analysis | null = null): NextStep | null {
  const again = `/new?from=${run.runId}`
  if (run.status === 'queued' || run.status === 'running') return null
  if (run.cancelled) return { title: '필요할 때 다시 점검하세요', why: '같은 브랜치와 입력을 채워 둡니다.', action: { label: '다시 점검', path: again } }
  if (run.status === 'failed') return { title: '설정을 확인하고 다시 점검하세요', why: '같은 브랜치와 입력을 채워 둡니다.', action: { label: '다시 점검', path: again } }
  if (run.outcome === 'TEXT_CONFLICT') return { title: 'Git 충돌부터 해결하세요', why: '충돌을 푼 브랜치를 커밋한 뒤 다시 점검할 수 있습니다.', action: { label: '다시 점검', path: again } }
  if (run.outcome === 'PASS' && teamTestWarning(run)?.mergedOnly)
    return { title: '합친 결과에서 실패한 팀 테스트를 확인하세요', why: '두 브랜치에서는 통과하던 테스트가 합친 뒤에만 깨졌습니다. 빌드 로그에 실패한 테스트 이름이 있습니다.', action: { label: '합친 결과 로그 보기', path: `/runs/${run.runId}/detail?v=MERGED` } }
  if (run.outcome === 'PASS' && failedAfterMerge(run).length > 0)
    return { title: '합친 결과에서 성공하지 못한 요청을 확인하세요', why: '버전별 요청과 응답을 나란히 볼 수 있습니다.', action: { label: '요청과 응답 보기', path: `/runs/${run.runId}/detail?v=MERGED` } }
  if (run.outcome === 'PASS' && run.untested)
    return { title: '요청이 성공하는 입력으로 다시 점검하세요', why: '아래 응답에서 앱이 왜 거절했는지 보고 값을 고칩니다(예: 재고보다 적은 수량).', action: { label: '입력을 고쳐 점검', path: again } }
  if (run.outcome === 'PASS' && pendingRulesNote(run) && run.projectId)
    return { title: '남은 규칙 후보를 검토하세요', why: '승인한 규칙만 검사했습니다. 후보를 승인하고 다시 점검하면 다른 문제가 나올 수 있습니다.', action: { label: '규칙 후보 보기', path: `/projects/${run.projectId}` } }
  if (run.outcome === 'PASS') return { title: '다른 상황도 시험해 보세요', why: '경계에 걸친 입력에서 결과가 달라질 수 있습니다.', action: { label: '다른 입력으로 점검', path: again } }
  if (run.outcome === 'VIOLATION') {
    const fix = fixState(run)
    if (fix === 'resolved') return { title: '수정본을 합칠 후보로 검토하세요', why: '이 입력에서는 해결됐습니다. 다른 입력도 확인하면 더 확실합니다.', action: { label: '다른 입력으로 점검', path: again } }
    if (fix === 'remaining' || fix === 'unknown') return { title: '수정본을 다시 고쳐야 합니다', why: '어디서 깨지는지 기록을 확인하세요.', action: { label: '수정본 기록 보기', path: `/runs/${run.runId}/detail?v=FIXED` } }
    const recheck = related.find((r) => r.kind === 'fixed-recheck' && r.parentRunId === run.runId)
    if (recheck) return { title: '수정본을 점검한 기록이 있습니다', why: recheck.refs.fixed ?? '', action: { label: '재검증 결과 보기', path: `/runs/${recheck.runId}` } }
    const fixProposal = ai?.proposals.find((p) => p.type === 'fix' && p.fix?.runId === run.runId && p.check.status === 'valid' && p.decision.status !== 'rejected' && !p.supersededBy)
    if (fixProposal)
      return fixProposal.decision.status === 'pending'
        ? { title: 'Claude가 낸 수정안을 검토하세요', why: '채택하면 같은 입력으로 바로 다시 점검할 수 있습니다.', toAi: true }
        : { title: '채택한 수정안으로 다시 점검하세요', why: '같은 입력을 그대로 써서 문제가 사라졌는지 확인합니다.', toAi: true }
    return { title: '고친 브랜치로 다시 점검하세요', why: '같은 입력을 그대로 써서 문제가 사라졌는지 확인합니다.', action: { label: '수정본 재검증', path: `/new?from=${run.runId}&recheck=1` } }
  }
  if (refusedOnly(run)) {
    const v = refusedIn(run, 'MERGED') ? 'MERGED' : 'FIXED'
    return { title: '거절된 요청이 정상인지 확인하세요', why: '성공해야 하면 규칙으로 정하고, 정상이면 이유를 적어 확인한 뒤 다시 점검합니다.', action: { label: '요청과 응답 보기', path: `/runs/${run.runId}/detail?v=${v}` } }
  }
  const failed = columnsOf(run).find((v) => run.record?.executions?.[v] && run.record.executions[v]?.status !== 'OK')
  return {
    title: failed ? `${failed} 버전이 왜 멈췄는지 확인하세요` : '실행 기록을 확인하세요',
    why: '원인을 고친 뒤 다시 점검하면 판단할 수 있습니다.',
    action: { label: failed ? '로그 보기' : '기록 보기', path: `/runs/${run.runId}/detail${failed ? `?v=${failed}` : ''}` },
  }
}

/** 버전별 규칙 판정: 관측이 없으면 null */
export function versionOk(run: RunDetail, v: VersionName): boolean | null {
  const c = run.record?.checks?.[v]
  if (!c || run.record?.executions?.[v]?.status !== 'OK') return null
  return c.passed === true
}

export function versionViolations(run: RunDetail, v: VersionName): number {
  if (v !== 'FIXED') return run.violations.filter((f) => f.violatedIn.includes(v)).length
  return run.violations.filter((f) => f.resolvedInFixed === false).length + (run.record?.verdict?.fixedOnlyViolations ?? []).length
}

/** 목록용 한 마디 결론. 요약에는 위반 내용이 없어 건수까지만 말한다. */
export function listVerdict(r: RunSummary, fix?: FixState): { tone: Tone; word: string } {
  if (r.status === 'queued') return { tone: 'busy', word: '대기 중' }
  if (r.status === 'running') return { tone: 'busy', word: '점검 중' }
  if (r.cancelled) return { tone: 'warn', word: '취소함' }
  if (r.status === 'failed') return { tone: 'bad', word: '점검 실패' }
  if (fix === 'resolved') return { tone: 'ok', word: '수정본에서 해결됨' }
  // 통과했어도 확인할 것이 남았거나 아무것도 시험하지 못한 점검은 초록색으로 보이지 않게 한다. 판정은 그대로다
  if (r.outcome === 'PASS' && r.needsReview) return { tone: 'warn', word: r.untested ? '시험이 되지 않음 · 확인 필요' : '위반 없음 · 확인 필요' }
  if (r.outcome === 'PASS' && r.untested) return { tone: 'warn', word: '시험이 되지 않음' }
  if (r.outcome === 'PASS') return { tone: 'ok', word: '문제 없음' }
  if (r.outcome === 'VIOLATION') return { tone: 'bad', word: `규칙 위반 ${r.violationCount ?? ''}건`.replace(' 건', '') }
  if (r.outcome === 'TEXT_CONFLICT') return { tone: 'warn', word: 'Git 충돌' }
  if (r.outcome === 'INVALID_INPUT') return { tone: 'warn', word: '입력 오류' }
  return { tone: 'warn', word: '판단 보류' }
}

/** 확인할 것이 따로 있는 통과에도, 요청이 거의 다 거절돼 시험이 되지 않았다는 사실은 함께 적는다. */
function untestedNote(run: RunDetail): string {
  if (!run.untested) return ''
  const steps = (run.untestedSteps ?? []).map((s) => `"${s}"`).join(', ')
  return ` 또 요청${steps ? ` ${steps}` : ''}이(가) 받은 모든 버전에서 한 번도 성공하지 못해, 이 입력으로는 규칙이 깨질 일이 시험되지 않았습니다.`
}
