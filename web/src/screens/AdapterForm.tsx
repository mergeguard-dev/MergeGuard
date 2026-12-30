import { useState } from 'react'
import { Badge, Fold } from '../components/ui'
import { Cell, Pairs, Section, loose, move, nameOf, plain, replaceAt, withField } from './adapterCells'
import { EnvironmentFold, LoginFold } from './AdapterSetup'
import {
  KIND_LABEL,
  addMissingInputs,
  addObserve,
  addStep,
  canObserve,
  hintsIn,
  oneAtATime,
  defaultExample,
  endpointsIn,
  featuresOf,
  fillBodies,
  fillable,
  inputsOf,
  missingInputs,
  needsProjectDir,
  observeOf,
  parseExample,
  projectDirOf,
  removeInput,
  setInput,
  setProjectDir,
  showExample,
  stepsOf,
  used,
  validName,
  type AdapterScanResult,
  type Doc,
  type InputKind,
} from '../model/adapterForm'

type Row = Record<string, unknown>
const isObj = (v: unknown): v is Row => typeof v === 'object' && v !== null && !Array.isArray(v)
const METHODS = ['POST', 'PUT', 'PATCH', 'DELETE', 'GET']
const pairsOf = (v: unknown): Record<string, string> => (isObj(v) ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k, typeof x === 'string' ? x : JSON.stringify(x)])) : {})

/**
 * 연결 파일을 양식으로 쓴다. 저장소에서 찾은 주소를 골라 넣으면 본문 칸, 입력 형식, 예시 입력이 함께 채워진다.
 * 양식이 다루지 않는 항목(실행 jar 경로, 초기화 주소 등)은 건드리지 않으므로 JSON으로 적어 둔 것이 그대로 남는다.
 */
