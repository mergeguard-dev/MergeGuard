// 서버 API(server/API.md v1)와 실행기 run.json의 모양.
// 화면은 RunDetail 하나만 다룬다. 고정 기록(fixtures) 모드도 run.json을 RunDetail로 바꿔서 넘긴다.

export const VERSIONS = ['BASE', 'A', 'B', 'MERGED', 'FIXED'] as const
export type VersionName = (typeof VERSIONS)[number]

export type RunStatus = 'queued' | 'running' | 'done' | 'failed'
export type Outcome = 'PASS' | 'VIOLATION' | 'TEXT_CONFLICT' | 'INCONCLUSIVE' | 'INVALID_INPUT'
export type Classification = 'PRE_EXISTING' | 'BRANCH_FAILURE' | 'MERGE_ONLY'
export type RunKind = 'run' | 'replay' | 'fixed-recheck'

export interface Project {
  id: string
  domain: string
  title: string
  branches: string[]
  available: boolean
  /** API v1.16: 점검 준비가 끝났는지(쓸 수 있는 연결 파일과 승인한 규칙). 예제는 늘 true. 예전 서버에는 없다 */
  ready?: boolean
  /** 서버가 처음 값으로 권하는 두 브랜치. 없으면 null (API v1.2) */
  suggested?: { a: string; b: string } | null
  /** 써 보기용 예제인지. 이 값을 주지 않는 서버(API v1.3 이하)와 저장된 기록 보기에서는 없다 (API v1.4) */
  example?: boolean
  /** GitHub에서 받아 온 프로젝트면 그 주소 (API v1.4) */
  origin?: string | null
}

/** POST /api/projects/import 응답 (API v1.4) */
export interface ImportResult {
  id: string
  created: boolean
  /** repo: 저장소에 든 연결 파일, skeleton: 자동으로 만든 뼈대, kept: 전에 고쳐 둔 파일, none: 만들지 못함 */
  adapter: 'repo' | 'repo-invalid' | 'skeleton' | 'kept' | 'none'
  adapterFile: string
  repoDir: string
  /** 지금 점검할 수 없는 저장소면 그 이유들. 쓸 수 있어 보이면 빈 목록. 예전 서버에는 없다 */
  unsupported?: string[]
}

export interface Refs {
  a: string | null
  b: string | null
  fixed: string | null
}

export interface RunSummary {
  runId: string
  parentRunId: string | null
  kind: RunKind | string
  status: RunStatus
  projectId: string | null
  domain: string | null
  caseId: string | null
  source: string | null
  inputSha256: string | null
  refs: Refs
  createdAt: string | null
  startedAt: string | null
  finishedAt: string | null
  durationMs: number | null
  outcome: Outcome | null
  violationCount: number | null
  /** API v1.2: AI 분석에서 시작한 실행이면 그 ID. 예전 서버에는 없다. */
  analysisId?: string | null
  proposalId?: string | null
  /** 사람이 취소한 점검. status는 failed이고 판정이 없다. 예전 서버에는 없다 */
  cancelled?: boolean
  /** API v1.16: 판정은 통과지만 합친 결과에서만 팀 테스트가 실패했거나 브랜치에서 되던 요청이 합친 뒤에 성공하지 못했다. 표시에만 쓴다 */
  needsReview?: boolean
  /** API v1.16: 판정은 통과지만 보낸 요청이 거의 다 모든 버전에서 거절돼 이 입력으로는 시험이 되지 않았다. 표시에만 쓴다 */
  untested?: boolean
  /** 입력 여러 개를 한 번에 돌린 점검(묶음 점검)의 한 건이면 그 묶음과 몇 번째 입력인지 (API v1.16) */
  batch?: BatchMembership | null
}

export interface BatchMembership {
  batchId: string
  index: number
  total: number
}

