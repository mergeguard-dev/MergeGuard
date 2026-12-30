// stockroom 예제로 세 슬래시 명령을 차례로 도는 대본. 가짜 모델 서버(fake-model.mjs)가 읽는다.
// 각 대본은 SKILL.md에 적힌 순서를 그대로 따른다. 판단은 하지 않고, 사람이 미리 적어 둔 값을 낸다.
// 값은 lab/stockroom-src의 연결 파일과 예제 코드에서 왔다(STOCKROOM_ADAPTER 환경 변수로 연결 파일 경로를 받는다).
import { readFileSync } from 'node:fs'

const adapter = JSON.parse(readFileSync(process.env.STOCKROOM_ADAPTER, 'utf8'))
const PROJECT = process.env.STOCKROOM_PROJECT || 'stockroom'
const REQUIREMENT = '어떤 순서로 주문, 취소, 확정을 해도 상품 재고는 처음 입고한 수량보다 많아질 수 없다'
const RULE = { id: 'STOCK_NOT_ABOVE_INITIAL', title: '재고는 입고 수량을 넘지 않는다', type: 'each', table: 'products', subject: ['id'], field: 'stock', op: '<=', right: '$stock' }
const CANCEL = 'src/main/java/com/example/stockroom/CancelService.java'
const ORDER = 'src/main/java/com/example/stockroom/OrderService.java'
const RESTORE = '        store.saveProduct(new Product(product.id(), product.stock() + order.qty()));'
const DEDUCT = '        store.saveProduct(new Product(product.id(), product.stock() - order.qty()));'

const did = (h, name) => h.filter((c) => c.name === name)
const last = (h, name) => did(h, name).at(-1)
/** 파일 글에서 그 줄이 몇 번째 줄인지(1부터). 서버가 인용을 줄 번호와 함께 확인한다 */
const lineOf = (text, quote) => String(text).split('\n').findIndex((l) => l === quote) + 1
const contentOf = (call) => call.json?.content ?? call.json?.text ?? call.text

