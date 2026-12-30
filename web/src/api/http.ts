import { ApiError, type DockerState, type MergeGuardApi, type SystemInfo } from './client'
import type { AdapterState, CiExportBundle, TrialState, AiStatus, GithubStatus, LocalAiStatus, ClaudeCodeStatus, SetupState, Analysis, ApiErrorBody, BatchDetail, SavedInput, CreateBatchRequest, ImportResult, CreateRunRequest, Observation, Project, ProjectDetail, RuleSet, SentenceRuleResult, RunDetail, RunSummary, VersionName } from './types'
import type { AdapterScanResult } from '../model/adapterForm'

/** server/API.md v1 구현. base는 보통 ''(Vite 프록시가 /api를 서버로 넘긴다). */
export function createHttpApi(base = ''): MergeGuardApi {
  async function request<T>(path: string, init?: RequestInit): Promise<T> {
    let res: Response
    try {
      res = await fetch(base + path, {
        ...init,
        headers: { Accept: 'application/json', ...(init?.body ? { 'Content-Type': 'application/json' } : {}) },
      })
    } catch (e) {
      throw new ApiError(0, 'SERVER_UNREACHABLE', `실행 서버에 연결할 수 없습니다 (${(e as Error).message})`)
    }
    if (!res.ok) throw await toError(res)
    // 본문 없이 성공한 응답(204, 빈 본문)은 "없음"으로 읽는다
    const body = await res.text()
    return (body.trim() ? JSON.parse(body) : null) as T
  }

  async function optionalText(path: string): Promise<string | null> {
    const res = await fetch(base + path).catch(() => null)
    if (!res || !res.ok) return null
    return res.text()
  }

  /** 없는 경로나 연결되지 않은 기록(404)은 null. 다른 오류는 그대로 던진다. */
  async function optional<T>(path: string): Promise<T | null> {
    return request<T>(path).catch((e: ApiError) => {
      if (e.status === 404) return null
      throw e
    })
  }
  const enc = encodeURIComponent
  const post = <T,>(path: string, body?: unknown) => request<T>(path, { method: 'POST', ...(body === undefined ? {} : { body: JSON.stringify(body) }) })

  return {
    mode: 'http',
    listAnalyses: () => optional<Analysis[]>('/api/analyses?limit=50').then((l) => l?.map(normalizeAnalysis) ?? null),
    getAnalysis: (id) => request<Analysis>(`/api/analyses/${enc(id)}`).then(normalizeAnalysis),
    createAnalysis: (req) => post<Analysis>('/api/analyses', req).then(normalizeAnalysis),
    cancelAnalysis: (id) => request<null>(`/api/analyses/${enc(id)}`, { method: 'DELETE' }).then(() => undefined),
    decideProposal: (id, pid, decision, note) => post<Analysis>(`/api/analyses/${enc(id)}/proposals/${enc(pid)}/decision`, { decision, note: note || null }).then(normalizeAnalysis),
    runProposal: (id, pid) => post<RunDetail>(`/api/analyses/${enc(id)}/proposals/${enc(pid)}/run`).then(normalize),
    getRunAi: (id) => optional<Analysis>(`/api/runs/${enc(id)}/ai`).then((a) => a && normalizeAnalysis(a)),
    fixRun: (id, rule, subjectId) => post<Analysis>(`/api/runs/${enc(id)}/ai/fix`, rule ? { rule, ...(subjectId ? { subjectId } : {}) } : {}).then(normalizeAnalysis),
    explainRun: (id, rule, subjectId) => post<Analysis>(`/api/runs/${enc(id)}/ai/explain`, rule ? { rule, ...(subjectId ? { subjectId } : {}) } : {}).then(normalizeAnalysis),
    getProject: (id) => optional<ProjectDetail>(`/api/projects/${enc(id)}`),
    getRules: (id) => optional<RuleSet>(`/api/projects/${enc(id)}/rules`),
    getSystem: () => optional<SystemInfo>('/api/system'),
    getDocker: () => optional<DockerState>('/api/system/docker'),
    setWeakIsolation: (confirm) => post<SystemInfo>('/api/system/weak-isolation', { confirm }),
    importRepo: (url) => post<ImportResult>('/api/projects/import', { url }),
    removeProject: (id) => request<{ id: string; removed: boolean }>(`/api/projects/${enc(id)}`, { method: 'DELETE' }),
    decideAdapter: (id, decision) => post<ProjectDetail>(`/api/projects/${enc(id)}/adapter/decision`, { decision }),
    getAdapter: (id) => request<{ text: string | null; adapterState: AdapterState }>(`/api/projects/${enc(id)}/adapter`),
    saveAdapter: (id, adapter) => post<ProjectDetail>(`/api/projects/${enc(id)}/adapter`, { adapter }),
    scanAdapter: (id) => request<AdapterScanResult>(`/api/projects/${enc(id)}/adapter/scan`),
    getTrial: (id) => optional<TrialState>(`/api/projects/${enc(id)}/trial`),
    startTrial: (id, branch) => post<TrialState>(`/api/projects/${enc(id)}/trial`, { branch }),
    draftRule: (id, requirement, rule, replace) => post<RuleSet>(`/api/projects/${enc(id)}/rules`, { requirement, rule, ...(replace ? { replace: true } : {}) }),
    draftRepoRules: (id) => post<{ rules: RuleSet; refused: { id: string | null; reason: string }[] }>(`/api/projects/${enc(id)}/rules/from-repo`, {}),
    draftRuleFromSentence: (id, requirement) => post<SentenceRuleResult>(`/api/projects/${enc(id)}/rules/from-sentence`, { requirement }),
    removeRule: (id, rid) => request<RuleSet>(`/api/projects/${enc(id)}/rules/${enc(rid)}`, { method: 'DELETE' }),
    getSetup: (id) => optional<SetupState>(`/api/projects/${enc(id)}/setup`),
    startSetup: (id, a, b, requirement) => post<SetupState>(`/api/projects/${enc(id)}/setup`, requirement ? { a, b, requirement } : { a, b }),
    getExport: (id) => request<CiExportBundle>(`/api/projects/${enc(id)}/export`),
    refreshProject: (id) => post<{ id: string; branches: string[] }>(`/api/projects/${enc(id)}/refresh`),
    getAi: () => optional<AiStatus>('/api/ai'),
    connectAi: (req) => request<AiStatus>('/api/ai', { method: 'PUT', body: JSON.stringify(req) }),
    disconnectAi: () => request<AiStatus>('/api/ai', { method: 'DELETE' }),
    testAi: () => post<{ ok: boolean; provider: string; model: string }>('/api/ai/test'),
    openRouterLogin: () => post<{ url: string }>('/api/ai/openrouter/login'),
    getLocalAi: () => optional<LocalAiStatus>('/api/ai/local'),
    setupLocalAi: (replace, model) => post<LocalAiStatus>('/api/ai/local/setup', model ? { replace: !!replace, model } : { replace: !!replace }),
    getClaudeCode: () => optional<ClaudeCodeStatus>('/api/ai/claude-code').catch(() => null),
    getGithub: () => optional<GithubStatus>('/api/github'),
    githubLogin: () => post<GithubStatus>('/api/github/login'),
    githubLogout: () => request<GithubStatus>('/api/github', { method: 'DELETE' }),
    decideRule: (id, rid, decision, note) => post<RuleSet>(`/api/projects/${enc(id)}/rules/${enc(rid)}/decision`, { decision, note: note || null }),
    listProjects: () => request<Project[]>('/api/projects'),
    listRuns: () => request<RunSummary[]>('/api/runs?limit=50'),
    getRun: (id) => request<RunDetail>(`/api/runs/${encodeURIComponent(id)}`).then(normalize),
    createRun: (req: CreateRunRequest) => request<RunDetail>('/api/runs', { method: 'POST', body: JSON.stringify(req) }).then(normalize),
    replay: (id) => request<RunDetail>(`/api/runs/${encodeURIComponent(id)}/replay`, { method: 'POST' }).then(normalize),
    deleteRun: (id) => request<null>(`/api/runs/${encodeURIComponent(id)}`, { method: 'DELETE' }).then(() => undefined),
    cancelRun: (id) => request<RunDetail>(`/api/runs/${encodeURIComponent(id)}/cancel`, { method: 'POST' }).then(normalize),
    createBatch: (req: CreateBatchRequest) => request<BatchDetail>('/api/batches', { method: 'POST', body: JSON.stringify(req) }),
    getBatch: (id) => request<BatchDetail>(`/api/batches/${encodeURIComponent(id)}`),
    cancelBatch: (id) => request<BatchDetail>(`/api/batches/${encodeURIComponent(id)}/cancel`, { method: 'POST' }),
    listSavedInputs: (id) => request<SavedInput[]>(`/api/projects/${encodeURIComponent(id)}/inputs`),
    saveInput: (id, what) => request<SavedInput>(`/api/projects/${encodeURIComponent(id)}/inputs`, { method: 'POST', body: JSON.stringify(what) }),
    removeSavedInput: (id, name) => request<null>(`/api/projects/${encodeURIComponent(id)}/inputs/${encodeURIComponent(name)}`, { method: 'DELETE' }).then(() => undefined),
    deleteBatch: (id) => request<null>(`/api/batches/${encodeURIComponent(id)}`, { method: 'DELETE' }).then(() => undefined),
    async getInputText(id) {
      const t = await optionalText(`/api/runs/${encodeURIComponent(id)}/input`)
      if (t === null) throw new ApiError(404, 'INPUT_NOT_FOUND', '입력 파일을 불러오지 못했습니다')
      return t
    },
    inputDownloadUrl: (id) => `${base}/api/runs/${encodeURIComponent(id)}/input`,
    async getObservation(id, v: VersionName) {
      const t = await optionalText(`/api/runs/${encodeURIComponent(id)}/versions/${v}/observation`)
      return t === null ? null : (JSON.parse(t) as Observation)
    },
    getVersionLog: (id, v, name) => optionalText(`/api/runs/${encodeURIComponent(id)}/versions/${v}/log?name=${name}`),
    async listExamples() {
      // 서버가 examples/ 의 공개 예시를 직접 준다. 예전 서버(목록 API가 없음)에서는 웹에 같이 들어 있는 사본을 쓴다.
      const list = await optional<{ name: string; input: unknown }[]>('/api/examples').catch(() => null)
      if (list && list.length) return list.map((e) => ({ name: e.name, load: async () => e.input }))
      return fixtureExamples()
    },
  }
}