/** 묶음 점검의 입력 하나. 보통 점검의 요약에 보류 이유와 진행 상황이 붙는다 */
export interface BatchRun extends RunSummary {
  reasons?: string[] | null
  error?: { code: string; message: string } | null
  progress?: Record<string, string> | null
  /** 앞선 입력이 해 둔 빌드를 다시 쓴 버전 */
  buildsReused?: string[]
}

/**
 * 묶음 점검: 두 브랜치를 입력 여러 개로 한 번에 점검한 것 (API v1.16).
 * outcome은 모든 입력이 끝난 뒤에만 있고, 입력별 판정을 세어 정한 것이다(하나라도 위반이면 VIOLATION, 모두 PASS일 때만 PASS).
 */
export interface BatchDetail {
  batchId: string
  projectId: string
  domain: string
  refs: Refs
  commits: Record<string, string>
  createdAt: string
  startedAt: string | null
  finishedAt: string | null
  durationMs: number | null
  status: 'queued' | 'running' | 'done'
  total: number
  finished: number
  outcome: Outcome | null
  counts: Record<string, number>
  violationCount: number
  buildsReused?: number
  runs: BatchRun[]
}

export interface CreateBatchRequest {
  projectId: string
  a: string
  b: string
  fixed?: string | null
  inputs?: { input: unknown; source?: string }[]
  /** true면 inputs 대신 프로젝트에 저장한 상황을 모두 돌린다 */
  saved?: boolean
}

/** 프로젝트에 저장해 두고 늘 돌리는 입력 (API v1.16) */
export interface SavedInput {
  name: string
  caseId: string
  sha256: string
  savedAt: string
  input: unknown
}

export interface Finding {
  rule: string
  subjectId: string
  classification: Classification
  firstSeen: VersionName
  violatedIn: VersionName[]
  presentInMerged: boolean
  resolvedInFixed: boolean | null
  expected: string
  actual: string
}

export interface ParentComparison {
  sameInput: boolean
  sameVersions: boolean
  sameObservations: boolean
  sameVerdict: boolean
}

export interface RunError {
  code: string
  message: string
}

export interface RunDetail extends RunSummary {
  /** 취소를 눌러 실행기를 끝내고 뒷정리하는 중. status는 아직 running이다 */
  cancelling?: boolean
  versions: Partial<Record<VersionName, string | null>>
  ruleVersion: string | null
  seed: number | null
  logPath: string | null
  runnerRunId: string | null
  error: RunError | null
  violations: Finding[]
  reasons: string[]
  /** API v1.13: 점검을 접수할 때 승인하지 않은 규칙 후보. 판정에 들어가지 않았다. 예제와 예전 점검은 null */
  pendingRules?: { id: string; title: string }[] | null
  /** API v1.16: untested일 때, 받은 모든 버전에서 한 번도 성공하지 못한 요청의 이름 */
  untestedSteps?: string[]
  comparedToParent: ParentComparison | null
  record: RunRecord | null
  /** API v1.1: running일 때만 버전별 진행(pending/running/observed/finished). 그 밖에는 null. */
  progress?: Partial<Record<VersionName, 'pending' | 'running' | 'observed' | 'finished'>> | null
  /** API v1.10: 돌고 있는 버전의 단계(추정). build = 빌드와 팀 테스트, run = 앱 실행과 관측 */
  progressStage?: Partial<Record<VersionName, 'build' | 'run'>> | null
}

// ---- 실행기 run.json 원문 ----

export interface TeamTests {
  status: 'PASSED' | 'FAILED' | 'NOT_RUN' | string
  tests?: number
  failed?: number
}

export interface Execution {
  expectedFeatures?: string[]
  buildMs?: number
  runMs?: number
  teamTests?: TeamTests
  observationFile?: string
  features?: string[]
  /** OK, BUILD_FAILED, TIMEOUT, ENVIRONMENT_ERROR, REFUSED_AFTER_MERGE */
  status: string
  detail?: string
  deliveryCount?: number
  /** 예약 도메인: 요청별 응답 "ACCEPTED 201" */
  responses?: Record<string, string>
  bookingCount?: number
  observationSha256?: string
}

