// 연결 파일 양식 가운데 앱을 띄우고 로그인하는 데 필요한 부분: 함께 띄울 DB, 환경 변수, 로그인 요청과 머리글.
// 전에는 JSON으로 직접 적어야 했던 항목(services, env, headers, save)을 양식으로 채운다.
import { useState } from 'react'
import { Fold } from '../components/ui'
import {
  DB_PRESETS,
  MAX_SERVICES,
  addDb,
  addLogin,
  envOf,
  headersOf,
  loginOf,
  looksLikeLogin,
  missingEnv,
  needsLogin,
  servicesOf,
  setLoginHeader,
  setTokenAt,
  setTop,
  stepsOf,
  suggestedDbs,
  type Doc,
  type ScanHints,
  type ScannedEndpoint,
} from '../model/adapterForm'
import { Cell, Pairs, nameOf, plain, replaceAt, withField, type Parsed } from './adapterCells'

const isObj = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v)
const strings = (v: unknown): Record<string, string> => (isObj(v) ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k, typeof x === 'string' ? x : JSON.stringify(x)])) : {})

/** 빈 칸이면 항목을 빼고, 아니면 범위 안의 정수만 받는다 */
const intIn = (min: number, max: number) => ({
  show: (v: unknown) => (typeof v === 'number' ? String(v) : ''),
  parse: (t: string): Parsed => {
    if (t.trim() === '') return { ok: true, value: undefined }
    const n = Number(t.trim())
    return Number.isInteger(n) && n >= min && n <= max ? { ok: true, value: n } : { ok: false, hint: `${min}~${max} 사이의 정수` }
  },
})

/**
 * 앱을 띄우는 환경: 함께 띄울 DB 같은 서비스, 앱에 줄 환경 변수, 빌드와 준비 확인.
 * 저장소의 빌드 파일에 DB 드라이버가 있거나 설정 파일이 환경 변수를 읽으면 그것을 먼저 권한다.
 */
