// 화면(web/dist)에 함께 묶이는 라이브러리의 이름, 판, 라이선스와 LICENSE 원문을 적는다.
//   node packaging/third-party-web.mjs <web 폴더>
// 대상은 package-lock.json에서 개발용이 아닌 패키지다. 라이선스는 각 패키지의 package.json에서 읽는다(추측하지 않는다).
import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'

const web = process.argv[2]
const lock = JSON.parse(readFileSync(join(web, 'package-lock.json'), 'utf8'))
const names = Object.entries(lock.packages)
  .filter(([path, p]) => path && !p.dev && !p.devOptional)
  .map(([path]) => path)
  .sort()
const missing = []
console.log('== 화면에 묶인 라이브러리 (web 폴더의 자바스크립트 안)')
console.log()
const texts = []
for (const path of names) {
  const dir = join(web, path)
  const pkg = JSON.parse(readFileSync(join(dir, 'package.json'), 'utf8'))
  const license = typeof pkg.license === 'string' ? pkg.license : null
  if (!license) missing.push(pkg.name)
  console.log(`${pkg.name} ${pkg.version} | ${license ?? 'package.json에 표시 없음'} (package.json)`)
  for (const f of readdirSync(dir)) {
    if (/^(LICEN[SC]E|NOTICE|COPYING)/i.test(f)) texts.push([`${pkg.name} ${pkg.version}: ${f}`, readFileSync(join(dir, f), 'utf8')])
  }
}
for (const [from, text] of texts) {
  console.log()
  console.log(`---- ${from}`)
  console.log(text.trim())
}
if (missing.length) {
  console.error(`라이선스 표시를 찾지 못한 패키지: ${missing.join(', ')}`)
  process.exit(2)
}
