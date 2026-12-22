// node missions.mjs : checks missions/missions.txt, solves the number and logic puzzles by brute force, writes ../missions.json
import { readFileSync, writeFileSync } from 'fs';
const R = new URL('..', import.meta.url), S = JSON.parse(readFileSync(new URL('scenes.json', R))), areas = [...new Set(S.map(s => s.area))];
const LETTERS = 'THENINTHCHAIRISMINE', bad = [];
const ok = (c, m) => { if (!c) bad.push(m); };
const M = readFileSync(new URL('missions/missions.txt', R), 'utf8').split('\n').filter(l => l.trim() && l[0] !== '#').map((l, i) => {
  const f = l.split(' | ').map(x => x.trim()); ok(f.length === 11, `${i + 1}: ${f.length} fields`);
  const list = x => x === '-' ? [] : x.split(', '); const area = areas[i / 5 | 0];
  return { n: i + 1, title: f[0], area, scenes: f[1].split(',').map(Number), type: f[2], level: +f[3], needs: list(f[4]), gives: list(f[5]), goal: f[6], puzzle: f[7], clues: f[8].split(' / '), solution: f[9], danger: f[10], letter: i % 5 === 4 ? LETTERS[i / 5 | 0] ?? '' : '' };
});
ok(M.length === 100, `count ${M.length}`); ok(new Set(M.map(m => m.title)).size === M.length, 'duplicate title');
const have = new Map(), used = new Set();
for (const m of M) {
  for (const x of m.needs) { ok(have.has(x), `${m.n}: needs "${x}" before it exists`); used.add(x); }
  for (const x of m.gives) { ok(!have.has(x), `${m.n}: "${x}" given twice`); have.set(x, m.n); }
  ok(m.scenes.every(s => S[s - 1]), `${m.n}: scene`); ok(m.scenes.some(s => S[s - 1]?.area === m.area), `${m.n}: no sketch from its own area`); ok(m.level >= 1 && m.level <= 5, `${m.n}: level`);
}
for (const [x, n] of have) if (!used.has(x) && n < 100) bad.push(`"${x}" from ${n} is never used`);
// brute force: each puzzle must have exactly the written answer
const perm = a => a.length ? a.flatMap((x, i) => perm(a.filter((_, j) => j !== i)).map(p => [x, ...p])) : [[]];
const pick = (a, k) => k ? a.flatMap((x, i) => pick(a.slice(i + 1), k - 1).map(p => [x, ...p])) : [[]];
const one = (n, got, want) => ok(JSON.stringify(got) === JSON.stringify([want]), `${n}: solutions ${JSON.stringify(got)}, expected ${JSON.stringify(want)}`);
const at = (p, x) => p.indexOf(x), sum = a => a.reduce((x, y) => x + y, 0), T = a => a.filter(Boolean).length, r = (a, b) => Array.from({ length: b - a + 1 }, (_, i) => a + i);
one(2, perm(['r', 'g', 'b']).filter(p => at(p, 'r') < at(p, 'b') && at(p, 'g') === 1).map(p => p.join('')), 'rgb');
one(3, r(1, 3).filter(w => T([w === 1, w !== 2, w !== 1]) === 1), 2);
one(6, perm(['y', 'b', 'w', 'r']).filter(p => p[0] === 'y' && at(p, 'w') === at(p, 'b') + 1 && Math.abs(at(p, 'r') - at(p, 'b')) > 1).map(p => p.join('')), 'ybwr');
one(9, perm([2, 3, 5, 6]).filter(p => at(p, 6) < at(p, 2) && at(p, 3) === at(p, 2) + 1 && p[3] === 5).map(p => p.join('')), '6235');
one(10, r(0, 15).filter(k => { const [a, b, c, d] = [1, 2, 4, 8].map(x => k & x ? 1 : 0); return [a + d, a + b + d, b + c + d, c].every(x => x % 2); }), 5);
one(15, perm(['rust', 'bone', 'milk', 'salt', 'rose']).filter(p => p[0] === 'rust' && p[4] === 'rose' && at(p, 'bone') < at(p, 'milk') && at(p, 'milk') < at(p, 'salt')).map(p => p.join()), 'rust,bone,milk,salt,rose');
one(18, pick([10, 20, 25, 35, 40], 3).filter(p => sum(p) === 80), [20, 25, 35]);
one(21, r(1, 12).filter(k => k + (k / 2 | 0) === 6), 4);
one(22, r(1, 6).filter(w => T([w === 2, w !== 2, w !== 5, w === 4, w === 1 || w === 6, w === 3]) === 1), 5);
one(27, r(0, 3).flatMap(a => r(0, 3 - a).flatMap(b => r(0, 3 - a - b).map(c => [a, b, c]))).filter(([a, b, c]) => 3 * a + 5 * b - 2 * c === 4), [2, 0, 1]);
one(28, perm(['Ivy', 'Rose', 'Vale']).filter(p => at(p, 'Ivy') < at(p, 'Rose') && p[0] !== 'Vale' && p[2] !== 'Rose').map(p => p.join()), 'Ivy,Rose,Vale');
one(40, perm([1, 2, 3, 4]).filter(p => p[2] === 4 && p[1] === 1 && p[0] < p[3]).map(p => p.join('')), '2143');
one(39, [[...'NEVES TAES EVIF WOR'].reverse().join('')], 'ROW FIVE SEAT SEVEN');
one(43, ['r', 'b', 'g'].filter(p => { const say = { r: p !== 'g', b: p === 'r', g: p !== 'r' }; return Object.entries(say).every(([k, t]) => t === (k !== p)); }), 'b');
one(44, [r(1, 12).filter(x => x % 3 && x % 4)], [1, 2, 5, 7, 10, 11]);
one(48, [r(0, 8).map(i => i * 4 % 9 + 1).join('')], '159483726');
one(49, [1, 2, 3].flatMap(k => pick([4, 6, 9], k)).filter(p => sum(p) === 15), [6, 9]);
one(53, perm(['violin', 'boots', 'ring']).filter(([a, b, c]) => b !== 'violin' && a !== 'ring' && a !== 'violin' && c !== 'boots' && c !== 'ring').map(p => p.join()), 'boots,ring,violin');
one(56, ['1211'.replace(/(.)\1*/g, m => m.length + m[0])], '111221');
one(58, [[12, 9, 12, 25].map(x => String.fromCharCode(64 + x)).join('')], 'LILY');
one(61, r(100, 999).filter(n => { const [a, b, c] = [...'' + n].map(Number); return !b && a + b + c === 10 && c === a + 4; }), 307);
one(62, r(0, 6).flatMap(a => r(0, 3).map(b => [a, b])).filter(([a, b]) => 3 * a + 5 * b === 19), [3, 2]);
one(66, pick([1, 3, 4, 6], 3).filter(p => sum(p) === 10), [1, 3, 6]);
one(69, r(0, 4).flatMap(a => r(0, 4 - a).map(b => [a, b, 4 - a - b])).filter(([a, b, c]) => 7 * a + 11 * b + 16 * c === 50), [1, 1, 2]);
one(75, r(1, 7).filter(s => (s - 1 + 10) % 7 + 1 === 6), 3);
one(80, ['Ada', 'Bruno', 'Carl', 'Dora', 'Emil', 'Fay', 'Gus'].filter((x, i, a) => { const b = a.filter(y => y !== x), f = b.filter(y => y.length === 4); return b.map(y => y.length).sort().join('') === '333445' && f.some(y => y[0] === 'C' && f.some(z => z !== y && /l$/.test(z))); }), 'Dora');
one(82, pick([10, 20, 25, 35, 40], 3).filter(p => sum(p) === 75), [10, 25, 40]);
const prime = n => n > 1 && r(2, n - 1).every(k => n % k); one(86, [3, 5, 8, 9].filter(n => ![n, n - 1, n + 1].some(prime)), 9);
one(94, [3, 7, 10].filter(x => 2 + x + 6 === 15 && x + 5 + 3 === 15), 7);
one(99, [LETTERS], 'THE NINTH CHAIR IS MINE'.replace(/ /g, ''));
console.log(M.length, 'missions,', bad.length, 'problems'); bad.forEach(b => console.log(' -', b));
if (bad.length) process.exit(1);
writeFileSync(new URL('missions.json', R), JSON.stringify(M));
