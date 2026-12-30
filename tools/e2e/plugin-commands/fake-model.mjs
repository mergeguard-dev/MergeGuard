// 대본대로 답하는 가짜 모델 서버. Claude Code가 ANTHROPIC_BASE_URL로 이 서버를 부르게 해서,
// 유료 AI 호출 없이 플러그인의 슬래시 명령이 실제 Claude Code 안에서 끝까지 도는지 본다.
//   node fake-model.mjs <포트> <대본 파일(.mjs)> <기록 폴더>
// 요청마다 기록 폴더의 calls.jsonl에 한 줄을 남긴다: 어느 명령인지, 슬래시 명령이 펼친 글의 앞부분, 모델에게 보인 MergeGuard 도구,
// 바로 앞 도구 호출의 결과, 이번에 한 답. FAKE_MODEL_FULL_LOG=1이면 받은 요청 전체도 requests.jsonl에 남긴다.
// 대본은 지금까지의 도구 호출과 결과(history)를 받아 다음에 할 일을 돌려준다: {tool, input} 또는 {text}.
// 이 서버는 모델의 판단을 흉내 내지 않는다. 사람이 미리 적은 순서대로 답할 뿐이다.
import { createServer } from 'node:http'
import { appendFileSync, mkdirSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { pathToFileURL } from 'node:url'

const [port, scriptFile, outDir] = process.argv.slice(2)
if (!outDir) {
  console.error('사용법: node fake-model.mjs <포트> <대본 파일> <기록 폴더>')
  process.exit(64)
}
mkdirSync(outDir, { recursive: true })
const { scenarios } = await import(pathToFileURL(resolve(scriptFile)).href)
const PREFIX = 'mcp__plugin_mergeguard_mergeguard__'
let n = 0

const textOf = (content) => (typeof content === 'string' ? content : (content ?? []).map((c) => (c.type === 'text' ? c.text : c.type === 'tool_result' ? textOf(c.content) : '')).join('\n'))

/** 글 전체가 JSON이면 그대로, 아니면 맨 앞의 JSON 값 하나만 읽는다(JSON 뒤에 diff가 이어 붙는 도구가 있다) */
function parse(text) {
  try {
    return JSON.parse(text)
  } catch {
    // 아래에서 앞부분만 읽는다
  }
  const s = String(text).trimStart()
  if (s[0] !== '{' && s[0] !== '[') return null
  let depth = 0
  let inString = false
  for (let i = 0; i < s.length; i++) {
    const ch = s[i]
    if (inString) {
      if (ch === '\\') i++
      else if (ch === '"') inString = false
    } else if (ch === '"') inString = true
    else if (ch === '{' || ch === '[') depth++
    else if (ch === '}' || ch === ']') {
      depth--
      if (depth === 0) {
        try {
          return JSON.parse(s.slice(0, i + 1))
        } catch {
          return null
        }
      }
    }
  }
  return null
}

/** 대화에서 도구 호출과 그 결과를 순서대로 꺼낸다 */
function historyOf(messages) {
  const calls = []
  const byId = new Map()
  for (const m of messages) {
    if (!Array.isArray(m.content)) continue
    for (const c of m.content) {
      if (m.role === 'assistant' && c.type === 'tool_use') {
        const call = { name: c.name.startsWith(PREFIX) ? c.name.slice(PREFIX.length) : c.name, input: c.input, text: null, json: null, isError: false }
        calls.push(call)
        byId.set(c.id, call)
      } else if (m.role === 'user' && c.type === 'tool_result' && byId.has(c.tool_use_id)) {
        const call = byId.get(c.tool_use_id)
        call.text = textOf(c.content)
        call.isError = c.is_error === true
        call.json = parse(call.text)
      }
    }
  }
  return calls
}

/** 이 요청에 무엇으로 답할지. 슬래시 명령이 펼친 글이 든 대화만 대본을 따르고, 나머지(제목 짓기 같은 곁가지 요청)는 짧게 답한다 */
function decide(body) {
  const tools = (body.tools ?? []).map((t) => t.name)
  const all = (body.messages ?? []).map((m) => textOf(m.content)).join('\n')
  const scenario = scenarios.find((s) => all.includes(s.marker))
  if (!scenario || tools.length === 0) return { scenario: null, action: { text: 'ok' } }
  const history = historyOf(body.messages)
  const action = scenario.next(history, { tools, prompt: all })
  if (action.tool && !tools.includes(PREFIX + action.tool) && !tools.includes(action.tool)) {
    return { scenario: scenario.name, action: { text: `대본이 부르려는 도구 ${action.tool}이(가) 모델에게 보이지 않습니다` }, history, all, tools }
  }
  return { scenario: scenario.name, action, history, all, tools }
}

function sse(res, event, data) {
  res.write(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)
}

function answer(res, body, action, stream) {
  const id = `msg_fake_${String(++n).padStart(4, '0')}`
  const block = action.tool
    ? { type: 'tool_use', id: `toolu_fake_${String(n).padStart(4, '0')}`, name: (body.tools ?? []).some((t) => t.name === PREFIX + action.tool) ? PREFIX + action.tool : action.tool, input: action.input ?? {} }
    : { type: 'text', text: action.text ?? '' }
  const stop = action.tool ? 'tool_use' : 'end_turn'
  const usage = { input_tokens: 1, output_tokens: 1, cache_creation_input_tokens: 0, cache_read_input_tokens: 0 }
  const message = { id, type: 'message', role: 'assistant', model: body.model ?? 'fake', content: [block], stop_reason: stop, stop_sequence: null, usage }
  if (!stream) {
    res.writeHead(200, { 'content-type': 'application/json' })
    res.end(JSON.stringify(message))
    return
  }
  res.writeHead(200, { 'content-type': 'text/event-stream', 'cache-control': 'no-cache' })
  sse(res, 'message_start', { type: 'message_start', message: { ...message, content: [], stop_reason: null } })
  if (block.type === 'tool_use') {
    sse(res, 'content_block_start', { type: 'content_block_start', index: 0, content_block: { ...block, input: {} } })
    sse(res, 'content_block_delta', { type: 'content_block_delta', index: 0, delta: { type: 'input_json_delta', partial_json: JSON.stringify(block.input) } })
  } else {
    sse(res, 'content_block_start', { type: 'content_block_start', index: 0, content_block: { type: 'text', text: '' } })
    sse(res, 'content_block_delta', { type: 'content_block_delta', index: 0, delta: { type: 'text_delta', text: block.text } })
  }
  sse(res, 'content_block_stop', { type: 'content_block_stop', index: 0 })
  sse(res, 'message_delta', { type: 'message_delta', delta: { stop_reason: stop, stop_sequence: null }, usage: { output_tokens: 1 } })
  sse(res, 'message_stop', { type: 'message_stop' })
  res.end()
}

createServer((req, res) => {
  let raw = ''
  req.on('data', (d) => (raw += d))
  req.on('end', () => {
    let body = {}
    try {
      body = raw ? JSON.parse(raw) : {}
    } catch {
      body = {}
    }
    const path = req.url.split('?')[0]
    if (req.method === 'POST' && path.endsWith('/v1/messages/count_tokens')) {
      res.writeHead(200, { 'content-type': 'application/json' })
      res.end(JSON.stringify({ input_tokens: 1 }))
      return
    }
    if (req.method === 'POST' && path.endsWith('/v1/messages')) {
      let decided
      try {
        decided = decide(body)
      } catch (e) {
        decided = { scenario: 'error', action: { text: `대본 오류: ${e.message}` } }
      }
      if (decided.scenario) {
        const last = (decided.history ?? []).at(-1)
        const at = (decided.all ?? '').indexOf('# ')
        appendFileSync(
          join(outDir, 'calls.jsonl'),
          JSON.stringify({
            at: new Date().toISOString(),
            scenario: decided.scenario,
            expanded: last ? undefined : (decided.all ?? '').slice(Math.max(at, 0), Math.max(at, 0) + 400),
            mergeguardTools: last ? undefined : (decided.tools ?? []).filter((t) => t.startsWith(PREFIX)).map((t) => t.slice(PREFIX.length)),
            previous: last ? { tool: last.name, isError: last.isError, result: String(last.text ?? '').slice(0, 3000) } : undefined,
            action: decided.action,
          }) + '\n',
        )
      }
      if (process.env.FAKE_MODEL_FULL_LOG === '1') {
        appendFileSync(join(outDir, 'requests.jsonl'), JSON.stringify({ at: new Date().toISOString(), scenario: decided.scenario, action: decided.action, model: body.model, tools: (body.tools ?? []).map((t) => t.name), system: body.system, messages: body.messages }) + '\n')
      }
      console.log(`[${decided.scenario ?? '-'}] ${decided.action.tool ? '도구 ' + decided.action.tool : '글 ' + String(decided.action.text).slice(0, 60).replace(/\n/g, ' ')}`)
      answer(res, body, decided.action, body.stream === true)
      return
    }
    appendFileSync(join(outDir, 'other-requests.log'), `${req.method} ${req.url}\n`)
    res.writeHead(404, { 'content-type': 'application/json' })
    res.end(JSON.stringify({ type: 'error', error: { type: 'not_found_error', message: 'fake model server' } }))
  })
}).listen(Number(port), '127.0.0.1', () => console.log(`가짜 모델 서버 http://127.0.0.1:${port}`))
