import type { Finding, RunDetail, VersionName } from '../api/types'

/** 직접 등록한 프로젝트(domain: custom). 단계와 표 이름은 프로젝트가 정하므로 화면은 기록에 있는 이름을 그대로 쓴다. */
export type Row = Record<string, unknown>
export type Tables = Record<string, Row[]>

export interface CustomInput {
  caseId: string
  domain: 'custom'
  values: Record<string, unknown>
}

export function isCustomInput(x: unknown): x is CustomInput {
  const o = x as CustomInput
  return !!o && o.domain === 'custom' && !!o.values && typeof o.values === 'object' && !Array.isArray(o.values)
}

/** 객체 배열인 항목만 표로 본다 */
export function tablesOf(x: unknown): Tables {
  if (!x || typeof x !== 'object') return {}
  return Object.fromEntries(
    Object.entries(x).filter((e): e is [string, Row[]] => Array.isArray(e[1]) && e[1].every((r) => !!r && typeof r === 'object' && !Array.isArray(r))),
  )
}

export function stepsOf(run: RunDetail, v: VersionName): Record<string, string> {
  return (run.record?.checks?.[v] as { responses?: Record<string, string> } | undefined)?.responses ?? {}
}

/** "payable = -1000" 꼴의 실제 값. 다른 꼴이면 null */
export function actualValue(f: Finding): { field: string; value: string } | null {
  const m = /^([\w.]+) = (.+)$/.exec(f.actual)
  return m ? { field: m[1], value: m[2] } : null
}

export function showValue(v: unknown): string {
  return v === null || v === undefined ? '없음' : typeof v === 'object' ? JSON.stringify(v) : String(v)
}