export function EnvironmentFold({ doc, onDoc, hints }: { doc: Doc; onDoc: (d: Doc) => void; hints: ScanHints | null }) {
  const services = servicesOf(doc)
  const env = envOf(doc)
  const suggested = suggestedDbs(doc, hints)
  const wanted = missingEnv(doc, hints)
  const required = wanted.filter((e) => e.fallback === null)
  const setServices = (l: Record<string, unknown>[]) => onDoc(setTop(doc, 'services', l))
  const full = services.length >= MAX_SERVICES
  const touched = services.length > 0 || Object.keys(env).length > 0 || ['profile', 'readyPath', 'buildSeconds', 'buildParallel', 'runTests'].some((k) => k in doc)
  return (
    <Fold title={`앱을 띄우는 환경 (함께 띄울 DB ${services.length}개, 환경 변수 ${Object.keys(env).length}개)`} hint="DB나 환경 변수가 있어야 뜨는 앱일 때" open={touched || suggested.length > 0 || required.length > 0}>
      <div className="af-section" role="group" aria-label="앱을 띄우는 환경">
        <p className="dim">
          네 버전마다 앱 옆에 새로 띄울 서비스(DB 등)와 앱에 줄 환경 변수입니다. 바깥으로 나가지 못하는 전용 네트워크에서 뜨고, 앱은 서비스 이름(예: <code>db</code>)으로 접속합니다. 값은 모두 시험용으로 지어낸 것만 적으세요. 실제 비밀번호나 운영 주소는
          적지 않습니다.
        </p>
        {suggested.length > 0 && (
          <p className="af-warn" role="status">
            이 프로젝트의 빌드 파일에 {suggested.map((p) => p.label).join(', ')} 드라이버가 있습니다.{hints?.embedded ? ' 메모리 DB도 있어 DB 없이 뜰 수도 있습니다. 연결 시험이 DB 접속에서 실패하면 넣으세요.' : ' 함께 띄우지 않으면 앱이 뜨지 못할 수 있습니다.'}{' '}
            {suggested.map((p) => (
              <button key={p.kind} type="button" className="btn btn-sm" disabled={full} onClick={() => onDoc(addDb(doc, p))}>
                {p.label} 함께 띄우기
              </button>
            ))}
          </p>
        )}

        <span className="af-label">함께 띄울 서비스 {services.length}개 (많아도 {MAX_SERVICES}개)</span>
        {services.map((sv, i) => {
          const n = i + 1
          const set = (k: string, v: unknown) => setServices(replaceAt(services, i, withField(sv, k, v)))
          return (
            <div className="af-card" key={i} role="group" aria-label={`서비스 ${n}`}>
              <div className="af-row">
                <label>
                  <span>이름(앱이 접속할 호스트)</span>
                  <Cell value={sv.name} {...nameOf(services.filter((_, j) => j !== i).map((x) => String(x.name)), '이름')} onCommit={(v) => set('name', v)} label={`서비스 ${n} 이름`} placeholder="db" mono />
                </label>
                <label className="af-grow">
                  <span>이미지</span>
                  <Cell value={sv.image} {...plain} onCommit={(v) => set('image', v)} label={`서비스 ${n} 이미지`} placeholder="postgres:16-alpine" wide mono />
                </label>
                <label>
                  <span>열릴 때까지 기다릴 포트</span>
                  <Cell value={sv.port} {...intIn(1, 65535)} onCommit={(v) => set('port', v)} label={`서비스 ${n} 포트`} placeholder="예: 5432" />
                </label>
                <span className="af-tools">
                  <button type="button" className="btn btn-sm" aria-label={`서비스 ${n} 빼기`} onClick={() => setServices(replaceAt(services, i, null))}>
                    빼기
                  </button>
                </span>
              </div>
              <span className="af-label">이 서비스에 줄 환경 변수</span>
              <Pairs value={strings(sv.env)} onChange={(v) => set('env', Object.keys(v).length > 0 ? v : undefined)} label={`서비스 ${n} 환경 변수`} keyPlaceholder="예: POSTGRES_DB" valuePlaceholder="값" addLabel="환경 변수 더하기" newKey="NAME" />
            </div>
          )
        })}
        <span className="af-tools">
          {DB_PRESETS.map((p) => (
            <button key={p.kind} type="button" className="btn btn-sm" disabled={full} onClick={() => onDoc(addDb(doc, p))}>
              {p.label} 더하기
            </button>
          ))}
          <button type="button" className="btn btn-sm" disabled={full} onClick={() => setServices([...services, { name: `service${services.length + 1}`, image: '' }])}>
            서비스 직접 더하기
          </button>
        </span>
        {services.length > 0 && (
          <p className="dim">
            MergeGuard는 이미지를 내려받지 않습니다. 이 PC에 없으면 터미널에서 먼저 받아 두세요:{' '}
            {services
              .filter((x) => typeof x.image === 'string' && x.image !== '')
              .map((x) => (
                <code key={String(x.name)}>docker pull {String(x.image)} </code>
              ))}
          </p>
        )}

        <span className="af-label">앱에 줄 환경 변수 {Object.keys(env).length}개</span>
        {wanted.length > 0 && (
          <p className={required.length > 0 ? 'af-warn' : 'dim'} role="status">
            설정 파일이 읽는데 아직 주지 않은 환경 변수:{' '}
            {wanted.map((e) => (
              <button key={e.name} type="button" className="btn btn-sm" title={e.file} aria-label={`환경 변수 ${e.name} 넣기`} onClick={() => onDoc(setTop(doc, 'env', { ...env, [e.name]: e.fallback ?? '' }))}>
                {e.name}
                {e.fallback === null ? ' (기본값 없음)' : ''}
              </button>
            ))}
            {required.length > 0 ? ' 기본값이 없는 것은 주지 않으면 앱이 뜨지 못할 수 있습니다.' : ' 모두 기본값이 있어 주지 않아도 뜹니다.'}
          </p>
        )}
        <Pairs value={env} onChange={(v) => onDoc(setTop(doc, 'env', v))} label="환경 변수" keyPlaceholder="예: SPRING_DATASOURCE_URL" valuePlaceholder="값" addLabel="환경 변수 더하기" newKey="NAME" />

        <span className="af-label">빌드와 준비 확인</span>
        <div className="af-row">
          <label>
            <span>Spring 프로필</span>
            <Cell value={doc.profile} {...plain} onCommit={(v) => onDoc(setTop(doc, 'profile', v))} label="Spring 프로필" placeholder="없으면 비움" mono />
          </label>
          <label className="af-grow">
            <span>앱이 켜졌는지 물어볼 주소</span>
            <Cell value={doc.readyPath} {...plain} onCommit={(v) => onDoc(setTop(doc, 'readyPath', v))} label="앱이 켜졌는지 물어볼 주소" placeholder="비우면 첫 읽을 표의 주소" wide mono />
          </label>
          <label>
            <span>버전 하나의 빌드 제한(초)</span>
            <Cell value={doc.buildSeconds} {...intIn(60, 1800)} onCommit={(v) => onDoc(setTop(doc, 'buildSeconds', v))} label="빌드 제한(초)" placeholder="기본값" />
          </label>
          <label>
            <span>함께 빌드할 버전 수</span>
            <Cell value={doc.buildParallel} {...intIn(1, 4)} onCommit={(v) => onDoc(setTop(doc, 'buildParallel', v))} label="함께 빌드할 버전 수" placeholder="기본값" />
          </label>
          <label className="af-check">
            <span>빌드할 때 팀 테스트도 돌리기</span>
            <input
              type="checkbox"
              checked={doc.runTests !== false}
              aria-label="빌드할 때 팀 테스트도 돌리기"
              onChange={(e) => {
                const d = { ...doc }
                if (e.target.checked) delete d.runTests
                else d.runTests = false
                onDoc(d)
              }}
            />
          </label>
        </div>
      </div>
    </Fold>
  )
}

