// Writes ../scenes.json (one record per line) for the gallery page.
import fs from 'fs'; import { load } from './load.mjs';
const hex = p => '#' + p.map(v => Math.round(v * 255).toString(16).padStart(2, '0')).join('');
const r = load().map(s => JSON.stringify({ n: s.n, id: s.id, area: s.area, intro: s.intro, paper: hex(s.paper), name: s.name, note: s.note, layout: s.src }));
fs.writeFileSync(new URL('../scenes.json', import.meta.url), '[\n' + r.join(',\n') + '\n]\n'); console.log(r.length);
