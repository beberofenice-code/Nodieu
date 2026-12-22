import * as THREE from 'three';
import '../tools/props.js';
import * as Look from './look.js';
import { makeZone, clueMesh, rng } from './world.js';
import { hero, creeper, CAST } from './actors.js';
import { Mind, fresh, ROAM, HUNT, SEARCH, STUN, EAT } from './creep.js';
import { PLAY } from './levels.js';
import { mount } from './puzzle.js';
import { net } from './net.js';
import * as Snd from './sound.js';

const $ = id => document.getElementById(id), lerp = (a, b, t) => a + (b - a) * t, wrap = a => Math.atan2(Math.sin(a), Math.cos(a)), clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const save = Object.assign({ max: 1, ch: 0, quiet: false, all: false }, (() => { try { return JSON.parse(localStorage.getItem('therapy.save')) || {}; } catch { return {}; } })());
const keep = () => { try { localStorage.setItem('therapy.save', JSON.stringify(save)); } catch { /* private window */ } };
save.max = clamp(save.max | 0, 1, 100); save.ch = clamp(save.ch | 0, 0, 2);

let scenes, missions, mode = 'menu', scene, cam, spot, spot2, zone = null, mind = null, cr = fresh(), crMesh, scareMesh, mates = new Map(), clues = [], parts = [];
let lv = 1, rn = 0, list = [], cl = 0, sv = 0, lives = 3, time = 0, heartT = 0, calm = 30, glimpse = null, scare = 0, blood = 0, dark = 0, fear = 0, lastCatch = 0, lastWrong = 0, tries = 0, note1 = '', noteT = 0, moving = false, started = 0, endShown = false, lastCrZone = -2, flick = 0;
const me = { id: 'me', ch: save.ch, zi: 0, x: 0, z: 0, y: 0, ry: 0, sp: 0, hid: false, down: false, light: true, run: false, busy: false, out: false, wr: 0, ht: 0, rv: null, strike: 0, cool: 0, wind: 5, t0: Date.now() + Math.random(), mesh: null, stepT: 0 };
const view = { yaw: 0, pitch: -.12, d: 2.4 }, stick = { x: 0, y: 0 }, keys = new Set();

/* ---------- which rooms belong to a level ---------- */
function rooms(n) {
  const m = missions[n - 1], a = Math.floor((n - 1) / 5), base = a * 20, used = new Set(missions.slice(a * 5, a * 5 + 5).flatMap(q => q.scenes)), spare = []; for (let i = 1; i <= 20; i++) if (!used.has(base + i)) spare.push(base + i);
  const r = rng(a * 97 + 5); for (let i = spare.length - 1; i > 0; i--) { const j = Math.floor(r() * (i + 1));[spare[i], spare[j]] = [spare[j], spare[i]]; }
  const extra = spare.filter((_, i) => i % 5 === (n - 1) % 5), own = [...new Set(m.scenes)], q = rng(n * 31); while (own.length + extra.length < 4) { const s = base + 1 + Math.floor(q() * 20); if (!own.includes(s) && !extra.includes(s)) extra.push(s); }
  const last = own.length > 1 ? [own.pop()] : []; return [own.shift(), ...extra, ...own, ...last].map(i => scenes[i - 1]);
}
const clueZones = () => { const c = missions[lv - 1].clues.length, k = list.length; return Array.from({ length: c }, (_, i) => k < 2 ? 0 : (1 + Math.floor(i * k / c) + (i % 2)) % k); };
const lockZone = () => list.length - 1;

/* ---------- people ---------- */
const flags = () => (me.hid ? 1 : 0) | (me.down ? 2 : 0) | (me.light ? 4 : 0) | (me.run ? 8 : 0) | (me.busy ? 16 : 0) | (me.out ? 32 : 0) | (mode === 'play' ? 64 : 0) | (me.strike > 0 ? 128 : 0);
const int = v => Number.isFinite(v) ? v : 0;
function peers() { // others, read with care: the data comes from other pages
  return net.others().map(o => { const q = o.presence, p = q.p, f = int(p[4]); return { id: o.peer, ch: clamp(int(q.ch), 0, 2), t0: int(q.t0) || 9e15, lv: int(q.lv), rn: int(q.rn), cl: int(q.cl), sv: int(q.sv), wr: int(q.wr), ht: int(q.ht), rv: Array.isArray(q.rv) ? q.rv : null, cr: Array.isArray(q.cr) ? q.cr : null, zi: int(p[0]), x: int(p[1]), z: int(p[2]), ry: int(p[3]), sp: int(p[5]), hid: !!(f & 1), down: !!(f & 2), light: !!(f & 4), run: !!(f & 8), busy: !!(f & 16), out: !!(f & 32), play: !!(f & 64), strike: !!(f & 128) }; });
}
let ps = [];
const team = () => ps.filter(p => p.play && p.lv === lv && p.rn === rn);
const leader = () => { me.id = net.me; return ps.every(p => p.t0 > me.t0 || (p.t0 === me.t0 && p.id > me.id)); };
const boss = () => ps.reduce((a, b) => b.t0 < a.t0 ? b : a, { t0: me.t0 });
const pub = () => net.put({ ch: me.ch, t0: me.t0, lv: mode === 'menu' ? 0 : lv, rn, cl, sv, wr: me.wr, ht: me.ht, rv: me.rv, p: [me.zi, +me.x.toFixed(2), +me.z.toFixed(2), +me.ry.toFixed(2), flags(), +me.sp.toFixed(1)] });

