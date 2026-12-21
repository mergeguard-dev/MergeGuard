// 오류 안내와 첫 실행 안내에 쓰는 고정된 글. AI를 부르지 않고, 서버가 꺼져 있어도 보이도록 화면에 함께 묶는다.
// 원본은 서버와 터미널 명령도 함께 쓰는 server/src/main/resources/guides.json 하나다.
import raw from '../../../server/src/main/resources/guides.json'

export type Os = 'mac' | 'windows' | 'linux'
export type GuideTarget = 'settings' | 'home' | 'project' | 'new' | 'retry'
export interface GuideAction {
  label: string
  to?: GuideTarget
  href?: string
}
export interface Guide {
  code: string
  /** api: 요청이 거절됨, run: 점검이 끝나지 못함, start: 켜기 전 터미널에 나옴, web: 화면에서만 생김 */
  kind: 'api' | 'run' | 'start' | 'web'
  cause: string
  steps: string[]
  stepsByOs?: Partial<Record<Os, string[]>>
  action?: GuideAction
}

/** 안내 글의 {port}를 이 화면이 열린 포트로, {otherPort}를 그 다음 포트로 바꾼다. 서버의 Guides.fill과 같은 규칙이다.
 * 주소에 포트가 없는 곳(정적 사본 등)에서는 기본 포트 8080을 쓴다 */
export function fillPort(text: string, port: string = typeof window === 'undefined' ? '' : window.location.port): string {
  const p = /^\d+$/.test(port) ? port : '8080'
  return text.split('{port}').join(p).split('{otherPort}').join(String(Number(p) + 1))
}

function filled(g: Guide): Guide {
  const byOs = g.stepsByOs
    ? Object.fromEntries(Object.entries(g.stepsByOs).map(([os, steps]) => [os, (steps ?? []).map((s) => fillPort(s))])) as Guide['stepsByOs']
    : undefined
  return { ...g, cause: fillPort(g.cause), steps: g.steps.map((s) => fillPort(s)), ...(byOs ? { stepsByOs: byOs } : {}) }
}

export const GUIDES = (raw as { errors: Guide[] }).errors.map(filled)
const BY_CODE = new Map(GUIDES.map((g) => [g.code, g]))

export const KIND_TITLE: Record<Guide['kind'], string> = {
  start: 'MergeGuard를 켤 때',
  api: '화면에서 무언가를 눌렀을 때',
  run: '점검이 끝나지 못했을 때',
  web: '화면 자체의 문제',
}
export const OS_NAME: Record<Os, string> = { mac: '맥', windows: '윈도우', linux: '리눅스' }

/** 안내가 따로 있는 코드인가 */
export function hasGuide(code: string | null | undefined) {
  return !!code && BY_CODE.has(code)
}

/** 코드에 맞는 안내. 없는 코드라도 화면이 비지 않도록 일반 안내를 돌려준다 */
export function findGuide(code: string | null | undefined): Guide {
  if (code && BY_CODE.has(code)) return BY_CODE.get(code)!
  // 서버가 코드 없이 답하면 HTTP_500이나 영어 상태 문구가 코드 자리에 온다
  if (code && (/^HTTP_\d+$/.test(code) || !/^[A-Z][A-Z0-9_]*$/.test(code))) return BY_CODE.get('HTTP_ERROR')!
  return BY_CODE.get('UNKNOWN')!
}

/** MergeGuard는 화면을 보는 PC에서 돌기 때문에 브라우저의 운영체제가 곧 서버의 운영체제다 */
export function detectOs(ua: string = typeof navigator === 'undefined' ? '' : navigator.userAgent): Os {
  if (/Windows/i.test(ua)) return 'windows'
  if (/Mac OS X|Macintosh/i.test(ua)) return 'mac'
  return 'linux'
}

export interface SeenError {
  code: string
  message: string
  details: string[]
}
let last: SeenError | null = null

/** 방금 난 오류를 안내 화면이 그대로 보여 줄 수 있게 적어 둔다 (새로 고치면 사라진다) */
export function rememberError(e: { code?: string | null; message?: string; details?: string[] }) {
  if (!e.code) return
  last = { code: e.code, message: e.message ?? '', details: e.details ?? [] }
}
export function seenError(code: string): SeenError | null {
  return last && last.code === code ? last : null
}

/** 안내 화면 주소. from은 오류가 난 화면으로, 돌아가기와 다시 시도에 쓴다 */
export function guidePath(code: string, from?: string) {
  const q = from && from !== '/' ? `?from=${encodeURIComponent(from)}` : ''
  return `/help/errors/${encodeURIComponent(code)}${q}`
}

/** 지금 화면의 주소(쿼리 포함). 안내 화면 자신은 빼서 돌아가기가 제자리를 돌지 않게 한다 */
export function currentPath() {
  const raw = (typeof window === 'undefined' ? '' : window.location.hash).replace(/^#/, '') || '/'
  return raw.startsWith('/help') ? '/' : raw
}

const SEEN_KEY = 'mergeguard.start.seen'
export function startSeen() {
  try {
    return window.localStorage.getItem(SEEN_KEY) === '1'
  } catch {
    return true
  }
}
export function markStartSeen() {
  try {
    window.localStorage.setItem(SEEN_KEY, '1')
  } catch {
    // 저장소를 못 쓰는 브라우저에서는 매번 안내를 띄우지 않도록 본 것으로 친다
  }
}

/** AI가 없거나 답하지 못했다는 뜻의 코드. 이 오류에서는 멈추지 않고 AI 없는 길로 이어 간다 */
export const AI_DOWN = new Set(['AI_NOT_CONNECTED', 'AI_FAILED', 'AI_SETTINGS_BROKEN', 'LOCAL_MODEL_NOT_RUNNING', 'DIFF_TOO_LARGE'])
