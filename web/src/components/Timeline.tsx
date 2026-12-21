import { BOOKING_KO, hhmm, overlapsIn, type Span } from '../model/booking'
import type { Side } from '../model/story'

/**
 * 한 실습실의 예약 구간을 시간축에 그린다. 겹치는 구간은 빗금과 글자로 표시한다.
 * range를 주면 여러 칸이 같은 축을 쓴다(나란히 비교할 때).
 * sides는 그 예약을 만든 기능의 브랜치, splitAt은 연장으로 늘어난 부분이 시작되는 시각.
 */
export function Timeline({
  spans,
  range,
  compact = false,
  label,
  sides = {},
  splitAt,
}: {
  spans: Span[]
  range?: [number, number]
  compact?: boolean
  label?: string
  sides?: Record<string, Side | null>
  splitAt?: number
}) {
  const [lo, hi] = range ?? axisOf(spans)
  const pct = (m: number) => ((m - lo) / (hi - lo)) * 100
  const overlaps = overlapsIn(spans)
  const ticks: number[] = []
  const step = compact ? 60 : 30
  for (let t = Math.ceil(lo / step) * step; t <= hi; t += step) if (t > lo && t < hi) ticks.push(t)
  const row = compact ? 18 : 40
  return (
    <div className={`timeline ${compact ? 'timeline-compact' : ''}`} role="img" aria-label={label ?? describe(spans, overlaps)}>
      <div className="tl-track" style={{ height: row * Math.max(spans.length, compact ? 2 : 1) + 4 }}>
        {ticks.map((t) => (
          <i key={t} className="tl-tick" style={{ left: `${pct(t)}%` }} />
        ))}
        {overlaps.map((o) => (
          <div key={o.id} className="tl-overlap" style={{ left: `${pct(o.start)}%`, width: `${pct(o.end) - pct(o.start)}%` }} title={`${o.end - o.start}분 겹침`} />
        ))}
        {spans.map((s, i) => {
          const grown = s.id === 'EXISTING' && splitAt != null && s.end > splitAt ? splitAt : null
          const name = BOOKING_KO[s.id] ?? s.id
          return (
            <div
              key={s.id}
              className={`tl-bar tl-${s.id} side-${sides[s.id] ?? 'none'}`}
              style={{ left: `${pct(s.start)}%`, width: `${pct(s.end) - pct(s.start)}%`, top: i * row + 2 }}
              title={`${name} ${hhmm(s.start)}~${hhmm(s.end)}`}
            >
              {grown !== null && <i className="tl-grown" style={{ left: `${((grown - s.start) / (s.end - s.start)) * 100}%` }} title={`연장된 시간 ${hhmm(grown)}~${hhmm(s.end)}`} />}
              <span>{compact ? name.replace(' 예약', '') : `${name} ${hhmm(s.start)}~${hhmm(s.end)}`}</span>
            </div>
          )
        })}
      </div>
      <div className="tl-axis">
        {ticks.map((t) => (
          <span key={t} style={{ left: `${pct(t)}%` }}>
            {hhmm(t)}
          </span>
        ))}
      </div>
      {overlaps.length > 0 && <div className="tl-note bad-text">{overlaps.map((o) => `${hhmm(o.start)}~${hhmm(o.end)} ${o.end - o.start}분 겹침`).join(', ')}</div>}
    </div>
  )
}

export function axisOf(spans: Span[]): [number, number] {
  if (spans.length === 0) return [540, 660]
  const lo = Math.min(...spans.map((s) => s.start))
  const hi = Math.max(...spans.map((s) => s.end))
  return [Math.floor((lo - 15) / 30) * 30, Math.ceil((hi + 15) / 30) * 30]
}

function describe(spans: Span[], overlaps: Span[]) {
  const s = spans.map((x) => `${BOOKING_KO[x.id] ?? x.id} ${hhmm(x.start)}~${hhmm(x.end)}`).join(', ')
  return overlaps.length ? `${s}. ${overlaps.map((o) => `${o.end - o.start}분 겹침`).join(', ')}` : `${s || '예약 없음'}. 겹침 없음`
}
