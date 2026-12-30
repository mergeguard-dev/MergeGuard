// 연결 파일(adapter.json)을 양식으로 고치기 위한 계산. 화면 없이 시험할 수 있게 순수 함수로 둔다.
// 양식이 다루지 않는 항목(headers, env, services, save 등)은 건드리지 않고 그대로 둔다.

export type Doc = Record<string, unknown>
export type InputKind = 'integer' | 'number' | 'string' | 'boolean' | 'array' | 'object'
export interface FormInput {
  name: string
  kind: InputKind
  example: unknown
}
/** 서버가 저장소의 모든 브랜치에서 찾은 주소 (GET /api/projects/{id}/adapter/scan) */
export interface ScannedEndpoint {
  method: string
  path: string
  file: string
  branches: string[]
  body: { name: string; kind: string }[]
  feature: { whenFile: string; whenText: string | null } | null
  /** 이 주소가 있는 하위 프로젝트 폴더. 저장소 맨 위의 프로젝트면 null. 예전 서버에는 없다 */
  projectDir?: string | null
}
export interface AdapterScanResult {
  branches: string[]
  endpoints: ScannedEndpoint[]
  truncated: boolean
  /** 저장소 맨 위에서 빌드할 수 있는지. 예전 서버에는 없다 */
  rootBuild?: boolean
  /** 따로 빌드할 수 있는 하위 폴더 */
  projectDirs?: string[]
  /** 불러올 때 주소에 적혀 있던 하위 폴더 */
  projectDir?: string | null
}

export const KIND_LABEL: Record<InputKind, string> = { integer: '정수', number: '소수', string: '글자', boolean: '참/거짓', array: '목록', object: '묶음(JSON)' }
const NAME = /^[A-Za-z][A-Za-z0-9_]{0,39}$/
/** 입력 이름으로 쓸 수 없는 것: 반복 중인 항목과 앞 단계가 저장한 값을 가리키는 이름 */
const RESERVED = new Set(['item', 'saved'])

const isObj = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v)
const arr = (v: unknown): Record<string, unknown>[] => (Array.isArray(v) ? v.filter(isObj) : [])

export function emptyDoc(): Doc {
  return { schemaVersion: 1, steps: [], observe: [], inputSchema: { type: 'object' }, exampleInput: { caseId: 'example', domain: 'custom', values: {} } }
}

export const stepsOf = (doc: Doc) => arr(doc.steps)
export const observeOf = (doc: Doc) => arr(doc.observe)
export const featuresOf = (doc: Doc) => arr(doc.features)

export function validName(name: string): boolean {
  return NAME.test(name) && !RESERVED.has(name)
}

function valuesOf(doc: Doc): Record<string, unknown> {
  const ex = doc.exampleInput
  return isObj(ex) && isObj(ex.values) ? ex.values : {}
}
function propsOf(doc: Doc): Record<string, unknown> {
  const s = doc.inputSchema
  return isObj(s) && isObj(s.properties) ? s.properties : {}
}

function kindOfValue(v: unknown): InputKind {
  if (typeof v === 'number') return Number.isInteger(v) ? 'integer' : 'number'
  if (typeof v === 'boolean') return 'boolean'
  if (Array.isArray(v)) return 'array'
  if (isObj(v)) return 'object'
  return 'string'
}

/** 입력 값 목록: 입력 형식(inputSchema)과 예시 입력에 나오는 이름을 합친다 */
export function inputsOf(doc: Doc): FormInput[] {
  const props = propsOf(doc)
  const values = valuesOf(doc)
  const names = [...new Set([...Object.keys(props), ...Object.keys(values)])]
  return names.map((name) => {
    const t = isObj(props[name]) ? (props[name] as Record<string, unknown>).type : undefined
    const kind = typeof t === 'string' && t in KIND_LABEL ? (t as InputKind) : kindOfValue(values[name])
    return { name, kind, example: values[name] }
  })
}

export function defaultExample(name: string, kind: InputKind): unknown {
  switch (kind) {
    case 'integer':
      return 1
    case 'number':
      return 1.5
    case 'boolean':
      return true
    case 'array':
      return []
    case 'object':
      return {}
    default:
      return /id$/i.test(name) ? '1' : 'sample'
  }
}

