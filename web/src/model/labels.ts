// 코드 → 화면 문구. 색만으로 뜻을 전하지 않도록 모든 상태에 글자 라벨을 붙인다.

export type Tone = 'ok' | 'bad' | 'warn' | 'info' | 'muted' | 'busy'

export const OUTCOME: Record<string, { label: string; tone: Tone; hint: string }> = {
  PASS: { label: '통과', tone: 'ok', hint: '네 버전 모두 관측을 얻었고 모든 기대 조건을 충족했습니다' },
  VIOLATION: { label: '규칙 위반', tone: 'bad', hint: '하나 이상의 규칙이 깨졌습니다' },
  TEXT_CONFLICT: { label: '텍스트 충돌', tone: 'warn', hint: 'Git이 파일 충돌을 보고해 실행하지 않았습니다' },
  INCONCLUSIVE: { label: '판정 보류', tone: 'warn', hint: '빌드·환경 문제로 네 버전을 비교할 수 없거나, 합친 뒤에만 거절된 요청이 있습니다. "문제 없음"이 아닙니다' },
  INVALID_INPUT: { label: '입력 오류', tone: 'warn', hint: '입력이 규격에 맞지 않습니다' },
}

export const RUN_STATUS: Record<string, { label: string; tone: Tone }> = {
  queued: { label: '대기 중', tone: 'busy' },
  running: { label: '실행 중', tone: 'busy' },
  done: { label: '완료', tone: 'info' },
  failed: { label: '실행 실패', tone: 'bad' },
}

export const EXEC_STATUS: Record<string, { label: string; tone: Tone }> = {
  OK: { label: '실행 완료', tone: 'ok' },
  BUILD_FAILED: { label: '빌드 실패', tone: 'warn' },
  TIMEOUT: { label: '시간 초과', tone: 'warn' },
  ENVIRONMENT_ERROR: { label: '환경 오류', tone: 'warn' },
  REFUSED_AFTER_MERGE: { label: '합친 뒤 요청 거절', tone: 'warn' },
}

export const CLASSIFICATION: Record<string, { label: string; short: string; tone: Tone; hint: string }> = {
  MERGE_ONLY: { label: '병합에서 새로 발생', short: '병합 전용', tone: 'bad', hint: 'BASE·A·B는 통과, MERGED에서 처음 실패' },
  BRANCH_FAILURE: { label: '브랜치 단독 실패', short: '브랜치', tone: 'warn', hint: 'BASE는 통과, A 또는 B에서 이미 실패' },
  PRE_EXISTING: { label: '기존 버전부터 실패', short: '기존', tone: 'muted', hint: 'BASE부터 같은 위반' },
}

export const RULE: Record<string, { label: string; unit: string }> = {
  NOTICE_DUPLICATE: { label: '중복 수신', unit: '학생' },
  NOTICE_MISSING: { label: '누락', unit: '학생' },
  NOTICE_NON_TARGET: { label: '대상 밖 수신', unit: '학생' },
  BOOKING_OVERLAP: { label: '예약 겹침', unit: '예약' },
  BOOKING_RESPONSE: { label: '응답 불일치', unit: '요청' },
  BOOKING_STATE: { label: 'DB 상태 불일치', unit: '예약' },
}

export const KIND: Record<string, string> = {
  run: '네 버전 실행',
  replay: '같은 조건 재실행',
  'fixed-recheck': '수정본 재검증',
}

export const FEATURE: Record<string, string> = {
  DEPARTMENT: '학과 구독',
  KEYWORD: '키워드 구독',
  EXTEND: '예약 연장',
  BOOK: '신규 예약',
}

export const VERSION_ROLE: Record<string, string> = {
  BASE: '공통 조상',
  A: '브랜치 A 끝',
  B: '브랜치 B 끝',
  MERGED: 'A에 B를 병합',
  FIXED: '수정본',
}

export const REASON: Record<string, string> = {
  BUILD_FAILED: '빌드 실패',
  ENVIRONMENT_ERROR: '환경 오류',
  REFUSED_AFTER_MERGE: '브랜치에서 되던 요청이 거절됨',
  FEATURE_MISMATCH: '켜진 기능이 규격과 다름',
  TIMEOUT: '시간 초과',
  ISOLATION_UNAVAILABLE: 'Docker에 연결하지 못함',
  IMAGE_UNAVAILABLE: '실행 이미지를 받지 못함',
  OBSERVATION_INVALID: '규칙을 적용할 수 없음',
  MISSING_OBSERVATION: '관측 결과 없음',
}

export function ruleLabel(rule: string) {
  return RULE[rule]?.label ?? rule
}

const VERSION_PREFIX = /^(BASE|A|B|MERGED|FIXED):([\s\S]*)$/

/** 이유에서 버전을 뗀 나머지를 문장으로. "OBSERVATION_INVALID(규칙 R1, …)"의 괄호 안 설명은 그대로 살린다 */
function reasonText(rest: string) {
  const m = /^([A-Z][A-Z0-9_]*)(?:\(([\s\S]*)\))?$/.exec(rest)
  if (m) return REASON[m[1]] ? (m[2] ? `${REASON[m[1]]}: ${m[2]}` : REASON[m[1]]) : rest
  // "RULE_NOT_EVALUATED:R1"처럼 코드 뒤에 대상이 붙은 것
  const i = rest.indexOf(':')
  return i > 0 ? `${REASON[rest.slice(0, i)] ?? rest.slice(0, i)} ${rest.slice(i + 1)}` : rest
}

export function reasonLabel(reason: string) {
  // "B:BUILD_FAILED" 형태도 처리
  const m = VERSION_PREFIX.exec(reason)
  return m ? `${m[1]} ${reasonText(m[2])}` : reasonText(reason)
}

/**
 * 판정하지 못한 이유를 겹치지 않게 묶는다. 같은 이유가 여러 버전에서 나오면 한 번만 말한다
 * (규칙의 필드 이름이 틀리면 네 버전에서 똑같은 문장이 나온다).
 */
export function reasonSummary(reasons: string[]): string[] {
  const groups = new Map<string, string[]>()
  for (const r of reasons) {
    const m = VERSION_PREFIX.exec(r)
    const text = reasonText(m ? m[2] : r)
    const list = groups.get(text) ?? []
    if (m && !list.includes(m[1])) list.push(m[1])
    groups.set(text, list)
  }
  return [...groups].map(([text, vs]) => {
    if (vs.length === 0) return text
    const required = ['BASE', 'A', 'B', 'MERGED'].every((v) => vs.includes(v))
    return `${required ? (vs.includes('FIXED') ? '모든 버전' : '네 버전 모두') : vs.join(', ')}: ${text}`
  })
}

export function shortSha(sha?: string | null) {
  return sha ? sha.slice(0, 7) : '—'
}

export function formatMs(ms?: number | null) {
  if (ms == null) return '—'
  return ms < 1000 ? `${ms}ms` : `${(ms / 1000).toFixed(1)}초`
}

export function formatTime(iso?: string | null) {
  if (!iso) return '—'
  const d = new Date(iso)
  return d.toLocaleString('ko-KR', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false })
}
