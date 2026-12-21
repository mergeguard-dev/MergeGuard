import type { MergeGuardApi } from '../api/client'
import { ApiError } from '../api/client'
import type { Analysis, RunDetail, VersionName } from '../api/types'
import { detail, index, inputOf, observation } from './fixtures'

/** 테스트용 API: fixtures 기록 + 덮어쓸 실행(실행 중·실패 상태) */
export function fakeApi(overrides: Record<string, RunDetail> = {}, calls: string[] = [], extra: Partial<MergeGuardApi> = {}): MergeGuardApi {
  const get = (id: string): RunDetail => {
    if (overrides[id]) return overrides[id]
    try {
      return detail(id)
    } catch {
      throw new ApiError(404, 'RUN_NOT_FOUND', `없음 ${id}`)
    }
  }
  return {
    mode: 'http',
    listProjects: async () => [{ id: 'notice-lab', domain: 'notice', title: '공지 알림 실험 저장소', branches: ['feature/department', 'feature/keyword', 'fix/dedupe-recipients', 'main'], available: true }],
    listRuns: async () => [...Object.values(overrides), ...index().map((r) => detail(r.runId))],
    getRun: async (id) => get(id),
    createRun: async (req) => {
      calls.push(`create:${JSON.stringify(req)}`)
      return { ...detail(index()[0].runId), runId: 'NEW', status: 'queued' }
    },
    replay: async (id) => {
      calls.push(`replay:${id}`)
      return { ...get(id), runId: 'REPLAY', status: 'queued' }
    },
    getInputText: async (id) => JSON.stringify(inputOf(overrides[id]?.parentRunId ?? id)),
    inputDownloadUrl: (id) => `/api/runs/${id}/input`,
    getObservation: async (id, v: VersionName) => observation(id, v),
    getVersionLog: async () => 'BUILD FAILED in 4s',
    listExamples: async () => [],
    // 기본은 AI 작업이 없는 예전 서버와 같다
    listAnalyses: async () => null,
    getAnalysis: async () => Promise.reject(new ApiError(404, 'ANALYSIS_NOT_FOUND', '없음')),
    createAnalysis: async () => Promise.reject(new ApiError(404, 'HTTP_404', '없음')),
    decideProposal: async () => Promise.reject(new ApiError(404, 'HTTP_404', '없음')),
    runProposal: async () => Promise.reject(new ApiError(404, 'HTTP_404', '없음')),
    getRunAi: async (): Promise<Analysis | null> => null,
    getProject: async () => null,
    getRules: async () => null,
    decideRule: async () => Promise.reject(new ApiError(404, 'HTTP_404', '없음')),
    ...extra,
  }
}

/** 원래 실행을 "실행 중" 상태로 바꾼 사본 (서버가 record를 아직 안 채운 상태) */
export function asRunning(base: RunDetail, status: 'queued' | 'running' = 'running'): RunDetail {
  // 실제 서버처럼 판정 전 violations·reasons는 null로 온다 (http 클라이언트가 정규화)
  return { ...base, runId: `${base.runId}-RUNNING`, status, outcome: null, violations: [], violationCount: null, record: null, durationMs: null, comparedToParent: null }
}
export function asFailed(base: RunDetail): RunDetail {
  return { ...asRunning(base), runId: `${base.runId}-FAILED`, status: 'failed', error: { code: 'RUNNER_TIMEOUT', message: '실행기가 제한 시간 안에 끝나지 않았습니다' } }
}