/** 입력 값을 더하거나 바꾼다. 입력 형식과 예시 입력을 함께 맞춘다. 종류가 그대로면 이미 적어 둔 범위 같은 조건은 지키고, 바뀌면 새로 쓴다 */
export function setInput(doc: Doc, name: string, kind: InputKind, example: unknown): Doc {
  const schema = isObj(doc.inputSchema) ? doc.inputSchema : { type: 'object' }
  const props = { ...propsOf(doc) }
  const old = props[name]
  props[name] = isObj(old) && old.type === kind ? old : { type: kind }
  const names = Object.keys(props)
  const ex = isObj(doc.exampleInput) ? doc.exampleInput : { caseId: 'example', domain: 'custom' }
  return {
    ...doc,
    inputSchema: { ...schema, type: 'object', required: names, additionalProperties: false, properties: props },
    exampleInput: { caseId: 'example', domain: 'custom', ...ex, values: { ...valuesOf(doc), [name]: example } },
  }
}

export function removeInput(doc: Doc, name: string): Doc {
  const schema = isObj(doc.inputSchema) ? doc.inputSchema : { type: 'object' }
  const props = { ...propsOf(doc) }
  delete props[name]
  const values = { ...valuesOf(doc) }
  delete values[name]
  const ex = isObj(doc.exampleInput) ? doc.exampleInput : { caseId: 'example', domain: 'custom' }
  return { ...doc, inputSchema: { ...schema, required: Object.keys(props), properties: props }, exampleInput: { ...ex, values } }
}

function refsInValue(v: unknown, out: Set<string>) {
  if (typeof v === 'string') {
    const m = /^\$([A-Za-z][A-Za-z0-9_]*)/.exec(v)
    if (m && !RESERVED.has(m[1])) out.add(m[1])
  } else if (Array.isArray(v)) v.forEach((x) => refsInValue(x, out))
  else if (isObj(v)) Object.values(v).forEach((x) => refsInValue(x, out))
}

/** 요청들이 쓰는 입력 이름: 본문의 "$이름", 주소의 {이름}, 반복의 "$이름" */
export function refsOf(doc: Doc): string[] {
  const out = new Set<string>()
  for (const s of stepsOf(doc)) {
    refsInValue(s.body, out)
    refsInValue(s.forEach, out)
    if (typeof s.path === 'string') for (const m of s.path.matchAll(/\{([A-Za-z][A-Za-z0-9_]*)[^}]*\}/g)) if (!RESERVED.has(m[1])) out.add(m[1])
  }
  return [...out]
}

/** 요청이 쓰는데 아직 입력 값으로 정하지 않은 이름 */
export function missingInputs(doc: Doc): string[] {
  const have = new Set(inputsOf(doc).map((i) => i.name))
  return refsOf(doc).filter((n) => !have.has(n))
}

/** 반복(forEach)에 쓰이는 이름은 목록이어야 한다 */
function guessKind(doc: Doc, name: string): InputKind {
  return stepsOf(doc).some((s) => s.forEach === `$${name}`) ? 'array' : 'string'
}

/** 빠진 입력 값을 예시와 함께 채운다 */
export function addMissingInputs(doc: Doc): Doc {
  let d = doc
  for (const n of missingInputs(doc)) {
    const kind = guessKind(doc, n)
    d = setInput(d, n, kind, defaultExample(n, kind))
  }
  return d
}

function unique(base: string, used: Set<string>): string {
  let name = base
  for (let i = 2; used.has(name); i++) name = `${base}_${i}`
  return name
}
function lastWord(path: string): string {
  let word = 'root'
  for (const seg of path.split('/')) if (seg && !seg.startsWith('{')) word = seg
  const clean = word.replace(/[^A-Za-z0-9_]/g, '_').replace(/^[^A-Za-z]+/, '')
  return clean ? clean.slice(0, 28) : 'x'
}

/** 주소의 자리표시 이름은 달라도 같은 주소다({id}와 {orderId}) */
export const endpointKey = (e: { method?: unknown; path?: unknown }) => `${String(e.method)} ${String(e.path).replace(/\{[^}]*\}/g, '{}')}`

/**
 * id라는 이름은 주소마다 다른 것을 가리킨다(상품의 id, 주문의 id). 한 입력 값으로 묶이지 않게 주소의 자원 이름을 붙인다:
 * /api/products의 id와 /api/orders의 productId는 productId로 이어지고, /api/orders/{id}/cancel의 id는 orderId가 된다.
 */
export function idName(path: string): string {
  let word = ''
  for (const seg of path.split('/')) {
    if (seg.startsWith('{')) break
    if (seg) word = seg
  }
  const clean = word.replace(/[^A-Za-z0-9]/g, '')
  const one = clean.endsWith('ies') ? clean.slice(0, -3) + 'y' : clean.endsWith('s') && !clean.endsWith('ss') ? clean.slice(0, -1) : clean
  return /^[A-Za-z]/.test(one) ? `${one.charAt(0).toLowerCase()}${one.slice(1)}Id` : 'id'
}
const inputNameFor = (field: string, path: string) => (field === 'id' ? idName(path) : field)

