import type { NoticeInput, Observation, RunDetail, VersionName } from '../api/types'
import { FEATURE } from '../model/labels'
import { expectedRecipients } from '../model/notice'
import { sideOf } from '../model/story'
import { navigate } from '../router'

/**
 * 학생 한 명이 한 칸. 받은 알림 하나가 점 하나이고 색은 알림을 보낸 기능의 브랜치다.
 * 구독 조건으로 묶어 두 조건이 겹치는 학생에게만 문제가 생기는지 바로 보이게 한다.
 */
export function Recipients({ run, version, input, obs }: { run: RunDetail; version: VersionName; input: NoticeInput; obs: Observation }) {
  const d = new Set(input.department)
  const k = new Set(input.keyword)
  const groups = [
    { label: `${FEATURE.DEPARTMENT}만`, ids: input.students.filter((s) => d.has(s) && !k.has(s)) },
    { label: '둘 다 구독', ids: input.students.filter((s) => d.has(s) && k.has(s)) },
    { label: `${FEATURE.KEYWORD}만`, ids: input.students.filter((s) => !d.has(s) && k.has(s)) },
    { label: '구독 안 함', ids: input.students.filter((s) => !d.has(s) && !k.has(s)) },
  ].filter((g) => g.ids.length > 0)
  const feats = run.record?.executions?.[version]?.expectedFeatures ?? obs.features
  const expected = expectedRecipients(input, feats)
  const got = new Map<string, string[]>()
  for (const x of obs.deliveries ?? []) got.set(x.studentId, [...(got.get(x.studentId) ?? []), x.channel])
  const sideClass = (ch: string) => `pip pip-${sideOf(run, ch) ?? 'none'}`

  return (
    <div className="recipients">
      <div className="rcp-groups">
        {groups.map((g) => {
          const bad = g.ids.filter((s) => (got.get(s)?.length ?? 0) !== (expected.has(s) ? 1 : 0))
          return (
            <section key={g.label} className={`rcp-group ${bad.length ? 'is-bad' : ''}`} style={{ flexGrow: Math.max(g.ids.length, 4) }}>
              <header>
                <strong>{g.label}</strong> <span className="dim">{g.ids.length}명</span>
                <div className={bad.length ? 'bad-text' : 'dim'}>{bad.length ? `${bad.length}명이 기대와 다름` : '기대대로'}</div>
              </header>
              <div className="rcp-grid">
                {g.ids.map((s) => {
                  const ch = got.get(s) ?? []
                  const exp = expected.has(s) ? 1 : 0
                  const wrong = ch.length !== exp
                  const text = `${s}: 기대 ${exp}회, 실제 ${ch.length}회${ch.length ? ` (${ch.map((c) => FEATURE[c] ?? c).join(', ')})` : ''}`
                  return (
                    <button key={s} className={`rcp ${wrong ? 'is-bad' : ''}`} title={text} aria-label={text} onClick={() => navigate(`/runs/${run.runId}/detail?v=${version}&s=${encodeURIComponent(s)}`)}>
                      <span className="rcp-id">{s}</span>
                      <span className="pips">{ch.length ? ch.map((c, i) => <i key={i} className={sideClass(c)} />) : <i className="pip pip-empty" />}</span>
                    </button>
                  )
                })}
              </div>
            </section>
          )
        })}
      </div>
      <div className="legend">
        {(['DEPARTMENT', 'KEYWORD'] as const).map((f) => (
          <span key={f}>
            <i className={sideClass(f)} /> {FEATURE[f]} 알림 1회
          </span>
        ))}
        <span>
          <i className="pip pip-empty" /> 받지 않음
        </span>
        <span>
          <i className="legend-bad" /> 기대와 다름
        </span>
      </div>
    </div>
  )
}
