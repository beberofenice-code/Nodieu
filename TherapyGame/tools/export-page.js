// Runs in the browser page of the web game and turns everything into plain numbers for Godot.
import * as THREE from 'three';
import { build, make, reseed } from './engine.js';
import * as W from '../game/world.js';
import { hero, creeper } from '../game/actors.js';
import { PLAY } from '../game/levels.js';
const r3 = v => Math.round(v * 1e4) / 1e4, shapes = [], shapeId = new Map();
const b64 = u8 => { let s = ''; for (let i = 0; i < u8.length; i += 32768) s += String.fromCharCode(...u8.subarray(i, i + 32768)); return btoa(s); };
const bytes = f => new Uint8Array(f.buffer, f.byteOffset, f.byteLength);
function arrays(g) { if (!g.attributes.normal) g.computeVertexNormals(); const n = g.attributes.position.count, u = g.attributes.uv, uv = new Float32Array(n * 2); if (u) for (let i = 0; i < n; i++) { uv[i * 2] = u.getX(i); uv[i * 2 + 1] = u.getY(i); } const ix = new Int32Array(g.index ? g.index.count : n); for (let i = 0; i < ix.length; i++)ix[i] = g.index ? g.index.getX(i) : i; for (let i = 0; i + 2 < ix.length; i += 3) { const t = ix[i + 1]; ix[i + 1] = ix[i + 2]; ix[i + 2] = t; } return { p: Float32Array.from(g.attributes.position.array.slice(0, n * 3), r3), n: Float32Array.from(g.attributes.normal.array.slice(0, n * 3), r3), uv: uv.map(r3), ix }; }
const shape = (key, f) => { if (!shapeId.has(key)) { shapeId.set(key, shapes.length); shapes.push({ key, ...arrays(f()) }); } return shapeId.get(key); };
const S = (x, y, z) => new THREE.Matrix4().makeScale(x, y, z), q = (v, s = .05) => Math.round(v / s) * s;
const variant = (name, a, k) => { reseed(900 + k); let g; make(name, a).traverse(o => { if (o.isMesh) g = o.geometry; }); return g; };
let turn = 0;
/* A mesh as [shape, local scale, uv mode x, y, z, mode] or null when it has to be stored as it is. mode 0: box, 1: uv times xy */
function simple(o) {
  const g = o.geometry, p = g.parameters || {}, up = o.parent;
  switch (g.type) {
    case 'BoxGeometry': return [shape('box', () => new THREE.BoxGeometry(1, 1, 1)), S(p.width, p.height, p.depth), p.width, p.height, p.depth, 0];
    case 'CylinderGeometry': { if (p.thetaLength < 6.28 || p.openEnded && p.radiusTop > 1.2) return null; const R = Math.max(p.radiusTop, p.radiusBottom) || .001, a = q(p.radiusTop / R), b = q(p.radiusBottom / R), s = p.radialSegments, e = !!p.openEnded; return [shape(`cyl${a.toFixed(2)},${b.toFixed(2)},${s},${e}`, () => new THREE.CylinderGeometry(a, b, 1, s, 1, e)), S(R, p.height, R), Math.max(1, Math.round(p.radiusBottom * 3)), p.height / 2, 1, 1]; }
    case 'SphereGeometry': return [shape('ball', () => new THREE.SphereGeometry(1, 14, 9)), S(p.radius, p.radius, p.radius), 1, 1, 1, 1];
    case 'IcosahedronGeometry': { const k = turn++ % 4; return [shape('rock' + k, () => { const h = variant('rock', [1], k).clone(); return h; }), S(p.radius, p.radius, p.radius), p.radius, p.radius, 1, 1]; }
    case 'BufferGeometry': {
      if (g.name) return [shape('tree-' + g.name, () => g), S(1, 1, 1), 1, 1, 1, 1];
      if (up.name === 'tuft') { const [n = 26, r = 1, h = .5] = up.userData.a, k = turn++ % 6; return [shape(`tuft${n},${r},${k}`, () => variant('tuft', [n, r, 1], k)), S(1, h, 1), 1, 1, 1, 1]; }
      if (up.name === 'corn') { const [n = 12, w = 2] = up.userData.a, k = turn++ % 5; return [shape(`corn${n},${w},${k}`, () => variant('corn', [n, w], k)), S(1, 1, 1), 1, 1, 1, 1]; }
    }
  } return null;
}
function paint(m) { const c = m.color, lit = !m.isMeshBasicMaterial; return [Math.min(1, c.r), Math.min(1, c.g), Math.min(1, c.b), lit ? 1 : 0]; }
class Blob { constructor() { this.parts = []; this.n = 0; } add(t) { const o = this.n; const b = bytes(t); this.parts.push(b); this.n += b.length; const pad = (4 - this.n % 4) % 4; if (pad) { this.parts.push(new Uint8Array(pad)); this.n += pad; } return o; } out(head) { const h = new TextEncoder().encode(JSON.stringify(head)), u = new Uint8Array(4 + h.length + this.n); new DataView(u.buffer).setUint32(0, h.length, true); u.set(h, 4); let o = 4 + h.length; for (const p of this.parts) { u.set(p, o); o += p.length; } return b64(u); } }
const rawOut = (B, a) => ({ nv: a.p.length / 3, ni: a.ix.length, p: B.add(a.p), n: B.add(a.n), uv: B.add(a.uv), ix: B.add(a.ix) });
/* One mesh with vertex colours, for things that move or appear many times. */
function solid(group, root = group) { root.updateMatrixWorld(true); const inv = root.matrixWorld.clone().invert(), P = [], N = [], C = [], I = [], M = new THREE.Matrix4(), K = new THREE.Matrix3(), v = new THREE.Vector3(); let base = 0, txt = []; group.traverse(o => { if (!o.isMesh) return; if (o.material.userData.txt) { txt.push(o.material.userData.txt); return; } const a = arrays(o.geometry); M.multiplyMatrices(inv, o.matrixWorld); K.getNormalMatrix(M); const c = paint(o.material); if (o.material.map) c[0] = c[1] = c[2] = .55; for (let i = 0; i < a.p.length; i += 3) { v.fromArray(a.p, i).applyMatrix4(M); P.push(r3(v.x), r3(v.y), r3(v.z)); v.fromArray(a.n, i).applyMatrix3(K).normalize(); N.push(r3(v.x), r3(v.y), r3(v.z)); C.push(...c); } for (const i of a.ix) I.push(base + i); base += a.p.length / 3; }); return { p: new Float32Array(P), n: new Float32Array(N), c: new Float32Array(C), ix: new Int32Array(I) }; }
export function things() {
  const B = new Blob(), put = a => ({ nv: a.p.length / 3, ni: a.ix.length, p: B.add(a.p), n: B.add(a.n), c: B.add(a.c), ix: B.add(a.ix) }), head = { actors: [], props: {} };
  for (const o of [hero(0), hero(1), hero(2), creeper()]) { const J = o.userData.joints, js = {}; for (const [k, j] of Object.entries(J)) js[k] = { at: j.position.toArray(), m: put(solid(j.children[0], j.children[0])) }; head.actors.push({ scale: o.scale.x, joints: js }); }
  head.props.door = put(solid(W.doorMesh(' '))); head.props.shut = put(solid(W.doorMesh(' ', 0))); head.props.clue = put(solid(W.clueMesh())); head.props.lock = put(solid(W.lockMesh())); head.props.wardrobe = put(solid(W.hideMesh({}))); head.props.bush = put(solid(W.hideMesh({ out: 1 }))); return B.out(head);
}
export function room(scene, seed, wants) {
  const { st, root } = build(W.roomy(scene.layout), scene.n); if (/^\s*attic/.test(scene.layout)) st.attic = 1; const g = W.grid(st, root), pl = W.plan(st, g, seed, wants), B = new Blob(), by = new Map(), raw = new Map(), signs = [], M = new THREE.Matrix4(); turn = scene.n; root.updateMatrixWorld(true);
  root.traverse(o => {
    if (!o.isMesh) return; const m = o.material; if (m.userData.txt) { const [t, bg, fg, w, h, gl] = m.userData.txt; signs.push({ t, bg, fg, w: r3(w), h: r3(h), gl, m: o.matrixWorld.toArray().map(r3) }); return; }
    const c = paint(m), tx = m.map?.name || '', s = simple(o), cast = o.castShadow && c[3] ? 1 : 0;
    if (s) { M.multiplyMatrices(o.matrixWorld, s[1]); const e = M.elements, k = `${s[0]}|${tx}|${cast}`; if (!by.has(k)) by.set(k, { s: s[0], tx, cast, f: [] }); by.get(k).f.push(e[0], e[4], e[8], e[12], e[1], e[5], e[9], e[13], e[2], e[6], e[10], e[14], ...c, s[2], s[3], s[4], s[5]); }
    else { const k = `${tx}|${cast}`, a = arrays(o.geometry); if (!raw.has(k)) raw.set(k, { tx, cast, P: [], N: [], U: [], C: [], I: [] }); const R = raw.get(k), b = R.P.length / 3, v = new THREE.Vector3(), K = new THREE.Matrix3().getNormalMatrix(o.matrixWorld); for (let i = 0; i < a.p.length; i += 3) { v.fromArray(a.p, i).applyMatrix4(o.matrixWorld); R.P.push(r3(v.x), r3(v.y), r3(v.z)); v.fromArray(a.n, i).applyMatrix3(K).normalize(); R.N.push(r3(v.x), r3(v.y), r3(v.z)); R.C.push(...c); } R.U.push(...a.uv); for (const i of a.ix) R.I.push(b + i); }
  });
  const n = g.nx * g.nz, bits = new Uint8Array(n), fl = new Uint8Array(n), rf = new Uint8Array(n); for (let c = 0; c < n; c++) { const [x, z] = g.at(c); bits[c] = (g.wide[c] ? 1 : 0) | (g.solid[c] ? 2 : 0) | (g.block(x, z) ? 4 : 0); fl[c] = Math.min(255, Math.round(g.floor[c] * 200)); rf[c] = Math.max(0, Math.min(255, Math.round(g.roof(x, z) * 20))); }
  const spot = p => p && { x: r3(p.x), z: r3(p.z), ry: r3(p.ry), dx: p.dx || 0, dz: p.dz || 0 };
  const lights = st.lights.length || st.out ? st.lights : [[st.w * .08, Math.min(st.h - .5, 2.4), -st.d * .05, st.torch ? .5 : 1]]; lights.sort((a, b) => b[3] - a[3]);
  let fog = st.fog || (st.torch ? .05 : st.d > 14 ? .03 : .008); if (st.out) fog = Math.min(fog, .05) + .012;
  const head = { name: scene.name, n: scene.n, out: st.out ? 1 : 0, rain: st.rain || 0, fog, amb: st.amb ?? (st.out ? .42 : .36), sun: st.sun, paper: [1, 3, 5].map(i => parseInt(scene.paper.slice(i, i + 2), 16) / 255), lights: lights.slice(0, 4).map(l => l.map(r3)),
    grid: { x0: g.x0, x1: g.x1, z0: g.z0, z1: g.z1, nx: g.nx, nz: g.nz, bits: B.add(bits), floor: B.add(fl), roof: B.add(rf) }, doors: pl.doors.map(spot), hides: pl.hides.map(spot), clues: pl.clues.map(spot), lock: spot(pl.lock), exit: spot(pl.exit), signs,
    batches: [...by.values()].map(b => ({ s: b.s, tx: b.tx, cast: b.cast, c: b.f.length / 20, f: B.add(Float32Array.from(b.f, r3)) })), raw: [...raw.values()].map(a => ({ tx: a.tx, cast: a.cast, nv: a.P.length / 3, ni: a.I.length, p: B.add(new Float32Array(a.P)), n: B.add(new Float32Array(a.N)), uv: B.add(Float32Array.from(a.U, r3)), c: B.add(new Float32Array(a.C)), ix: B.add(new Int32Array(a.I)) })) };
  root.traverse(o => { if (o.isMesh) o.geometry.dispose(); }); return B.out(head);
}
export const shapesOut = () => shapes.map(s => { const B = new Blob(); return B.out({ key: s.key, ...rawOut(B, s) }); });
export const play = n => [].concat(PLAY[n]).map(p => { const { acts, goal, fail, show, s, ...o } = p; return acts ? { ...o, s, acts: acts.map(a => a[0]) } : o; });
