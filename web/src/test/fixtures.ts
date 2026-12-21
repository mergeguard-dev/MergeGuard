// 테스트는 runs/ 실제 기록 사본(public/fixtures)을 읽는다. 숫자를 테스트에 직접 적지 않고 기록에서 계산해 비교한다.
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { recordToDetail } from '../api/fixtures'
import type { RunRecord } from '../api/types'

const dir = resolve(process.cwd(), 'public/fixtures')

export function index(): { runId: string; kind: string; outcome: string | null; caseId: string; refFixed: string | null }[] {
  return JSON.parse(readFileSync(resolve(dir, 'index.json'), 'utf8')).runs
}
export function record(runId: string): RunRecord {
  return JSON.parse(readFileSync(resolve(dir, 'runs', runId, 'run.json'), 'utf8'))
}
export function detail(runId: string) {
  return recordToDetail(record(runId))
}
export function inputOf(runId: string) {
  return JSON.parse(readFileSync(resolve(dir, 'runs', runId, 'input.json'), 'utf8'))
}
export function observation(runId: string, v: string) {
  try {
    return JSON.parse(readFileSync(resolve(dir, 'runs', runId, v, 'observation.json'), 'utf8'))
  } catch {
    return null
  }
}
/** 조건에 맞는 첫 실행 ID. 없으면 테스트가 실패하도록 던진다 */
export function findRun(pred: (r: ReturnType<typeof index>[number]) => boolean) {
  const r = index().find(pred)
  if (!r) throw new Error('조건에 맞는 실행 기록이 fixtures에 없습니다. npm run fixtures를 먼저 실행하세요.')
  return r.runId
}