export function AdapterForm({ doc, onDoc, scan }: { doc: Doc; onDoc: (d: Doc) => void; scan: AdapterScanResult | null }) {
  const steps = stepsOf(doc)
  const observe = observeOf(doc)
  const inputs = inputsOf(doc)
  const features = featuresOf(doc)
  const missing = missingInputs(doc)
  const arrays = inputs.filter((i) => i.kind === 'array').map((i) => i.name)
  const setSteps = (l: Row[]) => onDoc({ ...doc, steps: l })
  const setObserve = (l: Row[]) => onDoc({ ...doc, observe: l })
  const setFeatures = (l: Row[]) => {
    const d = { ...doc }
    if (l.length > 0) d.features = l
    else delete d.features
    onDoc(d)
  }
  const [newInput, setNewInput] = useState('')
  const [newKind, setNewKind] = useState<InputKind>('string')
  const dir = projectDirOf(doc)
  const dirs = scan?.projectDirs ?? []
  const pickDir = needsProjectDir(doc, scan)
  const found = scan && !pickDir ? endpointsIn(scan, dir) : []
  const everywhere = scan?.branches.length ?? 0
  const hints = pickDir ? null : hintsIn(scan, dir)

  return (
    <div className="adapter-form">
      {(dirs.length > 0 || dir !== null) && (
        <Section title="점검할 폴더" help="이 저장소에는 따로 빌드하는 프로젝트가 하위 폴더에 있습니다. 고른 폴더에서 빌드해 띄우고, 아래에는 그 폴더에서 찾은 주소만 나옵니다. 폴더를 바꿔도 이미 넣은 요청은 그대로 남습니다.">
          <div className="af-row">
            <label>
              <span>폴더</span>
              <select value={dir ?? ''} aria-label="점검할 폴더" onChange={(e) => onDoc(setProjectDir(doc, e.target.value || null))}>
                <option value="">{scan?.rootBuild === false ? '고르기' : '저장소 맨 위'}</option>
                {dir !== null && !dirs.includes(dir) && <option value={dir}>{dir}</option>}
                {dirs.map((x) => {
                  const n = scan!.endpoints.filter((e) => e.projectDir === x).length
                  return (
                    <option key={x} value={x}>
                      {x} (주소 {n}개)
                    </option>
                  )
                })}
              </select>
            </label>
          </div>
          {pickDir && (
            <p className="af-warn" role="status">
              저장소 맨 위에는 빌드 파일이 없습니다. 점검할 폴더를 먼저 고르세요.
            </p>
          )}
        </Section>
      )}
      {scan && !pickDir && found.length === 0 && (
        <p className="af-warn" role="status">
          {dir ? `${dir} 폴더` : '저장소'}의 소스에서 JSON API 주소를 찾지 못했습니다. <code>@RestController</code>의 <code>@GetMapping</code> 같은 표시를 글자로 찾기 때문에 다른 방식으로 적은 주소는 나오지 않습니다. 아래에서 직접 더하세요.
        </p>
      )}
      {found.length > 0 && (
        <Section title="저장소에서 찾은 주소" count={found.length} help={`브랜치 ${everywhere}개의 소스를 글자로 읽어 찾았습니다(실행하지 않습니다). 넣으면 아래 칸들이 함께 채워집니다. 만들기 요청(주소에 {이름}이 없는 것)은 취소나 확정처럼 이미 만든 것을 가리키는 요청보다 앞에 들어갑니다. 점검할 두 브랜치가 바꾼 기능을 거치는 요청부터 넣으세요.`}>
          {scan?.truncated && <p className="dim">브랜치가 많아 앞의 {everywhere}개만 읽었습니다.</p>}
          {fillable(doc, found) > 0 && (
            <p className="af-warn" role="status">
              본문이 비어 있는 요청 {fillable(doc, found)}개의 본문 필드를 소스에서 읽어 냈습니다.{' '}
              <button type="button" className="btn btn-sm" onClick={() => onDoc(fillBodies(doc, found))}>
                빈 본문 채우기
              </button>
            </p>
          )}
          <ul className="af-found">
            {found.map((e) => {
              const key = `${e.method} ${e.path}`
              const done = used(doc, e)
              return (
                <li key={key}>
                  <code>
                    <strong>{e.method}</strong> {e.path}
                  </code>
                  <span className="dim">
                    {e.branches.length >= everywhere ? '모든 브랜치' : `${e.branches.join(', ')}에만 있음`}
                    {e.body.length > 0 && `, 본문 ${e.body.map((f) => f.name).join(', ')}`}
                  </span>
                  {done ? (
                    <Badge tone="ok" size="sm">
                      넣음
                    </Badge>
                  ) : (
                    <span className="af-found-actions">
                      {canObserve(e) && (
                        <button type="button" className="btn btn-sm" aria-label={`${key} 읽을 표로 넣기`} onClick={() => onDoc(addObserve(doc, e))}>
                          읽을 표로 넣기
                        </button>
                      )}
                      {(!canObserve(e) || oneAtATime(e)) && (
                        <button type="button" className="btn btn-sm" aria-label={`${key} 요청으로 넣기`} onClick={() => onDoc(addStep(doc, e))}>
                          요청으로 넣기
                        </button>
                      )}
                    </span>
                  )}
                </li>
              )
            })}
          </ul>
        </Section>
      )}

      <EnvironmentFold doc={doc} onDoc={onDoc} hints={hints} />
      <LoginFold doc={doc} onDoc={onDoc} hints={hints} found={found} />

      <Section title="보낼 요청" count={steps.length} help={'네 버전에 똑같이, 위에서부터 차례로 보냅니다. 본문의 값에 "$이름"을 적으면 입력 값의 그 이름으로 바뀌고, 주소의 {이름}도 같습니다. 반복을 고르면 그 목록의 항목마다 한 번씩 보내고, 항목은 "$item"(또는 "$item.id")으로 씁니다.'}>
        {steps.map((s, i) => {
          const n = i + 1
          const set = (k: string, v: unknown) => setSteps(replaceAt(steps, i, withField(s, k, v)))
          const body = s.body
          const entries = isObj(body) ? Object.entries(body) : null
          const setBody = (l: [string, unknown][]) => setSteps(replaceAt(steps, i, { ...s, body: Object.fromEntries(l) }))
          return (
            <div className="af-card" key={i} role="group" aria-label={`요청 ${n}`}>
              <div className="af-row">
                <label>
                  <span>이름</span>
                  <Cell value={s.name} {...nameOf(steps.filter((_, j) => j !== i).map((x) => String(x.name)), '이름')} onCommit={(v) => set('name', v)} label={`요청 ${n} 이름`} />
                </label>
                <label>
                  <span>방식</span>
                  <select value={String(s.method ?? 'POST')} onChange={(e) => set('method', e.target.value)} aria-label={`요청 ${n} 방식`}>
                    {METHODS.map((m) => (
                      <option key={m}>{m}</option>
                    ))}
                  </select>
                </label>
                <label className="af-grow">
                  <span>주소</span>
                  <Cell value={s.path} {...plain} onCommit={(v) => set('path', v)} label={`요청 ${n} 주소`} placeholder="/api/orders" wide mono />
                </label>
                <span className="af-tools">
                  <button type="button" className="btn btn-sm" aria-label={`요청 ${n} 위로`} disabled={i === 0} onClick={() => setSteps(move(steps, i, -1))}>
                    위로
                  </button>
                  <button type="button" className="btn btn-sm" aria-label={`요청 ${n} 아래로`} disabled={i === steps.length - 1} onClick={() => setSteps(move(steps, i, 1))}>
                    아래로
                  </button>
                  <button type="button" className="btn btn-sm" aria-label={`요청 ${n} 빼기`} onClick={() => setSteps(replaceAt(steps, i, null))}>
                    빼기
                  </button>
                </span>
              </div>
              <div className="af-body">
                <span className="af-label">
                  본문
                  {entries?.length === 0 && ' (빈 묶음을 보냅니다. 칸을 더하거나, 본문이 없는 요청이면 없애세요)'}
                  {body === undefined && ' 없음'}
                </span>
                {entries === null && body !== undefined && (
                  <Cell value={body} show={(v) => JSON.stringify(v)} parse={(t) => parseExample('array', t)} onCommit={(v) => set('body', v)} label={`요청 ${n} 본문 (JSON)`} wide mono />
                )}
                {entries?.map(([k, v], j) => (
                  <div className="af-pair" key={j}>
                    <Cell
                      value={k}
                      {...nameOf(entries.filter((_, x) => x !== j).map(([name]) => name), '필드 이름')}
                      onCommit={(nk) => setBody(entries.map((e, x) => (x === j ? [String(nk), e[1]] : e)))}
                      label={`요청 ${n} 본문 ${j + 1} 이름`}
                      placeholder="필드"
                      mono
                    />
                    <Cell value={v} {...loose} onCommit={(nv) => setBody(entries.map((e, x) => (x === j ? [e[0], nv] : e)))} label={`요청 ${n} 본문 ${j + 1} 값`} placeholder="$입력이름 또는 값" mono />
                    <button type="button" className="btn btn-sm" aria-label={`요청 ${n} 본문 ${j + 1} 빼기`} onClick={() => setBody(entries.filter((_, x) => x !== j))}>
                      빼기
                    </button>
                  </div>
                ))}
                <span className="af-tools">
                  {(entries !== null || body === undefined) && (
                    <button
                      type="button"
                      className="btn btn-sm"
                      aria-label={`요청 ${n} 본문 칸 더하기`}
                      onClick={() => {
                        const l = entries ?? []
                        let k = 'field'
                        for (let x = 2; l.some(([name]) => name === k); x++) k = `field${x}`
                        setBody([...l, [k, `$${k}`]])
                      }}
                    >
                      본문 칸 더하기
                    </button>
                  )}
                  {body !== undefined && (
                    <button type="button" className="btn btn-sm" aria-label={`요청 ${n} 본문 없애기`} onClick={() => set('body', undefined)}>
                      본문 없애기
                    </button>
                  )}
                </span>
              </div>
              <div className="af-row">
                <label>
                  <span>반복</span>
                  <select value={typeof s.forEach === 'string' ? s.forEach : ''} onChange={(e) => set('forEach', e.target.value)} aria-label={`요청 ${n} 반복`}>
                    <option value="">한 번만</option>
                    {typeof s.forEach === 'string' && !arrays.includes(s.forEach.slice(1)) && <option value={s.forEach}>{s.forEach}</option>}
                    {arrays.map((a) => (
                      <option key={a} value={`$${a}`}>
                        {a}의 항목마다
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  <span>있는 버전</span>
                  <select value={typeof s.feature === 'string' ? s.feature : ''} onChange={(e) => set('feature', e.target.value)} aria-label={`요청 ${n} 있는 버전`}>
                    <option value="">모든 버전</option>
                    {typeof s.feature === 'string' && !features.some((f) => f.name === s.feature) && <option value={s.feature}>{s.feature}</option>}
                    {features.map((f) => (
                      <option key={String(f.name)} value={String(f.name)}>
                        {String(f.name)} 기능이 있는 버전만
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  <span>거절로 받아들일 응답</span>
                  <Cell
                    value={Array.isArray(s.accept) ? s.accept : []}
                    show={(v) => (Array.isArray(v) ? v.join(', ') : '')}
                    parse={(t) => {
                      const l = t.split(/[\s,]+/).filter(Boolean).map(Number)
                      return l.every((c) => Number.isInteger(c) && c >= 400 && c <= 499 && c !== 404) ? { ok: true, value: l } : { ok: false, hint: '404를 뺀 400번대 코드만. 예: 409' }
                    }}
                    onCommit={(v) => set('accept', (v as number[]).length > 0 ? v : undefined)}
                    label={`요청 ${n} 거절로 받아들일 응답`}
                    placeholder="예: 409"
                  />
                </label>
              </div>
              <Fold
                title="응답에서 꺼내 둘 값, 이 요청의 머리글"
                hint={isObj(s.save) || isObj(s.headers) ? '적어 둔 것이 있습니다' : '서버가 만든 번호나 로그인 토큰을 뒤 요청에 쓸 때'}
                open={isObj(s.save) || isObj(s.headers)}
              >
                <p className="dim">
                  꺼내 둘 값은 "이름"과 "응답의 필드"(예: <code>id</code>, <code>data.token</code>)를 적습니다. 뒤 요청의 주소에서는 <code>{'{saved.이름}'}</code>, 본문에서는 <code>$saved.이름</code>으로 씁니다. 반복하는 요청이면 항목마다 따로 둘 열쇠를 적고{' '}
                  <code>{'{saved.이름[item.id]}'}</code>처럼 씁니다.
                </p>
                <span className="af-label">꺼내 둘 값</span>
                <Pairs value={pairsOf(s.save)} onChange={(v) => set('save', Object.keys(v).length > 0 ? v : undefined)} label={`요청 ${n} 꺼내 둘 값`} keyPlaceholder="이름" valuePlaceholder="응답의 필드" addLabel="꺼내 둘 값 더하기" newKey="value" newValue="id" />
                {typeof s.forEach === 'string' && isObj(s.save) && (
                  <div className="af-row">
                    <label>
                      <span>항목마다 따로 둘 열쇠</span>
                      <Cell value={s.saveKey} {...plain} onCommit={(v) => set('saveKey', v)} label={`요청 ${n} 항목마다 따로 둘 열쇠`} placeholder="예: $item.id" mono />
                    </label>
                  </div>
                )}
                <span className="af-label">이 요청에만 붙일 머리글</span>
                <Pairs value={pairsOf(s.headers)} onChange={(v) => set('headers', Object.keys(v).length > 0 ? v : undefined)} label={`요청 ${n} 머리글`} keyPlaceholder="예: Authorization" valuePlaceholder="예: Bearer {saved.token}" addLabel="머리글 더하기" newKey="X-Header" newValue="value" />
              </Fold>
            </div>
          )
        })}
        <button type="button" className="btn btn-sm" onClick={() => setSteps([...steps, { name: `step${steps.length + 1}`, method: 'POST', path: '/api/', body: {} }])}>
          요청 직접 더하기
        </button>
      </Section>

      <Section
        title="결과로 읽을 표"
        count={observe.length}
        help="요청을 다 보낸 뒤 읽을 GET 주소입니다. 규칙은 이 표의 필드로 씁니다. 응답이 행의 목록이면 그대로 읽고, 묶음 안에 목록이 있으면 목록이 든 필드를 적습니다(예: content). 하나씩만 돌려주는 주소(/api/accounts/{accountId})는 주소의 {이름}을 입력 값으로 채우고 '응답이 하나'를 켭니다. 목록 입력의 항목마다 읽으려면 반복을 고르고 주소에 {item.id}처럼 씁니다. 그 값의 대상이 없는 버전(404)에서는 행 없이 넘어갑니다."
      >
        {observe.map((o, i) => {
          const n = i + 1
          const set = (k: string, v: unknown) => setObserve(replaceAt(observe, i, withField(o, k, v)))
          return (
            <div className="af-row" key={i} role="group" aria-label={`읽을 표 ${n}`}>
              <label>
                <span>표 이름</span>
                <Cell value={o.name} {...nameOf(observe.filter((_, j) => j !== i).map((x) => String(x.name)), '표 이름')} onCommit={(v) => set('name', v)} label={`읽을 표 ${n} 이름`} mono />
              </label>
              <label className="af-grow">
                <span>GET 주소</span>
                <Cell value={o.path} {...plain} onCommit={(v) => set('path', v)} label={`읽을 표 ${n} 주소`} placeholder="/api/orders" wide mono />
              </label>
              <label>
                <span>목록이 든 필드</span>
                <Cell value={o.rowsAt} {...plain} onCommit={(v) => set('rowsAt', v)} label={`읽을 표 ${n} 목록이 든 필드`} placeholder="없으면 비움" mono />
              </label>
              <label>
                <span>반복</span>
                <select value={typeof o.forEach === 'string' ? o.forEach : ''} onChange={(e) => set('forEach', e.target.value)} aria-label={`읽을 표 ${n} 반복`}>
                  <option value="">한 번만</option>
                  {typeof o.forEach === 'string' && !arrays.includes(o.forEach.slice(1)) && <option value={o.forEach}>{o.forEach}</option>}
                  {arrays.map((a) => (
                    <option key={a} value={`$${a}`}>
                      {a}의 항목마다
                    </option>
                  ))}
                </select>
              </label>
              <label className="af-check">
                <span>응답이 하나(객체)</span>
                <input type="checkbox" checked={o.single === true} onChange={(e) => set('single', e.target.checked ? true : undefined)} aria-label={`읽을 표 ${n} 응답이 하나`} />
              </label>
              <span className="af-tools">
                <button type="button" className="btn btn-sm" aria-label={`읽을 표 ${n} 빼기`} onClick={() => setObserve(replaceAt(observe, i, null))}>
                  빼기
                </button>
              </span>
            </div>
          )
        })}
        <button type="button" className="btn btn-sm" onClick={() => setObserve([...observe, { name: `table${observe.length + 1}`, path: '/api/' }])}>
          읽을 표 직접 더하기
        </button>
      </Section>

      <Section title="입력 값" count={inputs.length} help="점검할 때마다 바뀌는 값입니다. 종류와 예시 한 건을 적으면 입력 형식과 예시 입력은 자동으로 만들어집니다. 실제 데이터가 아니라 지어낸 값을 적으세요.">
        {missing.length > 0 && (
          <p className="af-warn" role="status">
            요청이 쓰는데 아직 없는 입력 값: <code>{missing.join(', ')}</code>{' '}
            <button type="button" className="btn btn-sm" onClick={() => onDoc(addMissingInputs(doc))}>
              빠진 입력 값 채우기
            </button>
          </p>
        )}
        {inputs.map((inp) => (
          <div className="af-row" key={inp.name} role="group" aria-label={`입력 값 ${inp.name}`}>
            <span className="af-name">
              <code>{inp.name}</code>
            </span>
            <label>
              <span>종류</span>
              <select
                value={inp.kind}
                aria-label={`입력 값 ${inp.name} 종류`}
                onChange={(e) => {
                  const kind = e.target.value as InputKind
                  const keep = parseExample(kind, showExample(inp.kind, inp.example))
                  onDoc(setInput(doc, inp.name, kind, keep.ok ? keep.value : defaultExample(inp.name, kind)))
                }}
              >
                {(Object.keys(KIND_LABEL) as InputKind[]).map((k) => (
                  <option key={k} value={k}>
                    {KIND_LABEL[k]}
                  </option>
                ))}
              </select>
            </label>
            <label className="af-grow">
              <span>예시 값</span>
              <Cell
                key={inp.kind}
                value={inp.example}
                show={(v) => showExample(inp.kind, v)}
                parse={(t) => parseExample(inp.kind, t)}
                onCommit={(v) => onDoc(setInput(doc, inp.name, inp.kind, v))}
                label={`입력 값 ${inp.name} 예시`}
                wide
                mono
              />
            </label>
            <span className="af-tools">
              <button type="button" className="btn btn-sm" aria-label={`입력 값 ${inp.name} 빼기`} onClick={() => onDoc(removeInput(doc, inp.name))}>
                빼기
              </button>
            </span>
          </div>
        ))}
        <div className="af-row">
          <label>
            <span>새 입력 이름</span>
            <input type="text" value={newInput} onChange={(e) => setNewInput(e.target.value)} aria-label="새 입력 이름" placeholder="예: price" spellCheck={false} />
          </label>
          <label>
            <span>종류</span>
            <select value={newKind} onChange={(e) => setNewKind(e.target.value as InputKind)} aria-label="새 입력 종류">
              {(Object.keys(KIND_LABEL) as InputKind[]).map((k) => (
                <option key={k} value={k}>
                  {KIND_LABEL[k]}
                </option>
              ))}
            </select>
          </label>
          <span className="af-tools">
            <button
              type="button"
              className="btn btn-sm"
              disabled={!validName(newInput.trim()) || inputs.some((x) => x.name === newInput.trim())}
              onClick={() => {
                onDoc(setInput(doc, newInput.trim(), newKind, defaultExample(newInput.trim(), newKind)))
                setNewInput('')
              }}
            >
              입력 값 더하기
            </button>
          </span>
          {newInput.trim() !== '' && !validName(newInput.trim()) && <small className="field-error">영문으로 시작하고 영문, 숫자, _만 씁니다(item, saved는 쓸 수 없음)</small>}
        </div>
      </Section>

      {typeof doc.featuresPath !== 'string' && (
        <Fold title={`기능 구분 ${features.length}개`} hint="일부 버전에만 있는 주소를 부를 때만 필요합니다" open={features.length > 0}>
          <p className="dim">
            한쪽 브랜치가 새로 더한 주소는 다른 버전에 없습니다. 그 기능에만 있는 소스 파일을 적어 두면 그 파일이 있는 버전에서만 그 요청을 보냅니다. 새 파일 없이 기존 파일에 더한 기능이면 그 기능에만 나오는 글자도 적습니다. 위의 찾은 주소에서
            넣으면 자동으로 채워집니다.
          </p>
          {features.map((f, i) => {
            const n = i + 1
            const set = (k: string, v: unknown) => {
              const next = withField(f, k, v)
              // 기능 이름을 바꾸면 그 기능을 가리키던 요청도 함께 바꾼다
              const renamed = k === 'name' && typeof f.name === 'string' ? steps.map((s) => (s.feature === f.name ? { ...s, feature: v } : s)) : steps
              const d = { ...doc, features: replaceAt(features, i, next) }
              onDoc(renamed === steps ? d : { ...d, steps: renamed })
            }
            return (
              <div className="af-row" key={i} role="group" aria-label={`기능 ${n}`}>
                <label>
                  <span>기능 이름</span>
                  <Cell value={f.name} {...nameOf(features.filter((_, j) => j !== i).map((x) => String(x.name)), '기능 이름')} onCommit={(v) => set('name', v)} label={`기능 ${n} 이름`} mono />
                </label>
                <label className="af-grow">
                  <span>그 기능에만 있는 파일</span>
                  <Cell value={f.whenFile} {...plain} onCommit={(v) => set('whenFile', v)} label={`기능 ${n} 파일`} placeholder="src/main/java/…/CancelController.java" wide mono />
                </label>
                <label>
                  <span>그 파일 안의 글자</span>
                  <Cell value={f.whenText} {...plain} onCommit={(v) => set('whenText', v)} label={`기능 ${n} 글자`} placeholder="없으면 비움" mono />
                </label>
                <span className="af-tools">
                  <button type="button" className="btn btn-sm" aria-label={`기능 ${n} 빼기`} onClick={() => setFeatures(replaceAt(features, i, null))}>
                    빼기
                  </button>
                </span>
              </div>
            )
          })}
          <button type="button" className="btn btn-sm" onClick={() => setFeatures([...features, { name: `FEATURE${features.length + 1}`, whenFile: 'src/main/java/' }])}>
            기능 직접 더하기
          </button>
        </Fold>
      )}
    </div>
  )
}