/* ---------- start-up ---------- */
async function boot() {
  $('go').disabled = true; [scenes, missions] = await Promise.all(['scenes.json', 'missions.json'].map(async f => { const r = await fetch(f); if (!r.ok) throw new Error(f + ' did not load'); return r.json(); }));
  Look.init($('view')); scene = new THREE.Scene(); cam = new THREE.PerspectiveCamera(64, 1, .08, 160); scene.add(cam);
  spot = new THREE.SpotLight(0xffffff, 0, 0, .56, .75, 1.15); spot2 = new THREE.SpotLight(0xffffff, 0, 0, .56, .75, 1.15); scene.add(spot, spot.target, spot2, spot2.target);
  crMesh = creeper(); crMesh.visible = false; scareMesh = creeper(); scareMesh.visible = false; scene.add(crMesh, scareMesh); size(); setHero(); menu(); $('go').disabled = false; document.body.classList.add('ready'); requestAnimationFrame(loop);
}
/* Always landscape: an upright screen gets a turned stage, and touches are turned to match. */
let turned = false; const at = e => turned ? [e.clientY, innerWidth - e.clientX] : [e.clientX, e.clientY];
function turn() { if (document.activeElement === $('codein')) return; turned = innerHeight > innerWidth; document.body.classList.toggle('turn', turned); const st = document.body.style; st.setProperty('--sw', innerHeight + 'px'); st.setProperty('--sh', innerWidth + 'px'); }
function wide() { if (!matchMedia('(pointer: coarse)').matches) return; const lock = () => window.screen.orientation?.lock?.('landscape')?.catch(() => { }); if (document.fullscreenElement) lock(); else document.documentElement.requestFullscreen?.()?.then(lock).catch(() => { }); }
function size() { turn(); cam.aspect = Look.resize(); cam.fov = cam.aspect < 1 ? 74 : 62; cam.updateProjectionMatrix(); }
function setHero() { if (me.mesh) { scene.remove(me.mesh); Look.dispose(me.mesh); } me.ch = save.ch; me.mesh = hero(me.ch); scene.add(me.mesh); }
function load(i, side) {
  if (zone) { scene.remove(zone.group); zone.free(); } for (const c of clues) if (c) { scene.remove(c); Look.dispose(c); } clues = []; const k = list.length, cz = clueZones(), mine = cz.map((z, c) => z === i ? c : -1).filter(c => c >= 0);
  zone = makeZone(list[i], lv * 131 + i * 17, { clues: mine.length, lock: i === lockZone(), exit: i === 0 }, [list[(i - 1 + k) % k].name, list[(i + 1) % k].name], lv / 100); scene.add(zone.group);
  zone.clues.forEach((c, j) => { c.k = mine[j]; const m = clueMesh(); m.position.set(c.x, c.y + .75, c.z); scene.add(m); clues.push(m); c.m = m; });
  const at = side === 'exit' ? zone.exit : zone.doors[side]; me.zi = i; put(me, at.x, at.z); for (let q = .25; q < 1.7; q += .25) { const x = at.x - at.dx * q, z = at.z - at.dz * q; if (!zone.g.open(x, z)) break; put(me, x, z); } me.ry = Math.atan2(-at.dx, -at.dz); view.yaw = clearest(me.ry + Math.PI); view.pitch = -.12; view.d = .6; mates.forEach(m => m.mesh.visible = false); glimpse = null; crMesh.visible = false; if (mind) mind.flow = null;
  Look.shadows(); $('where').textContent = zone.name;
}
/* Looks into the room, but turned so that the camera has space behind the player. */
function clearest(yaw) { let best = yaw, bd = 0; for (const o of [0, .5, -.5, 1, -1, 1.5, -1.5, 2.2, -2.2]) { const s = Math.sin(yaw + o), c = Math.cos(yaw + o); let d = 0; while (d < 2 && !zone.g.block(me.x + s * (d + .3), me.z + c * (d + .3))) d += .1; if (d >= 1.6) return yaw + o; if (d > bd) { bd = d; best = yaw + o; } } return best; }
function put(o, x, z) { o.x = x; o.z = z; o.y = zone.g.y(x, z); }

/* ---------- menu ---------- */
const screen = id => { for (const s of document.querySelectorAll('.screen')) s.hidden = s.id !== id; document.body.dataset.at = id || 'play'; };
function menu() {
  mode = 'menu'; if (zone) { scene.remove(zone.group); zone.free(); } for (const c of clues) { scene.remove(c); Look.dispose(c); } clues = []; const s = scenes[0]; list = [s]; lv = 1; crMesh.visible = scareMesh.visible = false; mates.forEach(m => m.mesh.visible = false);
  zone = makeZone({ ...s, layout: s.layout.replace('lamp -2.6,-5', 'lamp -2.6,-5; lamp 3.4,4.6') }, 1, { clues: 0 }, ['', ''], 0); zone.doors.forEach(d => { }); zone.group.children.filter(o => o.isGroup).slice(1).forEach(o => o.visible = false); scene.add(zone.group); Look.shadows();
  me.hid = me.down = me.out = me.busy = false; me.mesh.visible = true; blood = dark = fear = 0; $('go').textContent = save.max > 1 ? `Continue: level ${save.max}` : 'Play'; screen('menu'); cast(); together(); pub();
}
function cast() { for (const b of $('cast').children) b.setAttribute('aria-pressed', String(+b.dataset.i === save.ch)); $('castline').textContent = CAST[save.ch].line; }
CAST.forEach((c, i) => { const b = document.createElement('button'); b.type = 'button'; b.textContent = c.name; b.dataset.i = i; b.onclick = () => { save.ch = i; keep(); setHero(); cast(); pub(); }; $('cast').append(b); });
function levels() {
  const top = save.all ? 100 : save.max, box = $('areas'); box.replaceChildren();
  for (let a = 0; a < 20; a++) {
    const d = document.createElement('section'), im = document.createElement('img'), h = document.createElement('h3'), r = document.createElement('div'); im.src = `game/covers/${a + 1}.webp`; im.alt = ''; im.loading = 'lazy'; h.textContent = scenes[a * 20].area; r.className = 'five'; if (a * 5 + 1 > top) d.className = 'shut';
    for (let i = 1; i <= 5; i++) { const n = a * 5 + i, b = document.createElement('button'); b.type = 'button'; b.textContent = n; b.disabled = n > top; b.title = missions[n - 1].title; b.setAttribute('aria-label', `Level ${n}: ${missions[n - 1].title}`); if (n < save.max) b.className = 'done'; b.onclick = () => begin(n); r.append(b); } d.append(im, h, r); box.append(d);
  } $('all').checked = save.all; screen('levels');
}
function together() { const n = ps.length + 1; $('code').textContent = net.code || ''; $('party').hidden = !net.on; $('join').hidden = net.on; $('crew').textContent = net.on ? `${n} ${n === 1 ? 'player' : 'players'} here: ${[CAST[me.ch], ...ps.map(p => CAST[p.ch])].map(c => c.name).join(', ')}. ${leader() ? 'You choose the level.' : 'The first player chooses the level.'}` : ''; }
async function connect(code) { $('netmsg').textContent = 'Connecting...'; try { me.t0 = Date.now() + Math.random(); await net.join(code); pub(); $('netmsg').textContent = ''; } catch (e) { $('netmsg').textContent = e.message === 'offline' ? 'Playing together works when this game is open from its claude.ai link and you are signed in.' : 'Could not join. Try again.'; } together(); }
$('make').onclick = () => { const s = 'ABCDEFGHJKLMNPQRSTUVWXYZ'; connect(Array.from({ length: 4 }, () => s[Math.floor(Math.random() * s.length)]).join('')); };
$('enter').onsubmit = e => { e.preventDefault(); const c = $('codein').value.trim().toUpperCase(); if (/^[A-Z0-9]{4}$/.test(c)) connect(c); else $('netmsg').textContent = 'A code has 4 letters.'; };
$('leave').onclick = async () => { await net.leave(); ps = []; together(); };
net.watch(() => { ps = peers(); if (!$('mates').hidden) together(); });

