import { launch } from './cdp.mjs';
const B = 'http://127.0.0.1:8095', out = process.argv[2];
const p = await launch();
const text = async () => (await p.eval('document.body.innerText')).replace(/\n+/g,' | ');
for (const [n, u] of [['04-project-stockroom-rule-draft', '/#/projects/stockroom'], ['05-project-init-try-prepare', '/#/projects/init-try'], ['06-project-shop-lab', '/#/projects/shop-lab'], ['07-home-after-1440', '/'], ['08-examples-after-1440', '/#/examples']]) {
  await p.goto(B + u, 2500); await p.shot(`${out}/${n}.png`);
  console.log('==', n, (await text()).slice(0, 1500));
  console.log('overflowX', await p.eval('document.documentElement.scrollWidth > innerWidth'));
}
console.log('problems', JSON.stringify(p.problems()));
await p.close();
