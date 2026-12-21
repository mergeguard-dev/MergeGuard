import { ApiError, type MergeGuardApi } from './client'
import { fixtureExamples } from './http'
import type { Observation, Project, RunDetail, RunRecord, RunSummary, VersionName } from './types'

/**
 * 서버 없이 runs/ 의 실제 실행 기록(public/fixtures 사본)을 읽는다.
 * 새 실행과 재실행은 서버가 있어야 하므로 거절한다. 결과를 꾸며 내지 않는다.
 */
export function createFixtureApi(base = 'fixtures/'): MergeGuardApi {
  const cache = new Map<string, Promise<RunDetail>>()
  let indexP: Promise<{ runId: string }[]> | null = null

  async function json<T>(path: string): Promise<T | null> {
    const res = await fetch(base + path).catch(() => null)
    if (!res || !res.ok) return null
    return (await res.json()) as T
  }
  async function text(path: string): Promise<string | null> {
    const res = await fetch(base + path).catch(() => null)
    if (!res || !res.ok) return null
    return res.text()
  }
  function index() {
    indexP ??= json<{ runs: { runId: string }[] }>('index.json').then((d) => d?.runs ?? [])
    return indexP
  }
  function getRun(id: string): Promise<RunDetail> {
    let p = cache.get(id)
    if (!p) {
      p = json<RunRecord>(`runs/${id}/run.json`).then((r) => {
        if (!r) throw new ApiError(404, 'RUN_NOT_FOUND', `실행 기록이 없습니다: ${id}`)
        return recordToDetail(r)
      })
      cache.set(id, p)
    }
    return p
  }
  const serverOnly = () =>
    Promise.reject(new ApiError(503, 'SERVER_REQUIRED', '고정 기록 보기 모드입니다. 새 실행과 재실행은 실행 서버를 켠 뒤 할 수 있습니다.'))

  return {
    mode: 'fixtures',
    async listProjects(): Promise<Project[]> {
      const runs = await Promise.all((await index()).map((r) => getRun(r.runId)))
      const byId = new Map<string, Project>()
      for (const r of runs) {
        if (!r.projectId || !r.record) continue
        const p = byId.get(r.projectId) ?? { id: r.projectId, domain: r.domain ?? '', title: r.projectId, branches: [], available: false }
        for (const b of [r.refs.a, r.refs.b, r.refs.fixed]) if (b && !p.branches.includes(b)) p.branches.push(b)
        p.branches.sort()
        byId.set(r.projectId, p)
      }
      return [...byId.values()]
    },
    async listRuns() {
      const runs = await Promise.all((await index()).map((r) => getRun(r.runId)))
      return runs.sort((a, b) => (b.startedAt ?? '').localeCompare(a.startedAt ?? ''))
    },
    getRun,
    createRun: serverOnly,
    replay: serverOnly,
    async getInputText(id) {
      const t = await text(`runs/${id}/input.json`)
      if (t === null) throw new ApiError(404, 'INPUT_NOT_FOUND', '입력 파일이 없습니다')
      return t
    },
    inputDownloadUrl: (id) => `${base}runs/${id}/input.json`,
    getObservation: (id, v: VersionName) => json<Observation>(`runs/${id}/${v}/observation.json`),
    getVersionLog: (id, v, name) => text(`runs/${id}/${v}/${name}.log`),
    listExamples: () => fixtureExamples(),
    listAnalyses: async () => null,
    getAnalysis: serverOnly,
    createAnalysis: serverOnly,
    decideProposal: serverOnly,
    runProposal: serverOnly,
    getRunAi: async () => null,
    getProject: async () => null,
    getRules: async () => null,
    decideRule: serverOnly,
  }
}

/** 실행기 run.json → 서버 RunDetail 모양. 서버의 변환 규칙(API.md)과 같게 맞춘다. */
export function recordToDetail(r: RunRecord): RunDetail {
  const projectId = r.project?.repo ? r.project.repo.split('/').filter(Boolean).pop() ?? null : null
  const findings = r.verdict?.findings ?? []
  const summary: RunSummary = {
    runId: r.runId,
    parentRunId: r.parentRunId ?? null,
    kind: r.kind,
    // 판정이 없는 기록(실행기가 중간에 실패)은 서버의 failed와 같게 본다
    status: r.verdict ? 'done' : 'failed',
    projectId,
    domain: r.domain,
    caseId: r.caseId,
    source: r.source,
    inputSha256: r.inputSha256,
    refs: { a: r.project?.refA ?? null, b: r.project?.refB ?? null, fixed: r.project?.refFixed ?? null },
    createdAt: r.startedAt,
    startedAt: r.startedAt,
    finishedAt: r.startedAt && r.durationMs != null ? new Date(Date.parse(r.startedAt) + r.durationMs).toISOString() : null,
    durationMs: r.durationMs ?? null,
    outcome: r.verdict?.outcome ?? null,
    violationCount: r.verdict ? findings.length : null,
  }
  return {
    ...summary,
    versions: { BASE: null, A: null, B: null, MERGED: null, FIXED: null, ...r.versions },
    ruleVersion: r.ruleVersion ?? null,
    seed: r.environment?.seed ?? null,
    logPath: null,
    runnerRunId: r.runId,
    error: r.verdict ? null : { code: 'NO_VERDICT', message: '실행 기록에 판정이 없습니다(실행기가 중간에 멈춤)' },
    violations: findings,
    reasons: r.verdict?.reasons ?? [],
    comparedToParent: r.comparedToParent ?? null,
    record: r,
  }
}
