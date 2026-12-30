// 연결 파일(adapter.json)을 양식으로 고치기 위한 계산. 화면 없이 시험할 수 있게 순수 함수로 둔다.
// 양식이 다루지 않는 항목(artifact, resetPath 등)은 건드리지 않고 그대로 둔다.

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
  /** 앱을 띄우는 데 필요해 보이는 것. 프로젝트 폴더마다 하나. 예전 서버에는 없다 */
  hints?: ScanHints[]
}
/** 빌드 파일과 설정 파일에서 읽어 낸 단서 */
export interface ScanHints {
  projectDir: string | null
  /** 드라이버가 적힌 DB: postgres, mysql, mariadb, mongodb, redis */
  databases: string[]
  /** 메모리 DB 드라이버도 있어 DB 없이 뜰 수도 있다 */
  embedded: boolean
  /** Spring Security를 쓴다 */
  security: boolean
  /** 설정 파일이 ${이름}으로 읽는 환경 변수. fallback이 null이면 기본값이 없다 */
  env: { name: string; fallback: string | null; file: string }[]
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

/** 요청과 읽을 표가 쓰는 입력 이름: 본문의 "$이름", 주소의 {이름}, 반복의 "$이름" */
export function refsOf(doc: Doc): string[] {
  const out = new Set<string>()
  for (const s of [...stepsOf(doc), ...observeOf(doc)]) {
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
  return [...stepsOf(doc), ...observeOf(doc)].some((s) => s.forEach === `$${name}`) ? 'array' : 'string'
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
  return stepsOf(doc).some((s) => endpointKey(s) === endpointKey(e)) || (e.method === 'GET' && observeOf(doc).some((o) => endpointKey({ method: 'GET', path: o.path }) === endpointKey(e)))
}

/** 결과를 읽을 표로 쓸 수 있는 주소: GET. 주소에 {이름}이 있으면 입력 값으로 채워 하나씩 읽는다 */
export const canObserve = (e: ScannedEndpoint) => e.method === 'GET'
/** 하나씩만 돌려주는 주소로 보이는지: 주소에 {이름}이 있다 */
export const oneAtATime = (e: { path?: unknown }) => /\{[^}]+\}/.test(String(e.path))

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

/**
 * 찾은 GET 주소를 읽을 표로 넣는다. 주소에 {이름}이 있으면(/api/accounts/{id}) 입력 값에 이어 그 값의 것 하나를 읽고,
 * 응답이 객체 하나라고 보고 한 행으로 읽게 한다. 목록 입력의 항목마다 읽으려면 양식에서 반복을 고른다.
 */
export function addObserve(doc: Doc, e: ScannedEndpoint): Doc {
  const w = wiring(doc)
  const path = wirePath(e.path, w)
  const d = w.doc()
  const observe = observeOf(d)
  const name = unique(lastWord(e.path), new Set(observe.map((o) => String(o.name))))
  return { ...d, observe: [...observe, oneAtATime(e) ? { name, path, single: true } : { name, path }] }
}

const strings = (v: unknown): Record<string, string> => (isObj(v) ? Object.fromEntries(Object.entries(v).filter((x): x is [string, string] => typeof x[1] === 'string')) : {})
export const headersOf = (doc: Doc) => strings(doc.headers)
export const envOf = (doc: Doc) => strings(doc.env)
export const servicesOf = (doc: Doc) => arr(doc.services)

/** 맨 위 항목 하나를 바꾼다. 비었으면 뺀다 */
export function setTop(doc: Doc, key: string, value: unknown): Doc {
  const d = { ...doc }
  const empty = value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0) || (isObj(value) && Object.keys(value).length === 0)
  if (empty) delete d[key]
  else d[key] = value
  return d
}

/** 로그인 주소로 보이는 요청: 주소에 login, signin, auth, token, session이 들어간 POST */
export const looksLikeLogin = (e: { method?: unknown; path?: unknown }) => e.method === 'POST' && /log-?in|sign-?in|auth|token|session/i.test(String(e.path)) && !/log-?out|sign-?out|refresh/i.test(String(e.path))

export interface LoginState {
  /** 로그인 요청이 몇 번째 요청인지 */
  step: number
  /** 토큰을 저장한 이름. 쿠키로 로그인하면 null */
  saved: string | null
  /** 토큰이 든 응답 필드 */
  tokenAt: string | null
  /** 토큰을 붙이는 머리글 이름과 값 */
  header: string | null
  value: string | null
}