/* ---------- a level ---------- */
function begin(n, run) {
  if (net.on && !leader() && run === undefined) { say('The first player chooses the level.'); return; } Snd.start(); lv = n; rn = run ?? Date.now() % 1e9; list = rooms(n); cl = 0; sv = 0; lives = 3; lastWrong = me.wr; me.down = me.hid = me.out = me.busy = false; me.rv = null; me.cool = 0; me.wind = CAST[me.ch].stamina; me.light = true; tries = 0; endShown = false; started = time; blood = 0; dark = 1.2; calm = 25; lastCrZone = -2;
  const m = missions[n - 1], big = m.type === 'Boss' || m.type === 'Final'; cr = fresh(); lastCatch = 0; mind = new Mind(n, list.length, big); mode = 'play'; net.put({ cr: null }); load(0, 'exit'); $('t-n').textContent = `Level ${n}`; $('t-title').textContent = m.title; $('t-goal').textContent = m.goal; $('t-note').textContent = `${list.length} rooms. ${m.clues.length} ${m.clues.length === 1 ? 'clue' : 'clues'}.${big ? ' It is already awake.' : ''}`; screen('title'); moving = true; pub(); clearTimeout(begin.t); begin.t = setTimeout(go, 5200);
}
function go() { if (mode !== 'play' || !moving) return; moving = false; clearTimeout(begin.t); screen(''); hud(); if (lv === 1) say('Find the clues, open the lock, then come back here to get out.', 7); }
$('title').onclick = go;
function hud() {
  const m = missions[lv - 1], n = m.clues.length, got = m.clues.filter((_, i) => cl >> i & 1).length; $('goal').textContent = sv ? `The way out is open: ${list[0].name}` : got < n ? `Clues ${got} of ${n}` : `Open the lock: ${list[lockZone()].name}`; $('lives').textContent = net.on ? '' : `Lives ${lives}`;
}
function say(t, s = 3.5) { note1 = t; noteT = s; $('say').textContent = t; $('say').classList.add('on'); }
function merge() { // everything the team has done counts for everybody
  let c = cl, s = sv, best = null; for (const p of team()) { c |= p.cl; s |= p.sv; if (p.cr && p.cr.length > 7 && int(p.cr[5]) > cr.q && (!best || p.cr[5] > best[5])) best = p.cr; } if (c !== cl) { say('Your team found a clue.'); cl = c; hud(); sheet(); } if (s && !sv) opened();
  if (best) { const [z, x, y, r, md, q, d, ci, cn] = best; const near = z === cr.z; Object.assign(cr, { z: int(z), tx: int(x), ty: int(y), tr: int(r), md: int(md), q: int(q), d: int(d), c: [String(ci), int(cn)] }); if (!near || d >= 0) { cr.x = cr.tx; cr.y = cr.ty; } }
}
function opened() { sv = 1; hud(); closeSheet(); say(`The lock is open. Go back to: ${list[0].name}`, 6); Snd.play('good'); if (mind) { mind.t = Math.min(mind.t, 2); } }
function solved() { tries = 0; Snd.play('good'); opened(); me.wr++; pub(); }
function complete() {
  endShown = true; mode = 'end'; const m = missions[lv - 1]; if (lv >= save.max && lv < 100) save.max = lv + 1; keep(); $('e-head').textContent = m.type === 'Boss' ? 'You beat it.' : 'You got out.'; $('e-sol').textContent = m.solution; $('e-gives').textContent = lv === 100 ? 'You leave, and you remember her.' : `You found: ${m.gives.join(', ')}`; $('e-letter').textContent = m.letter ? `A letter is written on your hand: ${m.letter}` : ''; $('next').hidden = lv >= 100; $('next').textContent = leader() ? `Level ${lv + 1}` : 'Waiting for the first player'; $('next').disabled = !leader(); $('e-gore').textContent = ''; screen('end'); Snd.play('good'); crMesh.visible = false; pub();
}
function failed() { endShown = true; mode = 'end'; $('e-head').textContent = 'It is full now.'; $('e-sol').textContent = 'The Creeper was hollow. It is not hollow any more.'; $('e-gives').textContent = ''; $('e-letter').textContent = ''; $('e-gore').textContent = `Level ${lv}: ${missions[lv - 1].title}`; $('next').hidden = false; $('next').disabled = !leader(); $('next').textContent = leader() ? 'Try again' : 'Waiting for the first player'; $('next').dataset.again = 1; screen('end'); pub(); }
$('next').onclick = () => { const again = $('next').dataset.again; delete $('next').dataset.again; begin(again ? lv : lv + 1); };
$('home').onclick = $('quit').onclick = () => { closeSheet(); delete $('next').dataset.again; $('pause').hidden = true; menu(); };

