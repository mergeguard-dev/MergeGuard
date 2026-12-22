import type { Finding, Observation, RunDetail, VersionName } from '../api/types'
import { Badge, Empty, Loading, Mono, Panel } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { actualValue, showValue, stepsOf, tablesOf, type Tables } from '../model/custom'
import { columnsOf } from '../model/run'

/** 승인한 규칙의 문장. 규칙을 읽지 못하면 규칙 이름을 쓴다 */
function useRuleText(run: RunDetail): (id: string) => string {
  const api = useApi()
  const [rules] = useAsync(() => (run.projectId ? api.getRules(run.projectId).catch(() => null) : Promise.resolve(null)), [api, run.projectId])
  const list = rules.state === 'ready' ? (rules.data?.rules ?? []) : []
  return (id) => list.find((r) => r.id === id)?.requirement ?? id
}

function findingsIn(run: RunDetail, v: VersionName): Finding[] {
  if (v !== 'FIXED') return run.violations.filter((f) => f.violatedIn.includes(v))
  return [...run.violations.filter((f) => f.resolvedInFixed === false), ...(run.record?.verdict?.fixedOnlyViolations ?? [])]
}

export function CustomImpact({ run, version }: { run: RunDetail; version: VersionName }) {
  const api = useApi()
  const [obs] = useAsync(() => api.getObservation(run.runId, version), [api, run.runId, version])
  return (
    <div className="custom-impact">
      <CustomFindings run={run} version={version} />
      <div className="booking-impact">
        <div>
          <h3>마지막에 저장된 값</h3>
          {obs.state === 'loading' && <Loading what="저장된 값을 불러오는 중" />}
          {obs.state !== 'loading' && <DataTables tables={obs.state === 'ready' ? tablesOf(obs.data?.tables) : {}} findings={findingsIn(run, version)} />}
        </div>
        <div>
          <h3>보낸 요청과 응답</h3>
          <ol className="responses">
            {Object.entries(stepsOf(run, version)).map(([name, r]) => (
              <li key={name}>
                <span className="resp-req">{name}</span>
                <ResponseCode r={r} />
              </li>
            ))}
          </ol>
        </div>
      </div>
    </div>
  )
}

function CustomFindings({ run, version }: { run: RunDetail; version: VersionName }) {
  const text = useRuleText(run)
  const list = findingsIn(run, version)
  if (list.length === 0 && run.outcome === 'INCONCLUSIVE') {
    // 판정하지 못한 실행에서 "모두 지켰습니다"라고 하면 위의 "판단 보류"와 어긋난다
    return run.record?.checks?.[version]?.passed === true ? (
      <Badge tone="muted">이 버전만 보면 위반이 없습니다. 다른 버전을 비교하지 못해 전체 판정은 보류입니다</Badge>
    ) : (
      <Badge tone="warn">판정 못 함: 이 버전에는 규칙을 적용하지 못했습니다</Badge>
    )
  }
  if (list.length === 0) return <Badge tone="ok">이 버전은 승인한 규칙을 모두 지켰습니다</Badge>
  return (
    <ul className="interactions">
      {list.map((f) => (
        <li key={`${f.rule}-${f.subjectId}`}>
          <h3>{text(f.rule)}</h3>
          <p>
            <Mono>{f.subjectId}</Mono> <Badge tone="bad">실제 {f.actual}</Badge> <span className="dim">기대 {f.expected}</span>
          </p>
        </li>
      ))}
    </ul>
  )
}

/** 응답 코드는 규칙 판정이 아니므로 성공·실패 색을 칠하지 않는다 */
function ResponseCode({ r }: { r: string }) {
  return r === 'SKIPPED' ? <span className="dim">이 버전에 없는 기능</span> : <span className="num">HTTP {r}</span>
}

export function DataTables({ tables, findings = [] }: { tables: Tables; findings?: Finding[] }) {
  const names = Object.keys(tables)
  if (names.length === 0) return <Empty title="표로 보여 줄 값이 없습니다" />
  return (
    <>
      {names.map((name) => {
        const rows = tables[name]
        const cols = [...new Set(rows.flatMap((r) => Object.keys(r)))]
        return (
          <div key={name} className="table-wrap">
            <h4>
              <Mono>{name}</Mono> {rows.length}행
            </h4>
            <table className="table">
              <thead>
                <tr>
                  {cols.map((c) => (
                    <th key={c}>
                      <Mono>{c}</Mono>
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.map((r, i) => {
                  const mine = findings.filter((f) => f.subjectId === String(r.id)).map(actualValue)
                  return (
                    <tr key={i} className={mine.length ? 'row-bad' : ''}>
                      {cols.map((c) => {
                        const bad = mine.some((m) => m?.field === c && m.value === showValue(r[c]))
                        return <td key={c}>{bad ? <Badge tone="bad">{showValue(r[c])}</Badge> : <span className="num">{showValue(r[c])}</span>}</td>
                      })}
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )
      })}
    </>
  )
}

export function CustomVersionDetail({ run, version, obs }: { run: RunDetail; version: VersionName; obs: Observation }) {
  return (
    <>
      <div className={`first-violation ${findingsIn(run, version).length ? '' : 'fv-ok'}`}>
        <CustomFindings run={run} version={version} />
      </div>
      <Panel title="버전별 요청과 응답">
        <StepMatrix run={run} />
      </Panel>
      <Panel title={`${version}에 마지막으로 저장된 값`}>
        <DataTables tables={tablesOf(obs.tables)} findings={findingsIn(run, version)} />
      </Panel>
    </>
  )
}

function StepMatrix({ run }: { run: RunDetail }) {
  const cols = columnsOf(run)
  const steps = [...new Set(cols.flatMap((v) => Object.keys(stepsOf(run, v))))]
  return (
    <div className="table-wrap">
      <table className="table">
        <thead>
          <tr>
            <th>요청</th>
            {cols.map((v) => (
              <th key={v}>{v}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {steps.map((s) => (
            <tr key={s}>
              <td>{s}</td>
              {cols.map((v) => (
                <td key={v}>{stepsOf(run, v)[s] ? <ResponseCode r={stepsOf(run, v)[s]} /> : <span className="dim">기록 없음</span>}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
