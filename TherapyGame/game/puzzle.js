// The puzzle sheet: draws one puzzle, reports right and wrong answers.
import { note, play } from './sound.js';
const el = (t, c, x) => { const e = document.createElement(t); if (c) e.className = c; if (x !== undefined) e.textContent = x; return e; };
const same = (a, b) => a.length === b.length && a.every((v, i) => v === b[i]);
export function mount(box, p, done, wrong) {
  box.replaceChildren(el('p', 'ask', p.ask)); const row = el('div', 'opts'), out = el('div', 'read'), foot = el('div', 'foot'); out.setAttribute('aria-live', 'polite');
  const btn = (t, f, c = '') => { const b = el('button', c, t); b.type = 'button'; b.onclick = () => { play('tap'); f(b); }; return b; };
  const type = keys => {
    let s = ''; const show = () => { let i = 0; const f = p.f || '_'.repeat(p.a.length); out.textContent = f.replace(/_/g, () => s[i++] || '_'); }; out.classList.add('big'); show();
    const add = k => { if (s.length < p.a.length) { s += k; show(); } }, ok = () => { if (s === p.a) done(); else { s = ''; show(); wrong(); } };
    row.classList.add(p.t); for (const k of keys) row.append(btn(k, () => add(k))); foot.append(btn('Delete', () => { s = s.slice(0, -1); show(); }), btn('Try it', ok, 'go'));
    box.onkeydown = e => { const k = e.key.toUpperCase(); if (keys.includes(k)) add(k); else if (k === 'BACKSPACE') { s = s.slice(0, -1); show(); } else if (k === 'ENTER' && !(e.target instanceof HTMLButtonElement)) ok(); else return; e.stopPropagation(); };
  };
  box.onkeydown = null;
  ({
    code: () => type([...'1234567890']), word: () => type([...'ABCDEFGHIJKLMNOPQRSTUVWXYZ']),
    pick() { let s = new Set(); const one = p.a.length === 1; for (const [i, t] of p.o.entries()) { const b = btn(t, () => { if (one) { s.clear(); row.querySelectorAll('button').forEach(x => x.setAttribute('aria-pressed', 'false')); } s.has(i) ? s.delete(i) : s.add(i); b.setAttribute('aria-pressed', String(s.has(i))); }); b.setAttribute('aria-pressed', 'false'); row.append(b); } foot.append(btn('Try it', () => { const g = [...s].sort((a, b) => a - b); if (same(g, [...p.a].sort((a, b) => a - b))) done(); else if (g.length) wrong(p.say?.[g[0]]); }, 'go')); },
    order() {
      let s = []; const show = () => { out.textContent = s.length ? s.map(i => p.o[i]).join(', ') : `Choose ${p.a.length} in order.`; row.querySelectorAll('button').forEach((b, i) => b.disabled = !p.rep && s.includes(i)); };
      for (const [i, t] of p.o.entries()) row.append(btn(t, () => { if (s.length >= p.a.length) return; if (p.snd) note(p.snd[i]); s.push(i); show(); }));
      foot.append(btn('Undo', () => { s.pop(); show(); }), btn('Try it', () => { if ([p.a, ...(p.alt || [])].some(a => same(a, s))) done(); else { s = []; show(); wrong(); } }, 'go')); show();
    },
    sim() {
      let s = p.s, n = 0; const show = () => { out.textContent = p.show(s); }; const reset = () => { s = p.s; n = 0; show(); };
      for (const [t, f] of p.acts) row.append(btn(t, () => { const q = f(s); if (!q) { note(90); return; } s = q; n++; show(); if (p.goal(s)) done(); else if (p.fail?.(s) || n >= (p.max || 40)) { reset(); wrong(); } })); foot.append(btn('Start again', reset)); show();
    },
    weigh() {
      const heavy = Math.floor(Math.random() * 9), side = Array(9).fill(0); let left = 2, say = 'Tap a piece to put it left, right or away.'; const lab = ['', 'left', 'right'];
      const bs = side.map((_, i) => btn('', () => { side[i] = (side[i] + 1) % 3; show(); })); row.append(...bs); const show = () => { bs.forEach((b, i) => { b.textContent = `${i + 1} ${lab[side[i]]}`; b.dataset.side = side[i]; }); out.textContent = `${say} Weighings left: ${left}.`; };
      const w = btn('Weigh', () => { const l = side.filter(v => v === 1).length, r = side.filter(v => v === 2).length; if (!l || l !== r) say = 'Put the same number of pieces on each side.'; else if (left) { left--; say = side[heavy] === 1 ? 'The left side is heavier.' : side[heavy] === 2 ? 'The right side is heavier.' : 'Both sides are equal.'; } show(); });
      foot.append(w, btn('The left one has the poison', () => { const l = side.flatMap((v, i) => v === 1 ? [i] : []); if (l.length !== 1) { say = 'Put only the bad piece on the left.'; show(); } else if (l[0] === heavy) done(); else { wrong(); mount(box, p, done, wrong); } }, 'go')); show();
    }
  })[p.t](); box.append(out, row, foot);
}
/* The clues that are part of the puzzle text still work when a clue paper was not found, so nobody gets stuck. */
