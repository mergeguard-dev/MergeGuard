import type { Execution, RunDetail, VersionName } from '../api/types'
import { VERSIONS } from '../api/types'
import { EXEC_STATUS, type Tone } from './labels'

/** 비교 화면 한 열의 상태. 빈 결과, 실행 중, 실패를 서로 다른 값으로 구분한다. */
export type CellState =
  | { kind: 'queued'; label: string; tone: Tone }
  | { kind: 'running'; label: string; tone: Tone }
  | { kind: 'executed'; label: string; tone: Tone; exec: Execution }
  | { kind: 'failed'; label: string; tone: Tone; exec: Execution }
  | { kind: 'skipped'; label: string; tone: Tone; why: string }
  | { kind: 'run-failed'; label: string; tone: Tone; why: string }

/** 이 실행에서 열로 보여 줄 버전. FIXED는 수정본 재검증일 때만. */
export function columnsOf(run: RunDetail): VersionName[] {
  const hasFixed = !!run.refs.fixed || !!run.versions.FIXED || !!run.record?.executions?.FIXED
  return VERSIONS.filter((v) => v !== 'FIXED' || hasFixed)
}

export function cellState(run: RunDetail, v: VersionName): CellState {
  if (run.cancelled) return { kind: 'run-failed', label: '취소함', tone: 'warn', why: run.error?.message ?? '점검을 취소했습니다' }
  if (run.status === 'failed') {
    return { kind: 'run-failed', label: '실행 실패', tone: 'bad', why: run.error?.message ?? '실행기가 기록을 남기지 못했습니다' }
  }
  if (run.status === 'queued') return { kind: 'queued', label: '대기 중', tone: 'busy' }
  if (run.status === 'running') {
    const p = run.progress?.[v]
    if (p === 'pending') return { kind: 'queued', label: '대기 중', tone: 'busy' }
    if (p === 'observed') return { kind: 'running', label: '관측 완료 · 판정 대기', tone: 'busy' }
    if (p === 'finished') return { kind: 'running', label: '끝남(관측 없음) · 판정 대기', tone: 'busy' }
    const stage = run.progressStage?.[v]
    return { kind: 'running', label: stage === 'build' ? '빌드와 팀 테스트 중' : stage === 'run' ? '앱 실행과 관측 중' : '실행 중', tone: 'busy' }
  }
  const exec = run.record?.executions?.[v]
  if (exec) {
    const s = EXEC_STATUS[exec.status] ?? { label: exec.status, tone: 'warn' as Tone }
    return exec.status === 'OK'
      ? { kind: 'executed', label: s.label, tone: 'ok', exec }
      : { kind: 'failed', label: s.label, tone: s.tone, exec }
  }
  if (run.outcome === 'TEXT_CONFLICT') {
    return v === 'MERGED'
      ? { kind: 'skipped', label: '병합 불가', tone: 'warn', why: 'Git이 파일 충돌을 보고해 합친 결과를 만들지 않았습니다' }
      : { kind: 'skipped', label: '실행 안 함', tone: 'muted', why: '병합 충돌로 네 버전 실행을 시작하지 않았습니다' }
  }
  return { kind: 'skipped', label: '기록 없음', tone: 'muted', why: '이 버전의 실행 기록이 없습니다' }
}

export function isTerminal(run: RunDetail) {
  return run.status === 'done' || run.status === 'failed'
}

/** 해당 실행에 연결된 수정본 재검증·재실행 찾기 */
export function childrenOf<T extends { parentRunId: string | null; kind: string }>(runs: T[], runId: string) {
  return runs.filter((r) => r.parentRunId === runId)
}