/** 공지 도메인의 버전별 검사 요약. 다른 도메인은 키가 다를 수 있으므로 화면은 알 수 없는 키도 그대로 보여 준다. */
export interface NoticeCheck {
  passed: boolean
  totalDeliveries: number
  distinctRecipients: number
  duplicateRecipients: Record<string, number>
  excessDeliveries: number
  missing: string[]
  nonTarget: Record<string, number>
}

export type VersionCheck = NoticeCheck | ({ passed?: boolean } & Record<string, unknown>)

export interface FailedAfterMerge {
  step: string
  before: Partial<Record<VersionName, string>>
  merged: string
  rules: string[]
  /** 정상적인 거절로 확인할 수 있을 때, 이유(title)만 더해 승인하면 되는 규칙 */
  confirm?: { id: string; type: string; step: string; seen: { case: string; setup: string; a: string; b: string; responses: Partial<Record<VersionName, string>>; commits: { A: string; B: string } } }
  /** 똑같은 상황을 사람이 정상이라고 확인해 둔 규칙. changed는 그 뒤 코드가 바뀐 브랜치. mergeguard 폴더의 JSON만 바뀐 것은 뺀다 */
  expectedBy?: { id: string; title: string; changed?: string[] }[]
}

export interface RunRecord {
  runId: string
  parentRunId: string | null
  kind: string
  startedAt: string
  domain: string
  source: string
  inputFile?: string
  inputSha256: string
  caseId: string
  project: { repo: string; refA: string; refB: string; refFixed: string | null }
  ruleVersion: string
  versions: Partial<Record<VersionName, string>>
  merge: { clean: boolean; conflictFiles: string[]; gitOutput: string }
  /** 실행 환경(Docker, 실행 이미지)을 준비하지 못했을 때 실행기가 남긴 원인 한 줄 */
  environmentError?: string
  environment?: {
    isolation: string
    id: string
    timezone: string
    seed: number | null
    seedNote?: string
    buildCommand?: string
    limits?: Record<string, number>
  }
  /** 브랜치에서는 성공했는데 합친 결과에서는 성공하지 못한 요청. accept에도 없고 아무도 확인하지 않은 거절이면 reasons에 REFUSED_AFTER_MERGE도 있다. rules는 그 요청을 보는 succeeds 규칙 */
  failedAfterMerge?: FailedAfterMerge[]
  /** 그 요청을 받은 모든 버전(versions)이 똑같이 거절한 요청. 합쳐서 생긴 일이 아니라 판정에는 쓰지 않는다. responses는 받은 응답 코드, sent번 중 refused번 거절됐고, answer는 앱이 돌려준 본문 앞부분(비밀 값은 가렸다) */
  refusedEverywhere?: { step: string; responses: string; refused: number; sent: number; versions: VersionName[]; answer?: string }[]
  /** 앞 요청(cause)이 거절돼 대상이 없어서 뒤따라 거절된 요청. versions는 버전별 응답이고, 보내지 못했으면 NOT_SENT */
  followOnRefusals?: { step: string; cause: string; versions: Partial<Record<VersionName, string>> }[]
  executions?: Partial<Record<VersionName, Execution>>
  checks: Partial<Record<VersionName, VersionCheck>>
  verdict: { outcome: Outcome; reasons: string[]; findings: Finding[]; fixedOnlyViolations: Finding[] }
  verdictSha256?: string
  observationSha256?: Partial<Record<VersionName, string>>
  durationMs: number
  sourceRepoUnchanged?: boolean
  workspaceRemoved?: boolean
  comparedToParent?: ParentComparison
}

// ---- 버전별 관측 기록(observation.json) ----

