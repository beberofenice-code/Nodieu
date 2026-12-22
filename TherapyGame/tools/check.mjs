// Validates every layout without rendering: counts, unique names, unknown props, bad positions.
import fs from 'fs'; import { load } from './load.mjs';
const src = fs.readFileSync(new URL('./props.js', import.meta.url), 'utf8') + fs.readFileSync(new URL('./engine.js', import.meta.url), 'utf8');
const props = new Set([...src.matchAll(/^P\.(\w+) =/gm)].map(m => m[1])); for (const m of src.match(/for \(const k of \[([^\]]+)\]\) P\[k\]/)[1].matchAll(/'(\w+)'/g)) props.add(m[1]);
const shell = new Set([...src.slice(src.indexOf('export const SHELL')).matchAll(/(?:^  |\}, |, )(\w+)\(st/gm)].map(m => m[1]));
const L = load(), names = new Map(), areas = {}; let bad = 0; const err = (s, m) => { bad++; console.log(s.n, s.name, '-', m); };
for (const s of L) { areas[s.area] = (areas[s.area] || 0) + 1; if (names.has(s.name)) err(s, 'duplicate name'); names.set(s.name, 1); if (!s.src || !s.note) { err(s, 'missing field'); continue; }
  for (const it of s.src.split(';').map(x => x.trim()).filter(Boolean)) { const m = it.match(/^(\w+)(?:\([^)]*\))?\s*(.*)$/); if (!m) { err(s, 'syntax ' + it); continue; } if (!props.has(m[1]) && !shell.has(m[1])) err(s, 'unknown ' + m[1]); } }
console.log(L.length, 'scenes', Object.keys(areas).length, 'areas', Object.entries(areas).filter(a => a[1] !== 20), bad, 'problems'); process.exit(bad || L.length !== 400 ? 1 : 0);
