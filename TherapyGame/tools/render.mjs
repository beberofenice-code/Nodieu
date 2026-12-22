// node render.mjs [from] [to]   needs: three@0.170.0 (THREE_DIR) and Playwright
import http from 'http'; import fs from 'fs'; import path from 'path'; import { createRequire } from 'module';
import { load } from './load.mjs';
const { chromium } = createRequire(import.meta.url)('playwright');
const here = import.meta.dirname, TD = process.env.THREE_DIR, OUT = process.env.OUT || path.join(here, '../sketches');
const srv = http.createServer((q, r) => { const u = q.url.split('?')[0], f = u.startsWith('/three/') ? path.join(TD, path.basename(u)) : path.join(here, path.basename(u)); if (!fs.existsSync(f)) { r.writeHead(404); return r.end(); } r.writeHead(200, { 'content-type': f.endsWith('js') ? 'text/javascript' : 'text/html' }); r.end(fs.readFileSync(f)); }).listen(0);
const list = load().filter(s => { const a = process.argv.slice(2); return !a.length ? 1 : a.length === 2 && !a[0].startsWith('=') ? s.n >= +a[0] && s.n <= +a[1] : a.map(x => +x.replace('=', '')).includes(s.n); });
fs.mkdirSync(OUT, { recursive: true }); let k = 0; const t0 = Date.now();
const br = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
await Promise.all([0, 1, 2, 3].map(async () => { const pg = await br.newPage(); pg.on('pageerror', e => console.log('PAGE', e.message)); pg.on('console', m => m.type() === 'error' && console.log('CON', m.text().slice(0, 600))); await pg.goto(`http://localhost:${srv.address().port}/render.html${process.env.DRAFT ? '?draft' : ''}`); await pg.waitForFunction('window.ready');
  while (k < list.length) { const s = list[k++]; const r = await pg.evaluate(([a, b, c]) => window.draw(a, b, c), [s.src, s.n, s.paper]); if (r.w.length) console.log(s.n, s.name, r.w.join(' | ')); if (r.u) fs.writeFileSync(path.join(OUT, s.id + '.webp'), Buffer.from(r.u.split(',')[1], 'base64')); } }));
await br.close(); srv.close(); console.log(list.length, 'sketches', ((Date.now() - t0) / 1000).toFixed(0) + 's');