export interface NoticeDelivery {
  noticeId: string
  studentId: string
  channel: string
}

export interface Observation {
  status: string
  detail: string
  features: string[]
  deliveries?: NoticeDelivery[]
  [k: string]: unknown
}

// ---- 입력 ----

export interface NoticeInput {
  caseId: string
  domain: 'notice'
  noticeId: string
  students: string[]
  department: string[]
  keyword: string[]
}

export interface BookingInput {
  caseId: string
  domain: 'booking'
  room: string
  existing: { start: number; end: number }
  extendMinutes: number
  newBooking: { start: number; end: number }
  order: string[]
}

export type CaseInput = NoticeInput | BookingInput

export interface CreateRunRequest {
  projectId: string
  a: string
  b: string
  fixed?: string | null
  parentRunId?: string | null
  source: string
  input: unknown
  analysisId?: string | null
  proposalId?: string | null
}

/** 연결한 AI 서비스의 상태. 키는 서버가 내보내지 않는다 (API v1.7). */
export interface AiProvider {
  id: string
  title: string
  /** 정해진 주소. null이면 사용자가 적는다 */
  baseUrl: string | null
  defaultModel: string | null
  keyRequired: boolean
  /** 키를 만드는 페이지 */
  keyPage: string | null
}
export interface AiStatus {
  connected: boolean
  provider?: string
  title?: string
  model?: string
  baseUrl?: string | null
  keySet?: boolean
  /** 서버를 켤 때 환경 변수(MERGEGUARD_AI_API_KEY)로 준 연결. 화면에서 끊어도 다시 켜면 돌아온다 */
  fromEnv?: boolean
  providers: AiProvider[]
}
/** 이 PC의 무료 모델(Ollama) 준비 상태 */
export interface LocalAiStatus {
  /** installing: 모델 실행기 받는 중, starting: 실행기 켜는 중, pulling: 모델 받는 중 */
  state: 'not_running' | 'no_model' | 'installing' | 'starting' | 'pulling' | 'ready'
  model: string
  server: string
  /** 모델 실행기(Ollama)를 서버가 직접 받아 켤 수 있는지. 없으면 예전 서버다 */
  runtime?: { installed: boolean; canInstall: boolean; bytes: number; /** 이것만 설치하면 canInstall이 된다. 지금은 리눅스의 zstd뿐 */ missing?: string }
  status?: string
  completed?: number
  total?: number
  error?: string
  /** 오류에 맞는 안내가 있을 때 그 코드. 디스크가 차서 멈췄으면 LOCAL_MODEL_NO_SPACE */
  errorCode?: string
  /** 고를 수 있는 무료 모델. 맨 앞이 기본(standard). 예전 서버에는 없다 */
  choices?: LocalAiChoice[]
}
export interface LocalAiChoice {
  model: string
  /** 받을 크기. 모르면 0 */
  bytes: number
  license: string | null
  /** 그래픽 카드 없는 PC에서 느린 큰 모델 */
  slow: boolean
  standard: boolean
}
/** 이 PC에 Claude Code가 있는지와 쓰는 법. 서버는 Claude Code의 로그인을 쓰지 않는다 */
export interface ClaudeCodeStatus {
  installed: boolean
  version?: string
  os: 'windows' | 'unix'
  /** 설치 명령 */
  install: string
  /** 플러그인을 넣어 Claude Code를 여는 명령 */
  start: string
  /** 그 안에서 칠 명령 */
  check: string
}
export interface GithubStatus {
  connected: boolean
  login?: string | null
  /** 사용자가 GitHub 페이지에 넣을 코드. 허락을 기다리는 동안에만 있다 */
  pending?: { userCode: string; verificationUri: string; expiresAt: string }
  error?: string
}

export interface ApiErrorBody {
  error: string
  message: string
  details?: string[]
}