/**
 * 로그인이 필요한 앱: 로그인 요청을 맨 앞에 넣고, 응답의 토큰을 꺼내 모든 요청의 머리글에 붙인다.
 * 쿠키(세션)로 로그인하는 앱은 요청만 넣으면 된다. 쿠키는 실행기가 이어서 보낸다.
 */
export function LoginFold({ doc, onDoc, hints, found }: { doc: Doc; onDoc: (d: Doc) => void; hints: ScanHints | null; found: ScannedEndpoint[] }) {
  const login = loginOf(doc)
  const headers = headersOf(doc)
  const candidates = found.filter(looksLikeLogin)
  const [pick, setPick] = useState('')
  const [kind, setKind] = useState<'token' | 'cookie'>('token')
  const chosen = candidates.find((e) => `${e.method} ${e.path}` === pick) ?? candidates[0] ?? null
  const step = login ? stepsOf(doc)[login.step] : null
  const want = needsLogin(doc, hints)
  return (
    <Fold title={`로그인과 머리글 (${login ? '로그인 요청 있음' : '로그인 없음'}, 머리글 ${Object.keys(headers).length}개)`} hint="로그인해야 쓸 수 있는 API일 때" open={login !== null || Object.keys(headers).length > 0 || want}>
      <div className="af-section" role="group" aria-label="로그인과 머리글">
        {want && (
          <p className="af-warn" role="status">
            이 프로젝트는 Spring Security를 씁니다. 로그인 없이 부르면 요청이 401이나 403으로 거절될 수 있습니다. 로그인이 필요 없는 API면 그대로 두세요.
          </p>
        )}
        {login === null ? (
          <>
            <p className="dim">
              로그인 요청을 맨 앞에 넣습니다. 계정은 그 앱의 코드나 시험용 설정이 만들어 두는 시험용 계정만 적으세요. 실제 계정이나 운영 키는 적지 않습니다. 넣은 뒤 아이디와 비밀번호는 아래 "보낼 요청"의 첫 요청 본문에서 고칩니다.
            </p>
            <div className="af-row">
              <label className="af-grow">
                <span>로그인 주소</span>
                <select value={chosen ? `${chosen.method} ${chosen.path}` : ''} onChange={(e) => setPick(e.target.value)} aria-label="로그인 주소">
                  {candidates.length === 0 && <option value="">찾은 주소에 없음: 넣은 뒤 주소를 고칩니다</option>}
                  {candidates.map((e) => (
                    <option key={`${e.method} ${e.path}`} value={`${e.method} ${e.path}`}>
                      {e.method} {e.path}
                      {e.body.length > 0 ? ` (본문 ${e.body.map((f) => f.name).join(', ')})` : ''}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                <span>로그인한 것을 알리는 방법</span>
                <select value={kind} onChange={(e) => setKind(e.target.value as 'token' | 'cookie')} aria-label="로그인한 것을 알리는 방법">
                  <option value="token">응답의 토큰을 머리글로 보냄</option>
                  <option value="cookie">쿠키(세션)</option>
                </select>
              </label>
              <span className="af-tools">
                <button type="button" className="btn btn-sm" onClick={() => onDoc(addLogin(doc, chosen, kind))}>
                  로그인 요청 넣기
                </button>
              </span>
            </div>
          </>
        ) : (
          <>
            <p className="dim">
              요청 {login.step + 1} <code>{String(step?.name)}</code>(<code>{String(step?.method)} {String(step?.path)}</code>)이 로그인합니다. 아이디와 비밀번호는 아래 "보낼 요청"에서 그 요청의 본문을 고칩니다.{' '}
              {login.saved === null ? '쿠키로 로그인하는 것으로 봅니다. 받은 쿠키는 뒤 요청과 읽을 표에 이어서 보냅니다.' : '응답에서 토큰을 꺼내, 그 뒤의 모든 요청과 읽을 표에 머리글로 붙입니다.'}
            </p>
            {login.saved !== null && (
              <div className="af-row">
                <label>
                  <span>토큰이 든 응답 필드</span>
                  <Cell value={login.tokenAt} {...plain} onCommit={(v) => onDoc(setTokenAt(doc, login, String(v)))} label="토큰이 든 응답 필드" placeholder="예: token, data.accessToken" mono />
                </label>
                <label>
                  <span>머리글 이름</span>
                  <Cell
                    value={login.header}
                    {...nameOf(Object.keys(headers).filter((h) => h !== login.header), '머리글 이름')}
                    onCommit={(v) => onDoc(setLoginHeader(doc, login, String(v), login.value ?? ''))}
                    label="로그인 머리글 이름"
                    mono
                  />
                </label>
                <label className="af-grow">
                  <span>머리글 값</span>
                  <Cell
                    value={login.value}
                    show={plain.show}
                    parse={(t) => (t.includes(`{saved.${login.saved}}`) ? { ok: true, value: t } : { ok: false, hint: `{saved.${login.saved}}이 들어 있어야 합니다` })}
                    onCommit={(v) => onDoc(setLoginHeader(doc, login, login.header ?? 'Authorization', String(v)))}
                    label="로그인 머리글 값"
                    wide
                    mono
                  />
                </label>
              </div>
            )}
            <p className="dim">응답의 어느 필드에 토큰이 있는지 모르면 그대로 저장하고 연결 시험을 돌려 보세요. 필드가 없으면 그 응답에 있는 필드 이름을 알려 줍니다.</p>
          </>
        )}
        <span className="af-label">모든 요청에 붙일 머리글 {Object.keys(headers).length}개</span>
        <Pairs value={headers} onChange={(v) => onDoc(setTop(doc, 'headers', v))} label="머리글" keyPlaceholder="예: X-Api-Key" valuePlaceholder="값. {saved.이름}은 앞 요청이 꺼내 둔 값" addLabel="머리글 더하기" newKey="X-Header" newValue="value" />
      </div>
    </Fold>
  )
}
