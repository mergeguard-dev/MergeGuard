import type { Analysis, BatchDetail, SavedInput, CreateBatchRequest, CreateRunRequest, Observation, Project, ProjectDetail, RuleSet, SentenceRuleResult, RunDetail, RunSummary, VersionName, ImportResult, AiStatus, GithubStatus, LocalAiStatus, ClaudeCodeStatus, SetupState, AdapterState, TrialState, CiExportBundle } from './types'
import type { AdapterScanResult } from '../model/adapterForm'

/**
 * 이 서버의 터미널 명령과 플러그인 위치, 격리 방식.
 * isolation: docker(컨테이너), process(약한 격리), unconfirmed(Docker가 꺼져 있고 약한 격리를 아직 확인하지 않아 점검이 막혀 있음).
 * isolationAsked가 true면 사용자의 확인으로 정한 것이라 화면에서 확인하거나 취소할 수 있다.
 * git이 false면 서버가 Git 없이 켜졌다. 화면은 열리지만 불러오기와 점검은 GIT_MISSING으로 거절된다.
 */
export interface SystemInfo {
  cli: string
  plugin: string
  import?: boolean
  isolation?: string
  isolationAsked?: boolean
  git?: boolean
}

/** needed는 이 서버가 점검에 Docker를 쓰는지, available은 지금 Docker에 닿는지(쓰지 않으면 null). */
export interface DockerState {
  needed: boolean
  available: boolean | null
}

/** 화면이 쓰는 API. 실서버(http)와 고정 기록(fixtures) 두 구현이 있다. */
export interface MergeGuardApi {
  readonly mode: 'http' | 'fixtures'
  listProjects(): Promise<Project[]>
  listRuns(): Promise<RunSummary[]>
  getRun(runId: string): Promise<RunDetail>
  createRun(req: CreateRunRequest): Promise<RunDetail>
  replay(runId: string): Promise<RunDetail>
  /** 끝난 점검 기록을 지운다. 되돌릴 수 없다. 없으면 이 서버(또는 고정 기록 모드)는 지원하지 않는다 */
  deleteRun?(runId: string): Promise<void>
  /** 기다리거나 돌고 있는 점검을 취소한다. 없으면 이 서버는 지원하지 않는다 */
  cancelRun?(runId: string): Promise<RunDetail>
  /** 입력 여러 개를 한 번에 점검한다(묶음 점검). 없으면 이 서버(또는 고정 기록 모드)는 지원하지 않는다 (API v1.16) */
  createBatch?(req: CreateBatchRequest): Promise<BatchDetail>
  getBatch?(id: string): Promise<BatchDetail>
  /** 끝나지 않은 입력을 모두 취소한다 */
  cancelBatch?(id: string): Promise<BatchDetail>
  /** 묶음과 그 안의 점검 기록을 모두 지운다. 되돌릴 수 없다 */
  deleteBatch?(id: string): Promise<void>
  /** 프로젝트에 저장해 둔 "늘 돌릴 상황". 없으면 이 서버는 지원하지 않는다 (API v1.16) */
  listSavedInputs?(projectId: string): Promise<SavedInput[]>
  /** 입력이나 끝난 점검의 입력을 늘 돌릴 상황으로 저장한다. 내용이 같은 것이 있으면 그것을 돌려준다 */
  saveInput?(projectId: string, what: { input: unknown } | { runId: string }): Promise<SavedInput>
  removeSavedInput?(projectId: string, name: string): Promise<void>
  /** 고정된 입력 파일의 원래 바이트 */
  getInputText(runId: string): Promise<string>
  inputDownloadUrl(runId: string): string
  /** 버전별 실제 발송 기록. 없으면 null */
  getObservation(runId: string, version: VersionName): Promise<Observation | null>
  /** 버전별 로그 끝부분. 없으면 null */
  getVersionLog(runId: string, version: VersionName, name: 'build' | 'app' | 'container'): Promise<string | null>
  /** 실행 설정 화면의 공개 예시 입력 */
  listExamples(): Promise<{ name: string; load: () => Promise<unknown> }[]>