export const projectDirOf = (doc: Doc) => (typeof doc.projectDir === 'string' && doc.projectDir !== '' ? doc.projectDir : null)

/** 점검할 폴더를 정한다. null은 저장소 맨 위 */
export function setProjectDir(doc: Doc, dir: string | null): Doc {
  const { projectDir: _old, schemaVersion, ...rest } = doc
  return { schemaVersion, ...(dir ? { projectDir: dir } : {}), ...rest }
}

/** 맨 위에서 빌드할 수 없어 하위 폴더를 골라야 하는데 아직 고르지 않았다 */
export const needsProjectDir = (doc: Doc, scan: AdapterScanResult | null) => !!scan && scan.rootBuild === false && (scan.projectDirs?.length ?? 0) > 0 && projectDirOf(doc) === null

/** 묻지 않아도 되는 폴더: 불러올 때 주소에 적은 것, 아니면 하나뿐인 것(주소를 찾은 폴더가 하나뿐일 때도) */
export function obviousProjectDir(scan: AdapterScanResult): string | null {
  if (scan.projectDir) return scan.projectDir
  if (scan.rootBuild !== false) return null
  const dirs = scan.projectDirs ?? []
  const withApi = dirs.filter((d) => scan.endpoints.some((e) => e.projectDir === d))
  return dirs.length === 1 ? dirs[0] : withApi.length === 1 ? withApi[0] : null
}

/** 고른 폴더의 프로젝트에 있는 주소만. 다른 폴더는 따로 빌드하는 다른 앱이다 */
export function endpointsIn(scan: AdapterScanResult, dir: string | null): ScannedEndpoint[] {
  if (dir === null || (scan.projectDirs ?? []).includes(dir)) return scan.endpoints.filter((e) => (e.projectDir ?? null) === dir)
  return scan.endpoints.filter((e) => e.file.startsWith(`${dir}/`))
}

/** 이미 연결 파일에 들어 있는 주소인지(요청 또는 읽을 표) */
export function used(doc: Doc, e: ScannedEndpoint): boolean {
  return stepsOf(doc).some((s) => endpointKey(s) === endpointKey(e)) || (e.method === 'GET' && observeOf(doc).some((o) => o.path === e.path))
}

/** 결과를 읽을 표로 쓸 수 있는 주소: 자리표시 없는 GET */
export const canObserve = (e: ScannedEndpoint) => e.method === 'GET' && !e.path.includes('{')

/** 본문의 필드를 같은 이름의 입력 값에 잇는다. 입력이 없으면 예시와 함께 만든다 */
function wiring(doc: Doc) {
  let d = doc
  const have = new Map(inputsOf(doc).map((i) => [i.name, i.kind]))
  const wire = (field: string, kind: InputKind): string => {
    // 같은 이름의 입력이 이미 있고 종류가 같으면 함께 쓴다. 다르면 겹치지 않는 이름을 새로 만든다
    let name = validName(field) ? field : 'value'
    if (have.has(name) && have.get(name) !== kind) name = unique(name, new Set(have.keys()))
    if (!have.has(name)) {
      d = setInput(d, name, kind, defaultExample(name, kind))
      have.set(name, kind)
    }
    return name
  }
  return { wire, has: (n: string) => have.has(n), doc: () => d }
}
function bodyOf(e: ScannedEndpoint, wire: (field: string, kind: InputKind) => string): Record<string, unknown> {
  const body: Record<string, unknown> = {}
  for (const f of e.body) body[f.name] = '$' + wire(inputNameFor(f.name, e.path), f.kind in KIND_LABEL ? (f.kind as InputKind) : 'string')
  return body
}
/** 주소의 {이름}을 입력 값에 잇고, 이은 이름으로 바꾼 주소를 돌려준다. 이미 입력 값을 가리키는 자리표시는 그대로 둔다 */
function wirePath(path: string, w: ReturnType<typeof wiring>): string {
  return path.replace(/\{([A-Za-z][A-Za-z0-9_]*)\}/g, (all, name: string) => {
    if (RESERVED.has(name) || w.has(name)) return all
    return `{${w.wire(inputNameFor(name, path), 'string')}}`
  })
}

const emptyBody = (b: unknown) => b === undefined || (isObj(b) && Object.keys(b).length === 0)

