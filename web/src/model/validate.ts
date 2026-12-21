import type { CaseInput } from '../api/types'
import { isCustomInput } from './custom'

/**
 * 화면에서 바로 보여 주는 빠른 검사. 최종 검사는 서버(스키마 + 판정 모듈 파서)가 한다.
 * examples/input.schema.json과 docs/02-contract.md의 규칙 일부를 따른다.
 */
export function quickValidate(x: unknown, projectDomain?: string): string[] {
  const errs: string[] = []
  if (!x || typeof x !== 'object' || Array.isArray(x)) return ['입력은 JSON 객체여야 합니다']
  const o = x as Record<string, unknown>
  if (typeof o.caseId !== 'string' || !/^[a-z][a-z0-9-]{0,47}$/.test(o.caseId)) errs.push('caseId: 소문자로 시작하는 1~48자(영소문자·숫자·-)')
  if (o.domain !== 'notice' && o.domain !== 'booking' && o.domain !== 'custom') errs.push('domain: notice, booking, custom 중 하나')
  // custom 값의 모양은 프로젝트가 정한 inputSchema로 서버가 검사한다
  if (o.domain === 'custom' && !isCustomInput(o)) errs.push('values: 입력 값을 담은 객체가 필요합니다')
  if (projectDomain && o.domain && o.domain !== projectDomain) errs.push(`domain: 선택한 프로젝트는 ${projectDomain} 도메인입니다`)
  if (o.domain === 'notice') {
    if (typeof o.noticeId !== 'string' || !/^N[0-9]{2,3}$/.test(o.noticeId)) errs.push('noticeId: N과 숫자 2~3자리')
    const students = arr(o.students, 'students', errs)
    const d = arr(o.department, 'department', errs)
    const k = arr(o.keyword, 'keyword', errs)
    if (students && students.length === 0) errs.push('students: 1명 이상')
    if (students) {
      const all = new Set(students)
      for (const [name, list] of [['department', d], ['keyword', k]] as const)
        for (const s of list ?? []) if (!all.has(s)) errs.push(`${name}: ${s}가 students에 없습니다`)
    }
  }
  if (o.domain === 'booking') {
    for (const key of ['room', 'existing', 'extendMinutes', 'newBooking', 'order']) if (!(key in o)) errs.push(`${key}: 필수 항목`)
  }
  return errs
}

function arr(v: unknown, name: string, errs: string[]): string[] | null {
  if (!Array.isArray(v)) {
    errs.push(`${name}: 학생 ID 배열이어야 합니다`)
    return null
  }
  const bad = v.filter((s) => typeof s !== 'string' || !/^S[0-9]{2,3}$/.test(s))
  if (bad.length) errs.push(`${name}: 형식이 S+숫자 2~3자리가 아닌 값 ${bad.slice(0, 3).join(', ')}`)
  const dup = v.filter((s, i) => v.indexOf(s) !== i)
  if (dup.length) errs.push(`${name}: 같은 집합 안 중복 ${[...new Set(dup)].join(', ')}`)
  if (v.length > 100) errs.push(`${name}: 최대 100명`)
  return v as string[]
}

export function asCase(x: unknown): CaseInput | null {
  return x && typeof x === 'object' ? (x as CaseInput) : null
}