// ---- AI 작업 (API v1.2) ----
// ai.*·제안 본문은 AI, git.*·check.*·verified는 서버 확인, decision.*은 사람이 만든 값이다. 화면에서도 섞지 않는다.

export type DecisionStatus = 'pending' | 'adopted' | 'modified' | 'rejected'

export interface Decision {
  status: DecisionStatus
  by: string | null
  via: 'web' | 'terminal' | 'run' | string | null
  note: string | null
  at: string | null
}

export interface Evidence {
  kind: 'code' | 'observation' | string
  version: string
  path?: string
  line?: number
  quote?: string
  match?: Record<string, unknown>
  count?: number
  verified: boolean
  found?: string | null
}

export interface StateAccess {
  state: string
  evidence: Evidence[]
}

export interface Proposal {
  id: string
  type: 'input' | 'explanation' | 'fix'
  title: string
  reason: string | null
  interactionId: string | null
  createdAt: string | null
  check: { status: 'valid' | 'invalid' | string; reasons: string[] }
  decision: Decision
  revises: string | null
  supersededBy: string | null
  runIds: string[]
  input: unknown
  explanation: { runId: string; rule: string; subjectId: string; cause: string; evidence: Evidence[] } | null
  fix: { runId: string; summary: string; files: string[]; diff: string; branch: string | null; commit: string | null; branchCreated: boolean } | null
}

export interface Analysis {
  id: string
  /** 누가 요청했는지. "explain"은 사람이 고른 입력으로 한 점검에 원인만 물어 생긴 기록이다 (API v1.15) */
  requestedBy?: string | null
  status: 'requested' | 'in_progress' | 'done' | 'failed'
  error: RunError | null
  projectId: string
  domain: string
  refs: { a: string; b: string }
  versions: Partial<Record<VersionName, string | null>>
  engine: { tool: string; model: string | null } | null
  createdAt: string | null
  startedAt: string | null
  finishedAt: string | null
  durationMs: number | null
  git: {
    merge: 'clean' | 'conflict' | string
    conflictFiles: string[]
    changes: { side: 'A' | 'B'; branch: string; files: { path: string; added: number; removed: number }[] }[]
    sharedFiles: string[]
  } | null
  ai: {
    summary: string
    changes: { side: 'A' | 'B'; summary: string; reads: StateAccess[]; writes: StateAccess[] }[]
    interactions: { id: string; state: string; title: string; reason: string; evidence: Evidence[] }[]
  } | null
  proposals: Proposal[]
  counts?: { total: number; invalid: number; pending: number; adopted: number; modified: number; rejected: number } | null
}

export interface ProjectDetail extends Project {
  steps?: string[] | null
  exampleInput?: unknown
  checks?: { name: string; ok: boolean; message: string }[] | null
  /** 관측할 표와 기능 구분을 읽을 수 있는 줄로 (API v1.5) */
  observe?: string[] | null
  features?: string[] | null
  /** 연결 파일이 누구 손에서 나왔고 승인됐는지 (API v1.5) */
  adapterState?: AdapterState
  /** 저장소에 들어 있는 규칙 파일. fresh는 아직 이 프로젝트에 없는 규칙의 요구사항, problem은 파일을 읽지 못한 이유. 파일이 없으면 null (API v1.11) */
  repoRules?: { file: string; total: number; fresh: string[]; problem: string | null } | null
  /** 받아 온 프로젝트에만: 이 PC에서 연결 파일과 저장소가 놓인 곳 (API v1.4) */
  adapterFile?: string
  repoDir?: string
}

export interface AdapterState {
  /** none: 없음, skeleton: 자동 뼈대, ai-draft: AI 초안(승인 전), ai-rejected: 거절함, ai-approved: AI 초안을 사람이 승인, human: 사람이 씀 */
  source: 'none' | 'skeleton' | 'ai-draft' | 'ai-rejected' | 'ai-approved' | 'human'
  draftedBy?: { tool: string; model: string | null } | null
  at?: string | null
  note?: string | null
  /** 서버가 AI 초안에서 자동으로 고친 것. AI의 메모(note)와 따로 온다. 화면은 이것만 서버가 고친 것으로 보인다 */
  serverRepairs?: string[]
}