/** 본문이 비어 있는데, 찾은 주소에서 본문 필드를 읽어 낸 요청 수. 자동 뼈대의 요청이 이렇다 */
export function fillable(doc: Doc, found: ScannedEndpoint[]): number {
  return stepsOf(doc).filter((s) => emptyBody(s.body) && found.some((e) => endpointKey(e) === endpointKey(s) && e.body.length > 0)).length
}

/** 비어 있는 본문을 찾은 필드로 채우고, 주소의 {이름}과 함께 입력 값으로 잇는다. 이미 적어 둔 본문은 건드리지 않는다 */
export function fillBodies(doc: Doc, found: ScannedEndpoint[]): Doc {
  const w = wiring(doc)
  const steps = stepsOf(doc).map((s) => {
    const e = found.find((x) => endpointKey(x) === endpointKey(s) && x.body.length > 0)
    if (!e || !emptyBody(s.body)) return s
    return { ...s, path: wirePath(String(s.path), w), body: bodyOf(e, w.wire) }
  })
  return { ...w.doc(), steps }
}

/**
 * 찾은 주소를 보낼 요청으로 넣는다. 본문 칸은 요청 타입의 필드로, 주소의 {이름}과 본문의 값은 입력 값으로 이어 주고 예시도 채운다.
 * 일부 브랜치에만 있는 주소면 그 버전에서만 보내도록 기능 구분을 함께 넣는다.
 * 주소에 {이름}이 없는 요청(만들기)은 {이름}이 있는 요청(취소, 확정처럼 이미 만든 것을 가리키는 요청)보다 앞에 넣는다.
 * 찾은 순서대로 넣으면 "주문 취소"가 "주문 만들기"보다 먼저 가서 첫 연결 시험이 실패하기 때문이다.
 */
export function addStep(doc: Doc, e: ScannedEndpoint): Doc {
  const steps = stepsOf(doc)
  const names = new Set(steps.map((s) => String(s.name)))
  const step: Record<string, unknown> = { name: unique(`${e.method.toLowerCase()}_${lastWord(e.path)}`, names), method: e.method, path: e.path }
  const w = wiring(doc)
  const wire = w.wire
  step.path = wirePath(e.path, w)
  if (e.body.length > 0) {
    step.body = bodyOf(e, wire)
  } else if (e.method !== 'GET' && e.method !== 'DELETE') {
    step.body = {}
  }
  const d = w.doc()
  let features = featuresOf(d)
  if (e.feature && typeof d.featuresPath !== 'string') {
    const same = features.find((f) => f.whenFile === e.feature!.whenFile && (f.whenText ?? null) === e.feature!.whenText)
    if (same) step.feature = same.name
    else {
      const fname = unique(lastWord(e.path).toUpperCase(), new Set(features.map((f) => String(f.name))))
      features = [...features, { name: fname, whenFile: e.feature.whenFile, ...(e.feature.whenText ? { whenText: e.feature.whenText } : {}) }]
      step.feature = fname
    }
  }
  return { ...d, steps: insertInOrder(steps, step), ...(features.length > 0 ? { features } : {}) }
}

/** 이미 만든 것을 가리키는 요청인지: 주소에 {이름}이 있다 */
const pointsAtExisting = (s: { path?: unknown }) => /\{[^}]+\}/.test(String(s.path))

/** 만들기 요청인지: 주소에 {이름}이 없고 읽기가 아니다 */
const creates = (s: { path?: unknown; method?: unknown }) => !pointsAtExisting(s) && s.method !== 'GET'

/** 이 만들기 요청이 본문에서 받는 다른 것의 id(주문의 productId). 자기가 만드는 것의 id는 뺀다 */
function needsIds(s: { path?: unknown; body?: unknown }): string[] {
  const refs = new Set<string>()
  refsInValue(s.body, refs)
  return [...refs].filter((n) => /id$/i.test(n) && n !== idName(String(s.path)))
}

/**
 * 만들기 요청은 첫 "가리키는 요청" 앞에, 그 밖의 요청은 맨 끝에 넣는다. 이미 있는 요청들의 순서는 바꾸지 않는다.
 * 만들기끼리는 다른 것의 id를 받는 요청이 그것을 만드는 요청 뒤에 오게 한다. 찾은 순서대로 두면 "주문 만들기"가
 * "상품 만들기"보다 앞에 가서 첫 연결 시험이 "없는 상품"으로 실패한다. 서로를 가리켜 순서를 정할 수 없으면 앞의 규칙만 따른다.
 */