/* ---------- the puzzle sheet ---------- */
let step = 0, sheetOpen = false;
function sheet(open) {
  if (open === undefined && !sheetOpen) return; const m = missions[lv - 1]; $('s-title').textContent = m.title; $('s-text').textContent = m.puzzle; const ul = $('s-clues'); ul.replaceChildren(...m.clues.map((c, i) => { const li = document.createElement('li'), k = cl >> i & 1; li.textContent = k ? c : `Not found yet. Look in: ${list[clueZones()[i]].name}`; if (!k) li.className = 'no'; return li; }));
  if (open) { sheetOpen = true; step = 0; $('sheet').hidden = false; me.busy = true; ask(); $('sheet').scrollTop = 0; $('shut').focus(); Snd.play('paper'); }
}
function ask() { const p = [].concat(PLAY[lv]); $('s-msg').textContent = p.length > 1 ? `Part ${step + 1} of ${p.length}` : ''; $('answer').hidden = tries < 3; mount($('s-play'), p[step], () => { if (++step < p.length) { Snd.play('good'); ask(); } else solved(); }, t => { tries++; me.wr++; pub(); Snd.play('bad'); $('s-msg').textContent = (t ? t + ' ' : 'Wrong. ') + 'It heard you.'; dark = Math.max(dark, .8); $('answer').hidden = tries < 3; }); }
function closeSheet() { if (!sheetOpen) return; sheetOpen = false; me.busy = false; $('sheet').hidden = true; $('view').focus?.(); }
$('shut').onclick = closeSheet; $('answer').onclick = () => { $('s-msg').textContent = missions[lv - 1].solution; };

/* ---------- being caught, helping, fighting ---------- */
function jump(kind) { scare = kind === 'catch' ? 1.5 : .6; scareMesh.userData.kind = kind; Snd.play('scream', kind === 'catch' ? 1 : .85); navigator.vibrate?.(kind === 'catch' ? [200, 60, 300] : 120); }
function caught() {
  closeSheet(); me.hid = false; jump('catch'); Snd.play('gore'); blood = 1; splat(me.x, me.z, 26); const alone = !team().length; if (alone) { lives--; hud(); if (lives <= 0) { me.down = true; setTimeout(() => { if (mode === 'play') failed(); }, 1700); } else { me.down = true; setTimeout(() => { if (mode !== 'play') return; me.down = false; dark = 1.2; load(0, 'exit'); say(`You wake up at the start. ${lives === 1 ? 'One life left.' : `${lives} lives left.`}`, 5); }, 1700); } } else { me.down = true; say('You are down. A teammate can help you up.', 6); } pub();
}
function strike() {
  if (me.cool > 0 || me.hid || me.down || me.busy || mode !== 'play') return; me.strike = 1; me.cool = CAST[me.ch].strike; Snd.play('strike'); const d = Math.hypot(cr.x - me.x, cr.y - me.z); if (cr.z === me.zi && d < 2.5 && cr.md !== EAT) { me.ry = Math.atan2(cr.x - me.x, cr.y - me.z); me.ht++; Snd.play('hit'); splat(cr.x, cr.y, 16); say('It is hurt. Run.', 2.5); } pub();
}
function splat(x, z, n) { const y = zone.g.y(x, z); for (let i = 0; i < n; i++) { const s = .02 + Math.random() * .05, m = new THREE.Mesh(splat.g ||= new THREE.IcosahedronGeometry(1, 0), splat.m ||= Look.patch(new THREE.MeshLambertMaterial({ color: new THREE.Color(.75, .03, .03) }))); m.scale.setScalar(s); m.position.set(x, y + 1.1, z); m.userData = { v: [(Math.random() - .5) * 4, 1 + Math.random() * 3, (Math.random() - .5) * 4], y, s, t: 14 }; scene.add(m); parts.push(m); } while (parts.length > 90) scene.remove(parts.shift()); }