/** 앱 안의 자동 준비(연결한 AI가 연결 파일 초안과 규칙 후보를 쓰고 두 브랜치를 띄워 시험)의 진행 상태 */
export interface SetupState {
  status: 'idle' | 'running' | 'done' | 'failed'
  a?: string
  b?: string
  engine?: { tool: string; model: string | null }
  /** 서버가 한 일을 차례로 적은 줄 */
  log?: { at: string; text: string }[]
  /** 마지막 초안으로 한 연결 시험. output은 실행기가 쓴 글 */
  trials?: { branch: string; ok: boolean; output: string }[]
  trialPassed?: boolean
  /** 규칙 후보가 초안으로 들어갔는지(pending), 연결 파일과 맞지 않아 거절됐는지(refused) */
  rules?: { id: string | null; readable?: string | null; status: 'pending' | 'refused'; reason?: string }[]
  filesSent?: number
  filesNotSent?: number
  aiCalls?: number
  /** 한 번 맡기면 AI를 부르는 최대 횟수. 누르기 전에 알려 준다 */
  maxAiCalls?: number
  error?: { code: string; message: string }
}

export interface ProjectRule {
  id: string
  requirement: string
  readable: string
  /** inferred: 사람의 요구사항이 아니라 AI가 코드를 읽고 제안한 후보. basis는 그 근거 (API v1.5) */
  draftedBy: { tool: string; model: string | null; inferred?: boolean; basis?: string } | null
  createdAt: string | null
  decision: Decision
  /** 규칙 내용 그대로. 화면의 "고치기"가 양식에 다시 채운다 */
  rule?: Record<string, unknown> | null
  /** 취소한 결정과 고치기 전 내용 (API v1.10). 판정에는 쓰이지 않는다 */
  history?: { event: 'reopened' | 'replaced' | string; at: string; decision?: Decision; requirement?: string | null; readable?: string | null }[]
}

export interface RuleSet {
  projectId: string
  editable: boolean
  ruleVersion: string | null
  rules: ProjectRule[]
}

/** 문장으로 적은 요구사항을 연결한 AI가 규칙 초안으로 옮긴 결과 (API v1.15) */
export interface SentenceRuleResult {
  rules: RuleSet
  /** 넣은 초안. 규칙으로 옮기지 못했으면 null */
  drafted: { id: string; readable: string } | null
  /** AI가 적은 메모: 규칙이 무엇을 보고 무엇을 못 보는지, 또는 왜 옮기지 못했는지 */
  note: string | null
  /** 서버가 확인하다 본 것(연결 시험에서 본 표에 없는 필드 등) */
  warnings: string[]
}

/** 화면에서 누른 연결 시험의 상태 (API v1.9). AI를 부르지 않는다 */
export interface TrialState {
  status: 'idle' | 'running' | 'passed' | 'failed'
  branch?: string
  startedAt?: string
  finishedAt?: string
  /** 실행기가 쓴 글의 끝부분: 요청별 응답, 관측한 행, 실패 이유 */
  output?: string
  /** 관측한 표 (API v1.10). rows는 표마다 앞의 몇 행뿐이고 count가 전체 행 수다 */
  observed?: ObservedTable[]
}

export interface ObservedTable {
  table: string
  count: number
  fields: string[]
  rows: Record<string, unknown>[]
}

/** GitHub Action이 읽는 저장소 파일. path는 저장소 최상위에서 본 경로 */
export interface CiExportBundle {
  files: { path: string; content: string }[]
  /** 내보낸 승인된 규칙의 수 */
  approved: number
  /** 승인을 기다려서 넣지 않은 초안의 수 */
  pending: number
}