function insertInOrder<T extends { path?: unknown; method?: unknown; body?: unknown }>(steps: T[], step: T): T[] {
  let at = pointsAtExisting(step) || step.method === 'GET' ? -1 : steps.findIndex(pointsAtExisting)
  if (creates(step)) {
    const mine = idName(String(step.path))
    const needs = needsIds(step)
    let after = 0
    let before = steps.length
    steps.forEach((s, i) => {
      if (!creates(s)) return
      if (needs.includes(idName(String(s.path)))) after = Math.max(after, i + 1)
      if (needsIds(s).includes(mine)) before = Math.min(before, i)
    })
    if (after <= before) at = Math.max(after, Math.min(at < 0 ? steps.length : at, before))
  }
  return at < 0 ? [...steps, step] : [...steps.slice(0, at), step, ...steps.slice(at)]
}

export function addObserve(doc: Doc, e: ScannedEndpoint): Doc {
  const observe = observeOf(doc)
  return { ...doc, observe: [...observe, { name: unique(lastWord(e.path), new Set(observe.map((o) => String(o.name)))), path: e.path }] }
}

/** 저장하기 전에 화면에서 바로 알려 줄 수 있는 빠진 것. 형식 검사는 서버가 다시 한다 */
export function problems(doc: Doc): string[] {
  const out: string[] = []
  const steps = stepsOf(doc)
  if (steps.length === 0) out.push('보낼 요청이 하나 이상 있어야 합니다.')
  if (observeOf(doc).length === 0) out.push('결과로 읽을 표가 하나 이상 있어야 합니다.')
  const missing = missingInputs(doc)
  if (missing.length > 0) out.push(`요청이 쓰는 입력 값이 아직 없습니다: ${missing.join(', ')}`)
  const featureNames = new Set(featuresOf(doc).map((f) => String(f.name)))
  for (const s of steps) if (typeof s.feature === 'string' && typeof doc.featuresPath !== 'string' && !featureNames.has(s.feature)) out.push(`요청 ${String(s.name)}의 기능 ${s.feature}이(가) 기능 구분에 없습니다.`)
  if (steps.length > 0 && inputsOf(doc).length === 0 && steps.every((s) => !isObj(s.body) || Object.keys(s.body).length === 0)) out.push('요청 본문이나 입력 값을 하나 이상 채워야 합니다(지금은 내용 없는 뼈대와 같습니다).')
  return out
}

/** 글상자에 적은 값을 JSON 값으로: "$이름"은 입력 참조, 숫자·true·따옴표 글자·{…}·[…]는 그대로, 나머지는 글자 */
export function parseLoose(text: string): unknown {
  const t = text.trim()
  if (t === '' || t.startsWith('$')) return t
  try {
    return JSON.parse(t)
  } catch {
    return t
  }
}
/** parseLoose의 반대. 글자가 숫자처럼 보이면 따옴표를 붙여 숫자와 구분한다 */
export function showLoose(v: unknown): string {
  if (v === undefined) return ''
  if (typeof v !== 'string') return JSON.stringify(v)
  if (v === '' || v.startsWith('$')) return v
  try {
    JSON.parse(v)
    return JSON.stringify(v)
  } catch {
    return v
  }
}

/** 종류에 맞는 예시 값으로. 맞지 않으면 이유 */
export function parseExample(kind: InputKind, text: string): { ok: true; value: unknown } | { ok: false; hint: string } {
  const t = text.trim()
  if (kind === 'string') return { ok: true, value: text }
  if (kind === 'integer' || kind === 'number') {
    const n = Number(t)
    if (t === '' || !Number.isFinite(n) || (kind === 'integer' && !Number.isInteger(n))) return { ok: false, hint: kind === 'integer' ? '정수를 적습니다' : '숫자를 적습니다' }
    return { ok: true, value: n }
  }
  if (kind === 'boolean') return t === 'true' || t === 'false' ? { ok: true, value: t === 'true' } : { ok: false, hint: 'true 또는 false' }
  try {
    const v: unknown = JSON.parse(t)
    if (kind === 'array' ? Array.isArray(v) : isObj(v)) return { ok: true, value: v }
  } catch {
    // 아래에서 알린다
  }
  return { ok: false, hint: kind === 'array' ? '[1, 2]나 [{"id": "a"}]처럼 대괄호로 적습니다' : '{"id": "a"}처럼 중괄호로 적습니다' }
}
export function showExample(kind: InputKind, v: unknown): string {
  if (v === undefined) return ''
  return kind === 'string' && typeof v === 'string' ? v : JSON.stringify(v)
}