/* ---------- what can I do here ---------- */
let act = null, holdT = 0;
function options() {
  if (mode !== 'play' || moving || me.down || me.out || me.busy) return null; if (me.hid) return { t: 'Come out', f() { me.hid = false; Snd.play('door', .4); } }; const near = (p, r) => p && Math.hypot(p.x - me.x, p.z - me.z) < r;
  for (const p of team()) if (p.down && p.zi === me.zi && near(p, 1.6)) return { t: `Hold: help ${CAST[p.ch].name}`, hold: CAST[me.ch].fix, f() { me.rv = [p.id, Date.now()]; Snd.play('good'); pub(); } };
  for (const c of zone.clues) if (!(cl >> c.k & 1) && near(c, 1.35)) return { t: 'Read', f() { cl |= 1 << c.k; hud(); Snd.play('paper'); say(missions[lv - 1].clues[c.k], 7); pub(); if (calm <= 0 && Math.random() < .22 + lv / 400) { calm = 50; setTimeout(() => mode === 'play' && !me.down && jump('face'), 1300); } } };
  if (zone.lock && !sv && near(zone.lock, 1.5)) return { t: 'Open the lock', f() { sheet(true); } };
  if (zone.exit && near(zone.exit, 1.3)) return sv ? { t: 'Get out', f() { me.out = true; me.mesh.visible = false; Snd.play('door'); pub(); } } : null;
  let b = null, bd = 1.35; for (const d of zone.doors) { const q = Math.hypot(d.x - me.x, d.z - me.z); if (q < bd) { bd = q; b = { t: `Go to: ${d.name}`, f() { pass(d.i); } }; } } for (const h of zone.hides) { const q = Math.hypot(h.x - me.x, h.z - me.z); if (q < bd) { bd = q; b = { t: 'Hide', f() { me.hid = true; put(me, h.x, h.z); Snd.play('door', .4); say(zone.out ? 'You are in the bushes. Stay still.' : 'You are in the wardrobe. Hold your breath.', 2.5); } }; } } return b;
}
function pass(i) { if (moving) return; moving = true; Snd.play('door'); $('fade').classList.add('on'); const k = list.length, to = (me.zi + (i ? 1 : -1) + k) % k; setTimeout(() => { if (mode !== 'play') { moving = false; $('fade').classList.remove('on'); return; } load(to, i ? 0 : 1); pub(); setTimeout(() => { moving = false; $('fade').classList.remove('on'); }, 60); }, 230); }
function use() { if (act && !act.hold) act.f(); }

/* ---------- input ---------- */
const V = $('view'); const touch = new Map(); let mouse = false;
V.onpointerdown = e => { if (mode !== 'play') return; V.setPointerCapture?.(e.pointerId); const [ex, ey] = at(e), left = ex < V.clientWidth * .45 && e.pointerType !== 'mouse'; touch.set(e.pointerId, { left, x: ex, y: ey, px: ex, py: ey }); if (left) { $('knob').hidden = false; $('knob').style.transform = `translate(${ex}px,${ey}px)`; $('dot').style.transform = ''; } };
V.onpointermove = e => { const t = touch.get(e.pointerId); if (!t) return; const [ex, ey] = at(e); if (t.left) { let x = (ex - t.x) / 52, y = (ey - t.y) / 52; const l = Math.hypot(x, y); if (l > 1) { x /= l; y /= l; } stick.x = x; stick.y = y; $('dot').style.transform = `translate(${x * 34}px,${y * 34}px)`; } else { view.yaw -= (ex - t.px) * .0062; view.pitch = clamp(view.pitch - (ey - t.py) * .0045, -.75, .55); t.px = ex; t.py = ey; } };
V.onpointerup = V.onpointercancel = V.onlostpointercapture = e => { const t = touch.get(e.pointerId); touch.delete(e.pointerId); if (t?.left) { stick.x = stick.y = 0; $('knob').hidden = true; } };
const press = (id, down, up) => { const b = $(id); b.addEventListener('pointerdown', e => { e.preventDefault(); b.setPointerCapture?.(e.pointerId); down(); }); for (const t of ['pointerup', 'pointercancel', 'lostpointercapture']) b.addEventListener(t, () => up?.()); b.addEventListener('click', e => { if (e.detail === 0) { down(); if (!b.dataset.hold) up?.(); } }); b.addEventListener('contextmenu', e => e.preventDefault()); };
let holding = false, runBtn = false; press('act', () => { holding = true; use(); }, () => { holding = false; }); press('hit', strike); press('run', () => { runBtn = !runBtn; }); press('lamp', () => { me.light = !me.light; Snd.play('tap'); });
addEventListener('keydown', e => { if (e.target instanceof HTMLInputElement) return; const k = e.key.toLowerCase(); if (sheetOpen) { if (k === 'escape') closeSheet(); else $('s-play').onkeydown?.(e); return; } if (mode !== 'play') return; if (moving && (k === ' ' || k === 'enter')) { go(); return; } if (!e.repeat) { if (k === 'e') { holding = true; use(); } if (k === ' ') { e.preventDefault(); strike(); } if (k === 'f') me.light = !me.light; if (k === 'escape') pause(true); } keys.add(k); });
addEventListener('keyup', e => { const k = e.key.toLowerCase(); keys.delete(k); if (k === 'e') holding = false; }); addEventListener('blur', () => keys.clear()); addEventListener('resize', () => cam && size());
let paused = false; function pause(v) { if (mode !== 'play') return; $('pause').hidden = !v; paused = v; } $('stop').onclick = () => pause(true); $('back').onclick = () => pause(false); $('quit').addEventListener('click', () => { paused = false; });
$('go').onclick = () => { wide(); begin(save.max); }; $('codein').addEventListener('blur', () => setTimeout(() => cam && size(), 250)); $('pickl').onclick = levels; $('pal').onclick = () => { $('mates').hidden = !$('mates').hidden; together(); net.ready(); }; $('lv-back').onclick = menu; $('all').onchange = e => { save.all = e.target.checked; keep(); levels(); };
const quiet = () => { $('snd').textContent = save.quiet ? 'Sound: off' : 'Sound: on'; $('snd2').textContent = $('snd').textContent; Snd.mute(save.quiet); }; $('snd').onclick = $('snd2').onclick = () => { save.quiet = !save.quiet; keep(); quiet(); }; quiet();
document.addEventListener('visibilitychange', () => { Snd.sleep(document.hidden); if (document.hidden && !net.on) pause(true); });
$('full').onclick = () => { const d = document; if (d.fullscreenElement) d.exitFullscreen(); else d.documentElement.requestFullscreen?.()?.then(() => window.screen.orientation?.lock?.('landscape')?.catch(() => { })).catch(() => { }); };