  // API v1.2. 예전 서버와 고정 기록 모드에는 없으므로 읽기는 null을 돌려줄 수 있다.
  /** null이면 이 서버가 AI 작업을 지원하지 않는다 */
  listAnalyses(): Promise<Analysis[] | null>
  getAnalysis(id: string): Promise<Analysis>
  /** engine이 builtin이면 AI 없이 서버가 시험 입력을 만들어 끝난 분석을 돌려준다. connected면 연결한 AI에게 맡긴다(진행 중인 분석을 돌려준다). */
  createAnalysis(req: { projectId: string; a: string; b: string; engine?: 'builtin' | 'connected'; k?: number }): Promise<Analysis>
  /** 시작되지 않은 분석(대기 항목)이나 제안 없이 실패한 분석을 지운다. 없으면 이 서버는 지원하지 않는다 */
  cancelAnalysis?(id: string): Promise<void>
  decideProposal(id: string, proposalId: string, decision: 'adopted' | 'rejected', note?: string): Promise<Analysis>
  runProposal(id: string, proposalId: string): Promise<RunDetail>
  /** 이 실행과 연결된 분석. 연결이 없으면 null */
  getRunAi(runId: string): Promise<Analysis | null>
  getProject(id: string): Promise<ProjectDetail | null>
  /**
   * 연결한 AI에게 이 점검의 위반 하나의 원인을 묻는다. 답이 올 때까지 기다리고, 설명이 붙은 분석을 돌려준다.
   * 판정은 바뀌지 않는다. rule을 빼면 첫 위반 (API v1.15)
   */
  explainRun?(runId: string, rule?: string, subjectId?: string): Promise<Analysis>
  /** 연결한 AI에게 위반을 고칠 코드를 묻는다. 수정안은 제안으로만 붙고, 채택과 재검증은 사람이 한다. 없으면 예전 서버다 */
  fixRun?(runId: string, rule?: string, subjectId?: string): Promise<Analysis>
  getRules(id: string): Promise<RuleSet | null>
  /** pending은 내린 결정의 취소다. 초안으로 돌아가 판정에서 빠진다 (API v1.10) */
  decideRule(id: string, ruleId: string, decision: 'adopted' | 'rejected' | 'pending', note?: string): Promise<RuleSet>
  /** 규칙을 지운다. 어떤 상태든 지울 수 있다 (API v1.10) */
  removeRule?(id: string, ruleId: string): Promise<RuleSet>
  /** API v1.3. 이 서버의 터미널 명령과 플러그인 위치. 모르면 null */
  getSystem?(): Promise<SystemInfo | null>
  /** 지금 Docker에 닿는지. 켠 뒤에도 바뀌므로 되풀이해 묻는다. 모르면 null */
  getDocker?(): Promise<DockerState | null>
  /** Docker 없이 약한 격리로 점검해도 된다는 확인을 적거나(true) 취소한다(false). 화면에서 누른 것만 서버가 받는다 */
  setWeakIsolation?(confirm: boolean): Promise<SystemInfo>
  /** GitHub 저장소를 받아 등록한다 (API v1.4). 없으면 이 서버는 지원하지 않는다 */
  importRepo?(url: string): Promise<ImportResult>
  /** 받아 온 프로젝트를 이 PC에서 지운다. 직접 등록한 프로젝트와 예제는 지우지 않는다. 예전 서버에는 없다 */
  removeProject?(id: string): Promise<{ id: string; removed: boolean }>
  /** AI가 쓴 연결 파일 초안을 사람이 승인, 거절하거나 승인을 취소한다 (API v1.5) */
  decideAdapter?(id: string, decision: 'adopted' | 'rejected' | 'pending'): Promise<ProjectDetail>
  /** 지금 연결 파일의 글과 출처 (API v1.9) */
  getAdapter?(id: string): Promise<{ text: string | null; adapterState: AdapterState }>
  /** 사람이 화면에서 쓴 연결 파일을 저장한다. 형식이 틀리면 INVALID_ADAPTER (API v1.9) */
  saveAdapter?(id: string, adapter: unknown): Promise<ProjectDetail>
  /** 저장소의 모든 브랜치에서 찾은 API 주소와 요청 본문 필드. 연결 파일 양식이 고를 거리다 (API v1.10) */
  scanAdapter?(id: string): Promise<AdapterScanResult>
  /** 마지막 연결 시험의 상태 (API v1.9) */
  getTrial?(id: string): Promise<TrialState | null>
  /** 지금 연결 파일로 한 브랜치를 띄워 시험한다. AI를 부르지 않는다 (API v1.9) */
  startTrial?(id: string, branch: string): Promise<TrialState>
  /** 사람이 양식으로 쓴 규칙을 초안으로 넣는다. 승인은 따로 한다 (API v1.9) */
  /** replace: 같은 id의 규칙을 이 내용의 새 초안으로 바꾼다(고치기). 승인했던 규칙도 초안으로 돌아간다 (API v1.10) */
  draftRule?(id: string, requirement: string, rule: Record<string, unknown>, replace?: boolean): Promise<RuleSet>
  /** 저장소의 규칙 파일(mergeguard/rules.json)에서 아직 없는 규칙을 초안으로 넣는다. 승인은 따로 한다 (API v1.11) */
  draftRepoRules?(id: string): Promise<{ rules: RuleSet; refused: { id: string | null; reason: string }[] }>
  /**
   * 문장으로 적은 "지켜야 할 것"을 연결한 AI가 규칙 초안으로 옮긴다. 승인은 따로 한다. drafted가 null이면 규칙으로 옮기지 못한 것이다 (API v1.15)
   */
  draftRuleFromSentence?(id: string, requirement: string): Promise<SentenceRuleResult>
  /** 자동 준비의 진행 상태. 지원하지 않는 서버면 null */
  getSetup?(id: string): Promise<SetupState | null>
  /** 연결한 AI에게 연결 파일 초안과 규칙 후보를 맡긴다. 소스 일부가 그 AI로 나가고 두 브랜치가 이 PC에서 빌드된다 */
  startSetup?(id: string, a: string, b: string, requirement?: string): Promise<SetupState>
  /** 연결 파일과 승인한 규칙을 GitHub Action이 읽는 저장소 파일의 모양으로 받는다. 준비가 덜 됐으면 EXPORT_NOT_READY */
  getExport?(id: string): Promise<CiExportBundle>
  refreshProject?(id: string): Promise<{ id: string; branches: string[] }>
  // API v1.7. 선택 로그인 두 가지. 없으면 이 서버는 지원하지 않는다.
  getAi?(): Promise<AiStatus | null>
  connectAi?(req: { provider: string; baseUrl?: string; model?: string; apiKey?: string }): Promise<AiStatus>
  disconnectAi?(): Promise<AiStatus>
  testAi?(): Promise<{ ok: boolean; provider: string; model: string }>
  /** OpenRouter 로그인 페이지 주소를 받는다. 그 주소로 옮겨 가면 로그인 뒤 이 화면으로 돌아온다 */
  openRouterLogin?(): Promise<{ url: string }>
  getLocalAi?(): Promise<LocalAiStatus | null>
  /**
   * 작은 모델을 받아(이미 있으면 바로) 연결한다. 받는 동안은 getLocalAi로 진행을 본다.
   * 다른 AI가 연결돼 있으면 replace 없이는 AI_ALREADY_CONNECTED로 거절된다
   */
  setupLocalAi?(replace?: boolean, model?: string): Promise<LocalAiStatus>
  getClaudeCode?(): Promise<ClaudeCodeStatus | null>
  getGithub?(): Promise<GithubStatus | null>
  githubLogin?(): Promise<GithubStatus>
  githubLogout?(): Promise<GithubStatus>
}

export class ApiError extends Error {
  readonly code: string
  readonly status: number
  readonly details: string[]
  constructor(status: number, code: string, message: string, details: string[] = []) {
    super(message)
    this.status = status
    this.code = code
    this.details = details
  }
}