export const scenarios = [
  {
    // /mergeguard:setup stockroom feature/cancel-order feature/deferred-stock (화면에서 불러온 프로젝트)
    name: 'setup',
    marker: '# 내 프로젝트 연결',
    next(h) {
      if (did(h, 'list_projects').length === 0) return { tool: 'list_projects', input: {} }
      if (did(h, 'propose_adapter').length === 0) {
        const p = last(h, 'list_projects').json.find((x) => x.id === PROJECT)
        if (!p) return { text: `프로젝트 ${PROJECT}이(가) 없습니다. 화면에서 저장소를 먼저 불러오세요.` }
        return {
          tool: 'propose_adapter',
          input: {
            projectId: PROJECT,
            adapter,
            note: '입고한 상품 하나에 주문을 넣고, 한 브랜치는 주문을 취소하고 다른 브랜치는 결제를 확정하는 시나리오입니다. 두 기능이 함께 건드리는 값은 상품의 재고입니다. 연결 시험은 이 대화에서 돌리지 않았습니다.',
          },
        }
      }
      if (did(h, 'draft_rules').length === 0) {
        return {
          tool: 'draft_rules',
          input: {
            projectId: PROJECT,
            rules: [
              {
                requirement: '주문 수량은 0보다 커야 한다',
                inferred: true,
                basis: '주문을 받는 코드가 수량이 0 이하이면 거절한다. 저장된 주문에 0 이하의 수량이 있으면 안 된다.',
                rule: { id: 'ORDER_QTY_POSITIVE', title: '주문 수량은 0보다 크다', type: 'each', table: 'orders', subject: ['id'], field: 'qty', op: '>', right: 0 },
              },
            ],
          },
        }
      }
      const a = last(h, 'propose_adapter')
      const r = last(h, 'draft_rules')
      return { text: `연결 파일 초안을 냈습니다(${a.isError ? '거절됨' : '접수됨'}). 규칙 후보 1개를 냈습니다(${r.isError ? '거절됨' : '접수됨'}). 화면의 "점검 준비"에서 읽고 승인해 주세요. 승인은 사람이 합니다.` }
    },
  },
  {
    // /mergeguard:rules stockroom <요구사항>
    name: 'rules',
    marker: '# 요구사항을 규칙 초안으로',
    next(h, ctx) {
      if (did(h, 'list_projects').length === 0) return { tool: 'list_projects', input: {} }
      if (did(h, 'draft_rules').length === 0) {
        // 요구사항은 사용자가 한 말 그대로: 슬래시 명령이 펼친 글의 "받은 값"에서 읽는다
        const said = /받은 값: (\S+) (.+)/.exec(ctx.prompt)
        return { tool: 'draft_rules', input: { projectId: said ? said[1] : PROJECT, rules: [{ requirement: said ? said[2].trim() : REQUIREMENT, rule: RULE }] } }
      }
      const r = last(h, 'draft_rules')
      return { text: `규칙 초안을 냈습니다(${r.isError ? '거절됨' : '접수됨'}).\n\n${r.text}\n\n승인은 사람이 합니다: mergeguard approve-rule ${PROJECT} ${RULE.id}` }
    },
  },
  {
    // /mergeguard:check feature/cancel-order feature/deferred-stock
    name: 'check',
    marker: '# 병합 전 확인',
    next(h, ctx) {
      if (did(h, 'list_projects').length === 0) return { tool: 'list_projects', input: {} }
      if (did(h, 'start_analysis').length === 0) {
        const said = /받은 값: (\S+) (\S+)/.exec(ctx.prompt)
        return { tool: 'start_analysis', input: { projectId: PROJECT, a: said[1], b: said[2] } }
      }
      const analysis = last(h, 'start_analysis')
      if (analysis.isError) return { text: `분석을 시작하지 못했습니다: ${analysis.text}` }
      const analysisId = analysis.json.id ?? analysis.json.analysisId
      const reads = did(h, 'read_file')
      if (reads.length === 0) return { tool: 'read_file', input: { analysisId, version: 'MERGED', path: CANCEL } }
      if (reads.length === 1) return { tool: 'read_file', input: { analysisId, version: 'MERGED', path: ORDER } }
      const cancelText = contentOf(reads[0])
      const orderText = contentOf(reads[1])
      const restore = { kind: 'code', version: 'MERGED', path: CANCEL, line: lineOf(cancelText, RESTORE), quote: RESTORE }
      const deduct = { kind: 'code', version: 'MERGED', path: ORDER, line: lineOf(orderText, DEDUCT), quote: DEDUCT }
      if (did(h, 'submit_analysis').length === 0) {
        return {
          tool: 'submit_analysis',
          input: {
            analysisId,
            summary: '한 브랜치는 주문을 취소하면 주문할 때 뺀 재고를 돌려놓고, 다른 브랜치는 재고를 주문할 때가 아니라 결제가 확정될 때 뺀다. 둘을 합치면 빼지 않은 재고를 취소가 돌려놓는다.',
            changes: [
              { side: 'A', summary: '주문 취소: 주문 수량만큼 재고를 더한다', reads: [], writes: [{ state: '상품 재고', evidence: [{ ...restore, version: 'A' }] }] },
              { side: 'B', summary: '재고 차감을 주문 때에서 결제 확정 때로 옮긴다', reads: [], writes: [{ state: '상품 재고', evidence: [{ ...deduct, version: 'B' }] }] },
            ],
            interactions: [{ state: '상품 재고', title: '확정 전 주문을 취소하면 빼지 않은 재고를 더한다', reason: '취소는 주문 때 재고를 뺐다고 가정하고, 합친 코드는 확정 때에만 뺀다.', evidence: [restore, deduct] }],
          },
        }
      }
      const submitted = last(h, 'submit_analysis')
      if (submitted.isError) return { text: `분석을 내지 못했습니다: ${submitted.text}` }
      const interactionId = submitted.json?.interactions?.[0]?.id
      if (did(h, 'propose_inputs').length === 0) {
        return {
          tool: 'propose_inputs',
          input: {
            analysisId,
            inputs: [
              { title: '주문한 뒤 확정하지 않고 취소', reason: '취소와 확정 때 차감이 같은 상품의 재고에서 만난다', ...(interactionId ? { interactionId } : {}), input: { caseId: 'cancel-before-confirm', domain: 'custom', values: { productId: 'P1', stock: 10, orders: [{ id: 'O1', qty: 6 }], cancels: ['O1'], confirms: [] } } },
              { title: '주문 둘, 하나는 확정하고 다른 하나는 그대로 둠(비교)', reason: '취소가 없어 두 기능이 만나지 않는 입력', input: { caseId: 'confirm-without-cancel', domain: 'custom', values: { productId: 'P2', stock: 10, orders: [{ id: 'O2', qty: 3 }, { id: 'O3', qty: 2 }], cancels: [], confirms: ['O2'] } } },
            ],
          },
        }
      }
      const proposed = last(h, 'propose_inputs')
      if (proposed.isError) return { text: `입력 제안이 거절됐습니다: ${proposed.text}` }
      if (did(h, 'start_run').length === 0) {
        const accepted = (Array.isArray(proposed.json) ? proposed.json : []).filter((p) => p.check?.status !== 'invalid').map((p) => p.proposalId)
        if (accepted.length === 0) return { text: `통과한 입력 제안이 없습니다: ${proposed.text}` }
        return { tool: 'start_run', input: { analysisId, proposalId: accepted[0] } }
      }
      const started = last(h, 'start_run')
      if (started.isError) return { text: `점검을 시작하지 못했습니다: ${started.text}` }
      const runId = started.json.runId
      const polled = last(h, 'get_run')
      if (!polled || (polled.json && !['done', 'failed', 'cancelled'].includes(polled.json.status))) {
        if (did(h, 'get_run').length > 20) return { text: `점검 ${runId}이(가) 끝나지 않았습니다.` }
        return { tool: 'get_run', input: { runId, waitSeconds: 50 } }
      }
      const run = polled.json
      if (run.outcome !== 'VIOLATION') return { text: `점검 ${runId}의 결과는 ${run.outcome}입니다. 시험한 입력 1개에서는 위반이 없었습니다.` }
      const observed = did(h, 'get_observation')
      const versions = ['BASE', 'A', 'B', 'MERGED']
      if (observed.length < versions.length) return { tool: 'get_observation', input: { runId, version: versions[observed.length], match: { id: 'P1' } } }
      const violation = run.firstViolation ?? run.violations?.[0] ?? {}
      const rule = violation.rule ?? RULE.id
      const subjectId = violation.subjectId ?? violation.subject ?? 'P1'
      if (did(h, 'explain_result').length === 0) {
        return {
          tool: 'explain_result',
          input: {
            analysisId,
            runId,
            rule,
            subjectId,
            title: '확정 전 주문을 취소하면 재고가 입고 수량보다 많아진다',
            reason: '합친 코드에서만 재고가 16이 된다',
            cause: '합친 코드는 주문을 받을 때 재고를 빼지 않는다(결제 확정 때 뺀다). 그런데 취소는 주문 때 뺀 재고를 돌려놓는다며 주문 수량을 더한다. 확정하지 않은 주문 6개를 취소하면 재고 10에 6이 더해져 16이 된다.',
            ...(interactionId ? { interactionId } : {}),
            evidence: [restore, deduct, { kind: 'observation', version: 'MERGED', match: { id: 'P1', stock: 16 }, count: 1 }, { kind: 'observation', version: 'A', match: { id: 'P1', stock: 10 }, count: 1 }],
          },
        }
      }
      const explained = last(h, 'explain_result')
      if (did(h, 'propose_fix').length === 0 && !explained.isError) {
        return {
          tool: 'propose_fix',
          input: {
            analysisId,
            runId,
            title: '확정된 주문을 취소할 때만 재고를 돌려놓기',
            reason: '확정 전 주문은 재고를 뺀 적이 없다',
            summary: '취소할 때 주문이 확정 상태일 때만 재고를 더한다.',
            ...(interactionId ? { interactionId } : {}),
            files: [{ path: CANCEL, find: RESTORE, replace: '        if (OrderService.CONFIRMED.equals(order.status())) {\n            store.saveProduct(new Product(product.id(), product.stock() + order.qty()));\n        }' }],
          },
        }
      }
      const fix = last(h, 'propose_fix')
      const stocks = observed.map((o, i) => `${versions[i]} ${o.text.replace(/\s+/g, ' ').slice(0, 120)}`).join('\n')
      return {
        text: `지금 합치면 안 됩니다. 확정하지 않은 주문을 취소하면 재고가 입고 수량 10보다 많은 16이 됩니다.\n\n네 버전의 관측:\n${stocks}\n\n원인 설명: ${explained.isError ? '검사에서 탈락 ' + explained.text : '접수됨'}\n수정안: ${fix ? (fix.isError ? '거절됨 ' + fix.text : '접수됨 ' + (fix.json?.id ?? fix.json?.proposalId ?? '')) : '내지 않음'}\n실행 ID: ${runId}\n\n할 일: 화면에서 수정안을 읽고 채택하거나, 터미널에서 mergeguard approve ${analysisId} <제안 ID>`,
      }
    },
  },
]