/* ---------- every frame ---------- */
const hv = new THREE.Vector3(); let prev = 0; function loop(now) { requestAnimationFrame(loop); const raw = (now - prev) / 1000; prev = now; if (raw > 0) Look.pace(raw); frame(Math.min(.05, Math.max(0, raw)), now); }
function walk(dt) {
  let x = stick.x, y = stick.y; if (keys.has('a') || keys.has('arrowleft')) x -= 1; if (keys.has('d') || keys.has('arrowright')) x += 1; if (keys.has('w') || keys.has('arrowup')) y -= 1; if (keys.has('s') || keys.has('arrowdown')) y += 1; let l = Math.hypot(x, y); if (l > 1) { x /= l; y /= l; l = 1; }
  if (moving || me.hid || me.down || me.busy || me.out || l < .12) { l = 0; me.run = false; if (l === 0 && !keys.size) runBtn = runBtn && stick.x + stick.y !== 0; } const want = l > .3 && (runBtn || keys.has('shift')); me.run = want && me.wind > 0 && !(me.puff > 0); if (want && me.wind <= 0) { me.puff = 1.6; runBtn = false; } me.puff = Math.max(0, (me.puff || 0) - dt); me.wind = clamp(me.wind + dt * (me.run ? -1 : l ? .45 : .9), 0, CAST[me.ch].stamina);
  const sp = l * (me.run ? 4.15 : 2.35); me.sp = lerp(me.sp, sp, Math.min(1, dt * 9)); if (l) {
    const s = Math.sin(view.yaw), c = Math.cos(view.yaw), dx = (x * c + y * s) / l, dz = (-x * s + y * c) / l, m = me.sp * dt, g = zone.g; if (!g.open(me.x, me.z)) { const q = g.near(me.x, me.z); if (q >= 0) [me.x, me.z] = g.at(q); }
    if (g.open(me.x + dx * m, me.z + dz * m)) { me.x += dx * m; me.z += dz * m; } else if (Math.abs(dx) > .05 && g.open(me.x + Math.sign(dx) * m * .8, me.z)) me.x += Math.sign(dx) * m * Math.abs(dx); else if (Math.abs(dz) > .05 && g.open(me.x, me.z + Math.sign(dz) * m * .8)) me.z += Math.sign(dz) * m * Math.abs(dz);
    me.ry += wrap(Math.atan2(dx, dz) - me.ry) * Math.min(1, dt * 11); me.stepT -= dt * me.sp; if (me.stepT <= 0) { me.stepT = .95; Snd.play('step', me.run ? 1 : .5); }
  } me.y = lerp(me.y, zone.g.y(me.x, me.z), Math.min(1, dt * 12));
}
function camera(dt) {
  if (mode === 'menu') { const p = cam.aspect < 1, t = time * .12; cam.position.set((p ? .1 : -1.1) + Math.sin(t) * .25, 1.35, p ? 9.4 : 8.6); cam.lookAt((p ? .1 : -.35), p ? 1.5 : 2.05, 0); me.x = p ? .1 : .55; me.z = 5.2; me.y = 0; me.ry = .12 + Math.sin(t * 2) * .1; return; }
  const g = zone.g, hx = me.x, hz = me.z, hy = me.y + (me.down ? .7 : 1.5), cp = Math.cos(view.pitch), bx = Math.sin(view.yaw) * cp, bz = Math.cos(view.yaw) * cp, by = -Math.sin(view.pitch), sx = Math.cos(view.yaw) * .4, sz = -Math.sin(view.yaw) * .4; let d = 0; const max = zone.out ? 3.3 : 2.8;
  const ok = (x, y, z) => !g.block(x, z) && y < g.roof(x, z) - .14 && y > .25; let k = 1; if (!ok(hx + sx * 1.5, hy, hz + sz * 1.5)) k = 0; while (d < max && ok(hx + sx * k + bx * (d + .3), hy + by * d, hz + sz * k + bz * (d + .3))) d += .08; view.k = lerp(view.k ?? 1, k, Math.min(1, dt * 6)); view.d = d < view.d ? lerp(view.d, d, Math.min(1, dt * 18)) : lerp(view.d, d, Math.min(1, dt * 4));
  const shake = fear * .012 + (scare > 0 ? .05 : 0), j = () => (Math.random() - .5) * shake; cam.position.set(hx + sx * view.k + bx * view.d + j(), hy + by * view.d + j(), hz + sz * view.k + bz * view.d + j()); cam.rotation.set(view.pitch, view.yaw, j(), 'YXZ'); me.mesh.visible = !me.hid && !me.out && view.d > .5;
}
function beam(L, p, y, on) { L.intensity = on ? 24 : 0; if (!on) return; const dx = Math.sin(p.ry), dz = Math.cos(p.ry), up = p === me ? view.pitch : 0, a = p === me ? view.yaw + Math.PI : p.ry; L.position.set(p.x + dx * .3, y + 1.35, p.z + dz * .3); L.target.position.set(p.x + Math.sin(a) * 6, y + 1.1 + up * 6, p.z + Math.cos(a) * 6); }
function frame(dt, now) {
  if (!zone) return; time += dt; if (net.on) ps = peers(); else if (ps.length) ps = [];
  if (net.on && !leader()) { const b = boss(); if (b.play && b.lv && (mode === 'menu' || b.rn !== rn || (mode === 'end' && b.rn !== rn)) && scenes) { if (b.rn !== rn || mode === 'menu') begin(clamp(b.lv, 1, 100), b.rn); } }
  if (paused && !net.on) { Look.draw(scene, cam, zone, fx()); return; }
  if (mode === 'play') {
    merge(); if (!me.down && !me.hid && !me.out) walk(dt); else { me.sp = 0; walk(dt); } const t = team(), all = [me, ...t]; hunt(dt, all);
    for (const p of t) if (me.down && p.rv && p.rv[0] === me.id && p.rv[1] !== me.lastRv) { me.lastRv = p.rv[1]; me.down = false; blood = .3; say('You are up again. Run.', 3); }
    if (!endShown && !moving) { const active = all.filter(p => !p.out); if (all.some(p => p.out) && active.every(p => p.down)) complete(); else if (t.length && active.length && active.every(p => p.down)) failed(); else if (me.out && note1 !== 'w') { say('You are out. Wait for the others.', 60); note1 = 'w'; } }
    // buttons
    act = options(); const ab = $('act'); ab.hidden = !act; if (act) { if (ab.dataset.t !== act.t) { ab.dataset.t = act.t; ab.firstChild.textContent = act.t; holdT = 0; } if (act.hold) { holdT = holding ? holdT + dt : 0; ab.style.setProperty('--p', holdT / act.hold); if (holdT >= act.hold) { holdT = 0; act.f(); } } else ab.style.setProperty('--p', 0); }
    me.strike = Math.max(0, me.strike - dt * 2.6); me.cool = Math.max(0, me.cool - dt); $('hit').style.setProperty('--p', me.cool / CAST[me.ch].strike); $('run').style.setProperty('--p', 1 - me.wind / CAST[me.ch].stamina); $('run').setAttribute('aria-pressed', String(runBtn)); $('lamp').setAttribute('aria-pressed', String(me.light));
    calm -= dt; if (calm < -28 && !glimpse && cr.z !== me.zi && !me.busy && !me.hid && Math.random() < dt * .03) peek();
  }
  camera(dt); noteT -= dt; if (noteT <= 0) $('say').classList.remove('on');
  const m = me.mesh; m.position.set(me.x, me.y, me.z); m.rotation.y = me.ry; m.userData.pose(dt, me.sp, { light: me.light && mode === 'play', strike: me.strike, down: me.down, busy: me.busy });
  drawMates(dt); beam(spot, me, me.y, mode === 'play' && me.light && !me.hid && !me.out && !me.down);
  if (mode === 'play') for (const o of zone.fronts) o.m.visible = (cam.position.x - o.m.position.x) * o.nx + (cam.position.z - o.m.position.z) * o.nz > .02;
  // clues float and turn
  if (mode === 'play') for (const c of zone.clues) { c.m.visible = !(cl >> c.k & 1); c.m.position.y = c.y + .85 + Math.sin(time * 2 + c.k) * .06; c.m.rotation.y = time * 1.2; } if (zone.exit) { zone.exitOpen.visible &&= !!sv; zone.exitShut.visible &&= !sv; }
  for (let i = parts.length - 1; i >= 0; i--) { const p = parts[i], u = p.userData; if ((u.t -= dt) < 0) { scene.remove(p); parts.splice(i, 1); continue; } if (p.position.y > u.y + .012) { u.v[1] -= 11 * dt; p.position.x += u.v[0] * dt; p.position.y += u.v[1] * dt; p.position.z += u.v[2] * dt; if (p.position.y <= u.y + .012) { p.position.y = u.y + .012; p.scale.set(u.s * 2.3, .006, u.s * 2); } } }
  scares(dt); if (scare > 0) { spot.position.copy(cam.position); spot.position.y += .25; spot.target.position.copy(scareMesh.userData.head.getWorldPosition(hv)); spot.intensity = 2.6; } blood = Math.max(0, blood - dt * (me.down ? 0 : .22)); dark = Math.max(0, dark - dt * .8); if (net.on) { pub(); net.tick(now); } Look.draw(scene, cam, zone, fx());
}
const fx = () => ({ time, fear: mode === 'play' ? fear : 0, blood: Math.max(blood, me.down ? .75 : 0, !net.on && mode === 'play' && lives < 3 ? (3 - lives) * .12 : 0), dark });
function hunt(dt, all) {
  const here = all.filter(p => p.zi === cr.z && !p.out), auth = moving && !here.length ? leader() : here.length ? here.every(p => p.id >= me.id) && here.includes(me) : leader();
  if (auth && !endShown && !(moving && !net.on)) { mind.step(cr, dt, all, cr.z === me.zi && !moving ? zone : null, cl > 0, !!sv); cr.q++; net.put({ cr: [cr.z, +cr.x.toFixed(2), +cr.y.toFixed(2), +cr.r.toFixed(2), cr.md, cr.q, cr.d, cr.c[0], cr.c[1]] }); }
  else if (cr.tx !== undefined) { const k = Math.min(1, dt * 9), ox = cr.x, oy = cr.y; cr.x = lerp(cr.x, cr.tx, k); cr.y = lerp(cr.y, cr.ty, k); cr.r += wrap(cr.tr - cr.r) * k; mind.sp = Math.hypot(cr.x - ox, cr.y - oy) / Math.max(dt, .001); }
  if (cr.c[1] !== lastCatch) { lastCatch = cr.c[1]; if (cr.c[0] === me.id && cr.md === EAT && !me.down && !me.out) caught(); }
  const near = cr.z === me.zi && cr.d < 0 && !moving, d = near ? Math.hypot(cr.x - me.x, cr.y - me.z) : 99; crMesh.visible = near; if (near) { crMesh.position.set(cr.x, zone.g.y(cr.x, cr.y), cr.y); crMesh.rotation.y = cr.r; const roof = zone.g.roof(cr.x, cr.y); crMesh.scale.setScalar(Math.min(1, (roof - .1) / 2.5)); crMesh.userData.pose(dt, mind.sp, cr.md); }
  if (lastCrZone !== cr.z) { if (cr.z === me.zi && !moving) { Snd.play('door', .8); Snd.play('knock', .5); flick = 1.2; } lastCrZone = cr.z; }
  const pan = near ? Math.sin(Math.atan2(cr.x - me.x, cr.y - me.z) - view.yaw - Math.PI) * -1 : 0, close = clamp(1 - d / 14, 0, 1); hunt.s = (hunt.s ?? 1) - dt * Math.max(.5, mind.sp); if (near && hunt.s <= 0) { hunt.s = 1.25; Snd.play('heavy', close, pan); } hunt.b = (hunt.b ?? 3) - dt; if (near && hunt.b <= 0) { hunt.b = 1.6 + Math.random() * 3; Snd.play(Math.random() < .6 ? 'click' : 'breath', close, pan); }
  if (near && cr.md === HUNT && hunt.md !== HUNT && d < 12) { Snd.play('sting'); Snd.play('howl', .6, pan); } if (near && cr.md === STUN && hunt.md !== STUN) Snd.play('howl', 1, pan); hunt.md = near ? cr.md : -1;
  const adj = cr.z >= 0 && !near && list.length > 2 && mind.gap(cr.z, me.zi) === 1; const f = near ? clamp(1.15 - d / 11, .25, 1) * (cr.md === HUNT ? 1 : .75) : adj ? .14 : 0; fear = lerp(fear, f, Math.min(1, dt * 2)); Snd.mood(fear); heartT -= dt; if (heartT <= 0 && fear > .1) { heartT = lerp(1.35, .48, fear); Snd.play('heart', .25 + fear * .75); if (fear > .7) navigator.vibrate?.(18); } $('sheet').classList.toggle('near', near);
}
function peek() { const g = zone.g, f = [-Math.sin(view.yaw), -Math.cos(view.yaw)]; for (let i = 0; i < 40; i++) { const [x, z] = g.at(g.free[Math.floor(Math.random() * g.free.length)]), dx = x - me.x, dz = z - me.z, d = Math.hypot(dx, dz); if (d > 3.5 && d < 13 && (dx * f[0] + dz * f[1]) / d > .8 && g.sees(me.x, me.z, x, z)) { glimpse = { t: .75 }; scareMesh.position.set(x, g.y(x, z), z); scareMesh.scale.setScalar(Math.min(1, (g.roof(x, z) - .1) / 2.5)); scareMesh.rotation.y = Math.atan2(-dx, -dz); Snd.play('sting'); calm = 20; return; } } }
function scares(dt) {
  if (scare > 0) { scare -= dt; scareMesh.visible = true; crMesh.visible = false; const k = scareMesh.userData.kind === 'catch', j = () => (Math.random() - .5) * (k ? .05 : .03), dist = (k ? .74 - Math.min(.2, (1.5 - scare) * .4) : .62) + (scareMesh.userData.lean || 0); scareMesh.scale.setScalar(1); const s = Math.sin(view.yaw), c = Math.cos(view.yaw); view.pitch = lerp(view.pitch, 0, .3); scareMesh.position.set(cam.position.x - s * dist + j(), cam.position.y - (scareMesh.userData.high || 2.2) + j(), cam.position.z - c * dist + j()); scareMesh.rotation.set(0, view.yaw, j() * 3); scareMesh.userData.pose(dt, 0, HUNT); me.mesh.visible = false; { const h = scareMesh.userData.head.getWorldPosition(hv); scareMesh.userData.lean = clamp((h.x - scareMesh.position.x) * s + (h.z - scareMesh.position.z) * c, 0, .7); scareMesh.userData.high = clamp(h.y - scareMesh.position.y + .05, 1.8, 2.5); } if (scare <= 0) { dark = 1; scareMesh.visible = false; } }
  else if (glimpse) { glimpse.t -= dt; scareMesh.visible = true; if (glimpse.t <= 0) { glimpse = null; scareMesh.visible = false; dark = .5; } } else scareMesh.visible = false;
  flick = Math.max(0, flick - dt); const low = fear > .45 && mode === 'play' ? .72 + .28 * Math.sin(time * 3.1) * Math.sin(time * 1.7) : 1; for (const L of zone.lights) L.intensity = lerp(L.intensity, L.userData.i * low * (flick > 0 ? .35 : 1), Math.min(1, dt * 7));
}
function drawMates(dt) {
  const seen = new Set(); let best = null, bd = 99; if (mode === 'play') for (const p of team()) { seen.add(p.id); let m = mates.get(p.id); if (!m || m.ch !== p.ch) { if (m) { scene.remove(m.mesh); Look.dispose(m.mesh); } m = { mesh: hero(p.ch), ch: p.ch, x: p.x, z: p.z, ry: p.ry, st: 0, zi: p.zi }; mates.set(p.id, m); scene.add(m.mesh); } const k = m.zi !== p.zi ? 1 : Math.min(1, dt * 9); m.zi = p.zi; m.x = lerp(m.x, p.x, k); m.z = lerp(m.z, p.z, k); m.ry += wrap(p.ry - m.ry) * k; m.mesh.visible = p.zi === me.zi && !p.hid && !p.out && !moving; if (p.strike && m.st <= 0) m.st = 1; m.st = Math.max(0, m.st - dt * 2.6); m.mesh.position.set(m.x, zone.g.y(m.x, m.z), m.z); m.mesh.rotation.y = m.ry; m.mesh.userData.pose(dt, p.sp, { light: p.light, down: p.down, busy: p.busy, strike: m.st }); if (m.mesh.visible && p.light && !p.down) { const d = Math.hypot(m.x - me.x, m.z - me.z); if (d < bd) { bd = d; best = m; } } }
  for (const [id, m] of mates) if (!seen.has(id)) { scene.remove(m.mesh); Look.dispose(m.mesh); mates.delete(id); } beam(spot2, best || me, best ? zone.g.y(best.x, best.z) : 0, !!best);
}
/* For tests and for looking around while building. */
window.therapy = { me, view, save, get zone() { return zone; }, get cr() { return cr; }, get mind() { return mind; }, get list() { return list; }, get state() { return { mode, lv, cl, sv, lives, fear, moving, team: team().length, act: act?.t }; }, begin, go, pass, menu, sheet, solved, jump, put: (x, z) => put(me, x, z), use: () => use(), rooms, clueZones };
boot().catch(e => { $('go').textContent = 'Could not start'; $('fail').textContent = `The game could not start: ${e.message}`; console.error(e); });