/** 연결 파일에 적힌 로그인: 저장한 값을 모든 요청의 머리글에 쓰는 요청, 없으면 로그인 주소로 보이는 요청(쿠키) */
export function loginOf(doc: Doc): LoginState | null {
  const steps = stepsOf(doc)
  for (const [header, value] of Object.entries(headersOf(doc))) {
    const m = /\{saved\.([A-Za-z][A-Za-z0-9_]*)\}/.exec(value)
    if (!m) continue
    const step = steps.findIndex((s) => isObj(s.save) && typeof s.save[m[1]] === 'string')
    if (step >= 0) return { step, saved: m[1], tokenAt: String((steps[step].save as Record<string, unknown>)[m[1]]), header, value }
  }
  const step = steps.findIndex((s) => looksLikeLogin(s) && !isObj(s.save))
  return step >= 0 ? { step, saved: null, tokenAt: null, header: null, value: null } : null
}

const loginExample = (field: string): string => (/pass|pwd|secret/i.test(field) ? 'test-only-password' : /mail/i.test(field) ? 'tester@example.invalid' : 'tester')

/**
 * 로그인 요청을 맨 앞에 넣는다. 계정은 입력 값이 아니라 그대로 적는 시험용 값이다.
 * kind가 token이면 응답의 토큰을 꺼내 모든 요청의 Authorization 머리글에 붙이고, cookie면 요청만 넣는다(쿠키는 실행기가 이어 보낸다).
 */
export function addLogin(doc: Doc, e: { method: string; path: string; body: { name: string }[] } | null, kind: 'token' | 'cookie'): Doc {
  const steps = stepsOf(doc)
  const fields = e && e.body.length > 0 ? e.body.map((f) => f.name) : ['username', 'password']
  const step: Record<string, unknown> = {
    name: unique('login', new Set(steps.map((s) => String(s.name)))),
    method: e?.method ?? 'POST',
    path: e?.path ?? '/api/auth/login',
    body: Object.fromEntries(fields.map((f) => [f, loginExample(f)])),
  }
  if (kind === 'cookie') return { ...doc, steps: [step, ...steps] }
  const name = unique('token', new Set(steps.flatMap((s) => (isObj(s.save) ? Object.keys(s.save) : []))))
  step.save = { [name]: 'token' }
  return { ...doc, steps: [step, ...steps], headers: { ...headersOf(doc), Authorization: `Bearer {saved.${name}}` } }
}

/** 토큰이 든 응답 필드를 바꾼다 */
export function setTokenAt(doc: Doc, login: LoginState, field: string): Doc {
  if (login.saved === null) return doc
  const steps = stepsOf(doc)
  const s = steps[login.step]
  return { ...doc, steps: steps.map((x, i) => (i === login.step ? { ...s, save: { ...(isObj(s.save) ? s.save : {}), [login.saved!]: field } } : x)) }
}

/** 토큰을 붙이는 머리글의 이름이나 값을 바꾼다. 값에는 {saved.이름}이 들어 있어야 로그인으로 알아본다 */
export function setLoginHeader(doc: Doc, login: LoginState, header: string, value: string): Doc {
  if (login.header === null) return doc
  const out: Record<string, string> = {}
  for (const [k, v] of Object.entries(headersOf(doc))) out[k === login.header ? header : k] = k === login.header ? value : v
  return { ...doc, headers: out }
}