async function toError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as ApiErrorBody
    return new ApiError(res.status, body.error ?? `HTTP_${res.status}`, body.message ?? res.statusText, body.details ?? [])
  } catch {
    // 프록시가 서버에 닿지 못하면 영어 상태 문구만 온다. 무엇을 하면 되는지로 바꿔 보여 준다
    const down = res.status === 502 || res.status === 503 || res.status === 504
    return new ApiError(res.status, `HTTP_${res.status}`, down ? '점검 서버가 응답하지 않습니다. 서버가 켜져 있는지 확인하고 다시 시도하세요.' : res.statusText || '서버 오류')
  }
}

export async function fixtureExamples(): Promise<{ name: string; load: () => Promise<unknown> }[]> {
  const res = await fetch('fixtures/examples.json').catch(() => null)
  if (!res || !res.ok) return []
  const names = (await res.json()) as string[]
  return names.map((f) => ({
    name: f.replace(/\.json$/, ''),
    load: async () => (await fetch(`fixtures/examples/${f}`)).json(),
  }))
}

/** 판정 전에는 서버가 violations·reasons를 null로 보낸다. 화면은 빈 목록으로 다룬다(status로 실행 중을 구분). */
export function normalize(d: RunDetail): RunDetail {
  return {
    ...d,
    refs: d.refs ?? { a: null, b: null, fixed: null },
    versions: d.versions ?? {},
    violations: d.violations ?? [],
    reasons: d.reasons ?? [],
  }
}

export function normalizeAnalysis(a: Analysis): Analysis {
  return { ...a, versions: a.versions ?? {}, proposals: (a.proposals ?? []).map((p) => ({ ...p, runIds: p.runIds ?? [], check: { ...p.check, reasons: p.check?.reasons ?? [] } })) }
}
