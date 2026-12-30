// 연결 파일 양식의 칸들. 양식의 여러 부분(요청, 읽을 표, 로그인, 환경)이 함께 쓴다.
import { useState, type ReactNode } from 'react'
import { parseLoose, showLoose } from '../model/adapterForm'

export type Row = Record<string, unknown>
export type Parsed = { ok: true; value: unknown } | { ok: false; hint: string }
const same = (a: unknown, b: unknown) => JSON.stringify(a) === JSON.stringify(b)

/**
 * 글상자 하나. 적는 동안의 글은 여기서 들고 있다가 뜻이 통하는 값이 됐을 때만 연결 파일에 넣는다.
 * (적는 중의 "1."이나 닫지 않은 따옴표가 값으로 바뀌었다가 글자가 사라지는 일을 막는다.)
 */
export function Cell({
  value,
  show,
  parse,
  onCommit,
  label,
  placeholder,
  wide,
  mono,
}: {
  value: unknown
  show: (v: unknown) => string
  parse: (t: string) => Parsed
  onCommit: (v: unknown) => void
  label: string
  placeholder?: string
  wide?: boolean
  mono?: boolean
}) {
  const [text, setText] = useState(() => show(value))
  const [seen, setSeen] = useState(value)
  const [hint, setHint] = useState<string | null>(null)
  if (!same(seen, value)) {
    // 밖에서 값이 바뀌었다(찾은 주소 넣기, JSON 직접 고치기). 지금 적은 글과 뜻이 다르면 새 값으로 바꾼다
    setSeen(value)
    const now = parse(text)
    if (!now.ok || !same(now.value, value)) {
      setText(show(value))
      setHint(null)
    }
  }
  return (
    <span className={`cell${wide ? ' cell-wide' : ''}`}>
      <input
        type="text"
        className={mono ? 'mono' : undefined}
        value={text}
        aria-label={label}
        aria-invalid={hint ? true : undefined}
        placeholder={placeholder}
        spellCheck={false}
        onChange={(e) => {
          const t = e.target.value
          setText(t)
          const r = parse(t)
          setHint(r.ok ? null : r.hint)
          if (r.ok) {
            setSeen(r.value)
            onCommit(r.value)
          }
        }}
      />
      {hint && <small className="field-error">{hint}</small>}
    </span>
  )
}

export const plain = { show: (v: unknown) => (typeof v === 'string' ? v : v === undefined || v === null ? '' : String(v)), parse: (t: string): Parsed => ({ ok: true, value: t }) }
export const loose = { show: showLoose, parse: (t: string): Parsed => ({ ok: true, value: parseLoose(t) }) }
export const nameOf = (others: string[], what: string) => ({
  show: plain.show,
  parse: (t: string): Parsed => (t.trim() === '' ? { ok: false, hint: `${what}을 적습니다` } : others.includes(t.trim()) ? { ok: false, hint: '이미 있는 이름입니다' } : { ok: true, value: t.trim() }),
})

/** 배열의 한 칸을 바꾸거나(값) 빼고(null) 옮긴다 */
export const replaceAt = <T,>(list: T[], i: number, v: T | null): T[] => (v === null ? list.filter((_, j) => j !== i) : list.map((x, j) => (j === i ? v : x)))
export const move = <T,>(list: T[], i: number, by: number): T[] => {
  const j = i + by
  if (j < 0 || j >= list.length) return list
  const out = [...list]
  ;[out[i], out[j]] = [out[j], out[i]]
  return out
}
/** 항목 하나의 필드를 바꾼다. 빈 값이면 그 필드를 뺀다 */
export const withField = (row: Row, k: string, v: unknown): Row => {
  const out = { ...row }
  if (v === undefined || v === '' || v === null) delete out[k]
  else out[k] = v
  return out
}

export function Section({ title, count, help, children }: { title: string; count?: number; help: ReactNode; children: ReactNode }) {
  return (
    <section className="af-section" aria-label={title}>
      <h3>
        {title}
        {count !== undefined && <span className="dim"> {count}개</span>}
      </h3>
      <p className="dim">{help}</p>
      {children}
    </section>
  )
}


/**
 * {이름: 값} 묶음을 줄마다 고친다(머리글, 환경 변수, 꺼내 둘 값). 이름을 바꿔도 순서는 그대로다.
 * 형식(쓸 수 있는 이름과 값)은 저장할 때 서버가 검사해 알려 준다.
 */
export function Pairs({
  value,
  onChange,
  label,
  keyPlaceholder,
  valuePlaceholder,
  addLabel,
  newKey,
  newValue = '',
}: {
  value: Record<string, string>
  onChange: (v: Record<string, string>) => void
  label: string
  keyPlaceholder?: string
  valuePlaceholder?: string
  addLabel: string
  newKey: string
  newValue?: string
}) {
  const entries = Object.entries(value)
  return (
    <div className="af-body">
      {entries.map(([k, v], j) => (
        <div className="af-pair" key={j}>
          <Cell
            value={k}
            {...nameOf(entries.filter((_, x) => x !== j).map(([name]) => name), '이름')}
            onCommit={(nk) => onChange(Object.fromEntries(entries.map((e, x) => (x === j ? [String(nk), e[1]] : e))))}
            label={`${label} ${j + 1} 이름`}
            placeholder={keyPlaceholder}
            mono
          />
          <Cell value={v} {...plain} onCommit={(nv) => onChange(Object.fromEntries(entries.map((e, x) => (x === j ? [e[0], String(nv)] : e))))} label={`${label} ${j + 1} 값`} placeholder={valuePlaceholder} mono />
          <button type="button" className="btn btn-sm" aria-label={`${label} ${j + 1} 빼기`} onClick={() => onChange(Object.fromEntries(entries.filter((_, x) => x !== j)))}>
            빼기
          </button>
        </div>
      ))}
      <span className="af-tools">
        <button
          type="button"
          className="btn btn-sm"
          onClick={() => {
            let k = newKey
            for (let x = 2; k in value; x++) k = `${newKey}${x}`
            onChange({ ...value, [k]: newValue })
          }}
        >
          {addLabel}
        </button>
      </span>
    </div>
  )
}