export interface DbPreset {
  kind: string
  label: string
  service: { name: string; image: string; port: number; env?: Record<string, string> }
  /** 앱에 줄 환경 변수. Spring Boot가 읽는 이름이다 */
  env: Record<string, string>
}
const DB_PASSWORD = 'test-only-password'
/** 자주 쓰는 DB를 앱 옆에 띄우는 묶음. 값은 모두 시험용이고 컨테이너 밖에서는 닿지 않는다 */
export const DB_PRESETS: DbPreset[] = [
  {
    kind: 'postgres',
    label: 'PostgreSQL',
    service: { name: 'db', image: 'postgres:16-alpine', port: 5432, env: { POSTGRES_DB: 'app', POSTGRES_USER: 'app', POSTGRES_PASSWORD: DB_PASSWORD } },
    env: { SPRING_DATASOURCE_URL: 'jdbc:postgresql://db:5432/app', SPRING_DATASOURCE_USERNAME: 'app', SPRING_DATASOURCE_PASSWORD: DB_PASSWORD },
  },
  {
    kind: 'mysql',
    label: 'MySQL',
    service: { name: 'db', image: 'mysql:8.0', port: 3306, env: { MYSQL_DATABASE: 'app', MYSQL_USER: 'app', MYSQL_PASSWORD: DB_PASSWORD, MYSQL_ROOT_PASSWORD: DB_PASSWORD } },
    env: { SPRING_DATASOURCE_URL: 'jdbc:mysql://db:3306/app?useSSL=false&allowPublicKeyRetrieval=true', SPRING_DATASOURCE_USERNAME: 'app', SPRING_DATASOURCE_PASSWORD: DB_PASSWORD },
  },
  {
    kind: 'mariadb',
    label: 'MariaDB',
    service: { name: 'db', image: 'mariadb:11', port: 3306, env: { MARIADB_DATABASE: 'app', MARIADB_USER: 'app', MARIADB_PASSWORD: DB_PASSWORD, MARIADB_ROOT_PASSWORD: DB_PASSWORD } },
    env: { SPRING_DATASOURCE_URL: 'jdbc:mariadb://db:3306/app', SPRING_DATASOURCE_USERNAME: 'app', SPRING_DATASOURCE_PASSWORD: DB_PASSWORD },
  },
  {
    kind: 'mongodb',
    label: 'MongoDB',
    service: { name: 'mongo', image: 'mongo:7', port: 27017 },
    env: { SPRING_DATA_MONGODB_URI: 'mongodb://mongo:27017/app', SPRING_MONGODB_URI: 'mongodb://mongo:27017/app' },
  },
  {
    kind: 'redis',
    label: 'Redis',
    service: { name: 'redis', image: 'redis:7-alpine', port: 6379 },
    env: { SPRING_DATA_REDIS_HOST: 'redis', SPRING_DATA_REDIS_PORT: '6379' },
  },
]
export const MAX_SERVICES = 3

/** DB 묶음을 넣는다: 함께 띄울 서비스 하나와, 앱이 그 DB에 붙을 환경 변수. 이미 적어 둔 환경 변수는 바꾸지 않는다 */
export function addDb(doc: Doc, preset: DbPreset): Doc {
  const services = servicesOf(doc)
  const name = unique(preset.service.name, new Set(services.map((x) => String(x.name))))
  // 이름이 바뀌면(db가 이미 있어 db_2) 주소의 호스트도 맞춘다. 서비스 이름에는 _를 쓸 수 없어 -로 바꾼다
  const host = name.replace(/_/g, '-')
  const env = Object.fromEntries(Object.entries(preset.env).map(([k, v]) => [k, host === preset.service.name ? v : v.replace(`//${preset.service.name}:`, `//${host}:`).replace(new RegExp(`^${preset.service.name}$`), host)]))
  return { ...doc, services: [...services, { ...preset.service, name: host }], env: { ...env, ...envOf(doc) } }
}

/** 고른 폴더의 프로젝트에서 읽어 낸 단서 */
export function hintsIn(scan: AdapterScanResult | null, dir: string | null): ScanHints | null {
  return scan?.hints?.find((h) => (h.projectDir ?? null) === dir) ?? null
}

/** 단서에 있는 DB 가운데 아직 함께 띄우지 않는 것 */
export function suggestedDbs(doc: Doc, hints: ScanHints | null): DbPreset[] {
  if (!hints) return []
  const images = servicesOf(doc).map((s) => String(s.image))
  return DB_PRESETS.filter((p) => hints.databases.includes(p.kind) && !images.some((i) => i.includes(p.service.image.split(':')[0])))
}

/** 설정 파일이 읽는데 아직 주지 않은 환경 변수 */
export function missingEnv(doc: Doc, hints: ScanHints | null): ScanHints['env'] {
  const have = envOf(doc)
  return (hints?.env ?? []).filter((e) => !(e.name in have))
}

/** 로그인이 필요해 보이는데 로그인 요청이 없다 */
export const needsLogin = (doc: Doc, hints: ScanHints | null) => !!hints?.security && loginOf(doc) === null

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
