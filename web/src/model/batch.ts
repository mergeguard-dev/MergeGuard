import type { BatchDetail, BatchRun } from '../api/types'
import { reasonSummary, type Tone } from './labels'

/** 묶음 점검의 입력 하나를 한마디로. 판정하지 못한 입력을 통과처럼 보이게 하지 않는다 */
export function batchRunWord(r: BatchRun): { word: string; tone: Tone; why?: string } {
  if (r.status === 'queued') return { word: '차례를 기다리는 중', tone: 'busy' }
  if (r.status === 'running') return { word: '점검 중', tone: 'busy' }
  if (r.status === 'failed') return r.cancelled ? { word: '취소됨', tone: 'muted' } : { word: '실행 실패', tone: 'bad', why: r.error?.message }
  switch (r.outcome) {
    case 'PASS':
      return { word: '문제 없음', tone: 'ok' }
    case 'VIOLATION':
      return { word: `규칙 위반 ${r.violationCount ?? 0}건`, tone: 'bad' }
    case 'TEXT_CONFLICT':
      return { word: 'Git 충돌', tone: 'warn' }
    case 'INVALID_INPUT':
      return { word: '입력 오류', tone: 'warn', why: reasonSummary(r.reasons ?? []).join(' / ') }
    default:
      return { word: '판정 보류', tone: 'warn', why: reasonSummary(r.reasons ?? []).join(' / ') }
  }
}

/** 판정이 나오지 않은 입력 수: 보류, 입력 오류, 실행 실패, 취소 */
export function undecided(b: BatchDetail): number {
  const c = b.counts
  return b.total - (c.PASS ?? 0) - (c.VIOLATION ?? 0) - (c.TEXT_CONFLICT ?? 0) - (c.unfinished ?? 0)
}

/** 전체 결과를 한 문장으로. 서버가 낸 outcome을 풀어 쓸 뿐 여기서 다시 판정하지 않는다 */
export function batchVerdict(b: BatchDetail): { word: string; tone: Tone; detail: string } {
  const c = b.counts
  if (b.outcome === null) {
    return { word: b.status === 'queued' ? '차례를 기다리는 중' : '점검 중', tone: 'busy', detail: `입력 ${b.total}개 가운데 ${b.finished}개가 끝났습니다. 전체 결과는 모든 입력이 끝난 뒤에 나옵니다.` }
  }
  if (b.outcome === 'VIOLATION') {
    return { word: '규칙 위반', tone: 'bad', detail: `입력 ${b.total}개 가운데 ${c.VIOLATION}개에서 규칙 위반이 나왔습니다(모두 ${b.violationCount}건). 지금 합치면 안 됩니다.` }
  }
  if (b.outcome === 'TEXT_CONFLICT') {
    return { word: 'Git 충돌', tone: 'warn', detail: 'Git이 두 브랜치를 자동으로 합치지 못했습니다. 먼저 충돌을 풀어야 점검할 수 있습니다.' }
  }
  if (b.outcome === 'PASS') {
    return { word: '문제 없음', tone: 'ok', detail: `입력 ${b.total}개 모두에서 합쳐도 규칙을 지킵니다. 넣지 않은 입력까지 보장하지는 않습니다.` }
  }
  return { word: '판정 보류', tone: 'warn', detail: `입력 ${undecided(b)}개를 판정하지 못했습니다. 나머지 입력이 문제 없음이어도 전체는 "문제 없음"이 아닙니다.` }
}
