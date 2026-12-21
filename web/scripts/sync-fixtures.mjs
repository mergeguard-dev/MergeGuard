// runs/ 의 실제 실행 기록을 public/fixtures/ 로 복사한다.
// 화면은 여기서 읽은 값만 그린다. 숫자를 코드에 적지 않는다.
// 사용: node scripts/sync-fixtures.mjs [runs 폴더 경로, 기본 ../runs] [--only 목록 파일]
//   --only 를 주면 목록 파일에 적힌 실행 ID만 가져온다(한 줄에 하나, # 뒤는 설명). 공개 데모처럼 보여 줄 기록을 골라 둘 때 쓴다.
//   목록에 있는데 runs 폴더에 없는 ID가 있으면 실패한다.
import { cpSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { join, resolve } from 'node:path'

const args = process.argv.slice(2)
const onlyAt = args.indexOf('--only')
const onlyFile = onlyAt >= 0 ? args.splice(onlyAt, 2)[1] : null
if (onlyAt >= 0 && !onlyFile) {
  console.error('--only 뒤에 목록 파일을 적어 주세요')
  process.exit(64)
}
const only = onlyFile
  ? new Set(readFileSync(resolve(onlyFile), 'utf8').split('\n').map((l) => l.replace(/#.*/, '').trim()).filter(Boolean))
  : null
const runsDir = resolve(args[0] ?? '../runs')
const outDir = resolve('public/fixtures')
const VERSIONS = ['BASE', 'A', 'B', 'MERGED', 'FIXED']
// 판정에 쓰는 관측값과, 실패한 버전의 원인을 보여 줄 로그만 가져온다.
const FILES = ['observation.json', 'build.log', 'app.log', 'container.log']
const MAX_LOG_BYTES = 64 * 1024

if (!existsSync(runsDir)) {
  console.warn(`실행 기록 폴더가 없어 기존 사본을 그대로 씁니다: ${runsDir}`)
  process.exit(existsSync(outDir) ? 0 : 1)
}
rmSync(outDir, { recursive: true, force: true })
mkdirSync(join(outDir, 'runs'), { recursive: true })

const index = []
for (const runId of readdirSync(runsDir).sort()) {
  const src = join(runsDir, runId)
  if (!statSync(src).isDirectory() || !existsSync(join(src, 'run.json'))) continue
  if (only && !only.has(runId)) continue
  const dst = join(outDir, 'runs', runId)
  mkdirSync(dst, { recursive: true })
  cpSync(join(src, 'run.json'), join(dst, 'run.json'))
  if (existsSync(join(src, 'input.json'))) cpSync(join(src, 'input.json'), join(dst, 'input.json'))
  for (const v of VERSIONS) {
    for (const f of FILES) {
      const p = join(src, v, f)
      if (!existsSync(p)) continue
      mkdirSync(join(dst, v), { recursive: true })
      if (f.endsWith('.log')) {
        // 실행 환경의 프록시 설정 줄은 화면에 필요 없으므로 뺀다.
        const text = readFileSync(p, 'utf8').split('\n').filter((l) => !l.startsWith('Picked up ')).join('\n')
        writeFileSync(join(dst, v, f), text.length > MAX_LOG_BYTES ? text.slice(-MAX_LOG_BYTES) : text)
      } else cpSync(p, join(dst, v, f))
    }
  }
  const run = JSON.parse(readFileSync(join(src, 'run.json'), 'utf8'))
  index.push({
    runId: run.runId,
    parentRunId: run.parentRunId ?? null,
    kind: run.kind,
    caseId: run.caseId,
    domain: run.domain,
    startedAt: run.startedAt,
    refA: run.project?.refA,
    refB: run.project?.refB,
    refFixed: run.project?.refFixed ?? null,
    outcome: run.verdict?.outcome ?? null,
    status: run.status ?? (run.verdict ? 'done' : 'failed'),
  })
}
if (only) {
  const missing = [...only].filter((id) => !index.some((r) => r.runId === id))
  if (missing.length > 0) {
    console.error(`목록에 있는 실행 기록이 ${runsDir} 에 없습니다: ${missing.join(', ')}`)
    process.exit(1)
  }
}
writeFileSync(join(outDir, 'index.json'), JSON.stringify({ syncedAt: new Date().toISOString(), runs: index }, null, 2))

// 실행 설정 화면의 "예시 입력" 목록. examples/ 의 공개 예시만 쓴다.
const exDir = resolve(runsDir, '../examples')
const examples = []
if (existsSync(exDir)) {
  mkdirSync(join(outDir, 'examples'), { recursive: true })
  for (const f of readdirSync(exDir).sort()) {
    if (!f.endsWith('.json') || f.includes('schema')) continue
    cpSync(join(exDir, f), join(outDir, 'examples', f))
    examples.push(f)
  }
}
writeFileSync(join(outDir, 'examples.json'), JSON.stringify(examples, null, 2))
console.log(`실행 기록 ${index.length}건, 예시 ${examples.length}건 → ${outDir}`)
