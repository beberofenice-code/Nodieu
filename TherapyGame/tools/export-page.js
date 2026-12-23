// Runs in the browser page of the web game and turns everything into plain numbers for Godot.
import * as THREE from 'three';
import { build, make, reseed, P } from './engine.js';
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
/* ---------- buildings ----------
   A level is one building: the street with the front door, a hallway with one door for every room, and the rooms.
   Every room has one door, in its wall, back to the hallway. Places under the open sky get the back wall of the building. */
const names = { h: 'house', f: 'flat', t: 'tent', r: 'rock' };
P.facade = (g, m = 'brick', fl = 2, w = 9, roof = 'f', sign = '') => { // the front wall stands on z = 0, the door goes in the middle
  const h = 3.3 * fl, d = 5; g.b(w, h, d, 0, 0, -d / 2, m); if (names[roof] === 'house') g.roof(w + .7, w * .32, d + .7, 0, h, -d / 2); else if (names[roof] === 'tent') for (let i = 0; i < 3; i++) g.b(w * (1 - i * .3), .9, d * (1 - i * .25), 0, h + i * .9, -d / 2, 'cloth'); else if (names[roof] === 'rock') for (let i = 0; i < 9; i++) g.sub('rock', (i - 4) * w / 8, -1.5 - i % 3, i * 50, h - .8 + (i % 2) * .5, 1, 1.5); else { g.b(w + .4, .35, d + .4, 0, h, -d / 2, .4); }
  for (let f = 0; f < fl; f++) for (let x = 1.9; x < w / 2 - .6; x += 1.7) for (const e of [-1, 1]) { const on = (f * 7 + Math.round(x * 10) + (e > 0 ? 3 : 0)) % 5 === 0; g.b(1.06, 1.36, .06, e * x, f * 3.3 + 1, .02, .3); g.b(.86, 1.16, .06, e * x, f * 3.3 + 1.1, .04, on ? 'dim' : 'black'); g.b(.05, 1.16, .05, e * x, f * 3.3 + 1.1, .07, .3); }
  if (sign) { g.b(Math.min(w - .4, 6.4), .95, .12, 0, 2.95, .06, .2); g.txt(sign, Math.min(w - .6, 6.2), .8, 0, 3.42, .14, '#08090b', '#ffffff', 1); }
  g.b(.1, .12, .3, 1, 2.2, .15, .15); g.s(.12, 1, 2.12, .3, 'glow'); g.l(1, 2.2, 1, .7); if (!sign) return; g.b(.1, .12, .3, -1, 2.2, .15, .15); g.s(.12, -1, 2.12, .3, 'glow'); g.b(2.2, .06, 1.1, 0, 0, .55, 'stone');
};
/* A big clock that stopped at 3:07, the answer of level 1. */
P.stopclock = g => { g.c(.5, .5, .06, 0, 1.5, 0, .2, 28, 90); g.c(.44, .44, .03, 0, 1.515, .04, .95, 28, 90); for (let i = 0; i < 12; i++) { const a = i * Math.PI / 6; g.b(.03, i % 3 ? .05 : .1, .01, Math.sin(a) * .37, 1.53 + Math.cos(a) * .37 - (i % 3 ? .025 : .05), .07, 'black', 0, 0, -i * 30); } for (const [deg, len, w] of [[93.5, .21, .05], [42, .32, .03]]) { const a = deg * Math.PI / 180; g.b(w, len, .012, Math.sin(a) * len / 2, 1.53 + Math.cos(a) * len / 2 - len / 2, .085, 'black', 0, 0, -deg); } };
/* The open front door: light from the hallway, and the door standing inwards at the side. */
P.entrance = g => { g.b(1.5, 2.42, .1, 0, 0, 0, .2); g.b(1.2, 2.2, .06, 0, 0, .04, 'glow'); g.b(.08, 2.2, .75, -.62, 0, .4, 'wood', -14); g.b(1.5, .05, 1.2, 0, 0, .6, 'stone'); g.l(0, 1.5, 1.3, 1.1); };
/* Level 1 happens completely inside the Therapy Center. */
export const change = { 1: { rooms: { 'Front gates': 'Reception desk', 'Main building at night': 'Waiting room' }, goal: 'The front door of the Therapy Center locks behind you. Find the way out.', clues: ['Scratched on the wall: "I came when it stopped."', 'The big clock in the entrance hall has stopped. Look at its hands.'], solution: 'Set the lock to 3:07, the time on the stopped clock in the entrance hall.' } };
const B1 = [ // sign, wall, floors, width, roof, street in front, hall: floor, wall, lamp, end wall, between the doors
  ['THERAPY CENTER', 'plaster', 3, 13, 'f', 'out(grass,.018); path(2.4,0,cobble); ifence(8) -9,3 9,3; lamp -3,1 3,-3; tree(7) -11,-4 11,-6; bench 5,-3.6', 'check', 'plaster', 'fluor', 'stopclock B0 @.3', 'chair'],
  ['TREATMENT BASEMENT', 'concrete', 2, 11, 'f', 'out(asphalt,.024); lamp 4,0; dump -6,-3.6; ambul 7,-1,60; barrier(DANGER) -3.4,1,15; blood(.6) 1.6,-2', 'tile', 'tile', 'fluor', 'poster(SILENCE) B0 @1.3', 'iv'],
  ['KITCHENS', 'brick', 2, 10, 'f', 'out(cobble,.02); lamp -4,0; crate 4,-4.6; barrel 5,-4; bags -4.6,-4.4; can -3.4,-4.6', 'tile', 'plaster', 'bulb', 'pic B0 @1.4', 'crate'],
  ['RESTAURANTS', 'brick', 2, 12, 'f', 'street(8); lamp -4.6,2 4.6,-3; car 3,3,180; bench -5,-3.6', 'check', 'paper', 'pend', 'menu B0', 'chair'],
  ['MARROW HOUSE', 'siding', 3, 11, 'h', 'out(grass,.022); path(2,0,cobble); oldtree -8,-2 9,-4; lamp 3,2; ifence(6) -8,5 8,5', 'planks', 'paper', 'chand', 'gclock B0', 'chair'],
  ['THE HAUNTED HOUSE', 'wood', 2, 10, 'h', 'out(grass,.028); path(1.8,0); tree(7) -7,-3 8,-2 -9,3; fence(6) -7,4 7,4; lamp 3.4,0', 'planks', 'wood', 'bulb', 'mirror B0', 'chair'],
  ['TOWN HALL', 'stone', 3, 12, 'f', 'street(8); lamp -4.6,1 4.6,-3; car -3,3; bench 5,-3.6; row(L,shop,2,12,0,8); row(R,shop,2,12,2,8)', 'check', 'stone', 'pend', 'clock B0 @1.5', 'bench'],
  ['SHOPPING ARCADE', 'brick', 2, 12, 'f', 'street(8); lamp -4.6,1; car 3,2,180; can 4.8,-4; bags -5,-4; neon(OPEN) 4,-5.8,0 @2.4', 'tile', 'brick', 'fluor', 'poster(CLOSED) B0 @1.3', 'crate'],
  ['FOREST LODGE', 'wood', 1, 9, 'h', 'out(grass,.03); path(1.8,.3); trees(40,6); lantern 2,-4.4; log 5,0,30; stump -4,1', 'planks', 'wood', 'bulb', 'fireplace B0', 'stump'],
  ['SWAMP STATION', 'corr', 1, 9, 'h', 'out(mud,.028); amb(.75); path(1.8,.2); reeds -5,0 6,1 5,-3; trees(26,7,trunk); lantern -2,-4.4; barrel 4,-4.8', 'planks', 'wood', 'bulb', 'net B0', 'barrel'],
  ['CHURCH HOUSE', 'stone', 2, 10, 'h', 'out(grass,.026); path(2,0,cobble); tomb -4,0 -6,2 5,1 6.5,-2; grave -4.6,3 4.4,4; angel -4.6,-3.6; tree(7) 9,-4; lamp 3,2', 'stone', 'stone', 'chand', 'icross B0 @1.2', 'candles'],
  ['RAVENHILL SCHOOL', 'brick', 3, 13, 'f', 'out(asphalt,.02); lamp -4,1 5,-2; bike 4,-4.4; bench -5,-4; tree(6) 10,-1 -10,0; bus 9,4,70', 'check', 'plaster', 'fluor', 'clock B0 @1.5', 'lockers(2)'],
  ['GRAND MARROW HOTEL', 'brick', 4, 12, 'f', 'street(8); lamp -4.6,1 4.6,-3; car 3,3,180; luggage -3,-4.6', 'carpet', 'paper', 'chand', 'gclock B0', 'armchair'],
  ['SMILE CARNIVAL', 'cloth', 2, 11, 't', 'out(dirt,.022); path(2.2,0); ferris 13,-18; lamp -3.6,1 3.6,-2; stallc(TOYS) -7,-1,50; clown 8.5,-3,-30', 'dirt', 'cloth', 'bulb', 'mirror B0', 'crate'],
  ['HARROW FARM', 'siding', 2, 10, 'h', 'out(grass,.022); path(2,.2); hay 5,-3 6,-1; silo 11,-10; windmill -12,-12; fence(6) -7,4 7,4; lantern 2,-4.6', 'planks', 'wood', 'bulb', 'pic B0 @1.4', 'chair'],
  ['METRO STATION', 'tile', 2, 11, 'f', 'street(8,.03); lamp -4.6,1; barrier(DANGER) 3,0,-15; manhole -1,2; can 4.6,-4.6', 'concrete', 'tile', 'fluor', 'sign(NO EXIT) B0 @1.6', 'bench'],
  ['MERCY MINE', 'rock', 2, 12, 'r', 'out(dirt,.028); path(2,.2); cart 4,-3,20; rock -5,-3 -6,0 6,1; lantern 2,-4.6; crate -3.4,-4.6', 'dirt', 'timber', 'bulb', 'lantern B0', 'barrel'],
  ['RAILWAY WORKS', 'brick', 3, 13, 'f', 'out(concrete,.024); lamp -4,1 5,-3; barrel 4,-4.6 4.8,-4.4; crate -4,-4.6; wagon 12,3,80', 'concrete', 'brick', 'fluor', 'clock B0 @1.5', 'crate'],
  ['HARBOUR HOUSE', 'siding', 2, 10, 'h', 'out(cobble,.03); lamp -3.6,1; anchor 4,-4; barrel -4,-4.6 -4.8,-4.2; lighthouse 16,-22; boat -7,1,60', 'planks', 'siding', 'pend', 'net B0', 'barrel'],
  ['THE OTHER THERAPY', 'plaster', 3, 12, 'f', 'out(snow,.03); path(2,.6,check); chair 4,0,200 -5,1,30; lamp -3,0', 'check', 'plaster', 'fluor', 'mirror B0', 'chair']];
const wall = b => b[1] === 'cloth' ? 'cloth' : b[1], inside = { timber: 'wood' };
const doorAt = (x, z, dx, dz, px, pz) => ({ x, z, dx, dz, px, pz, ry: Math.atan2(-dx, -dz) });
const strip = l => l.replace(/(^|;)\s*(door|ddoor|sdoor|ajar|lit|doorway)\b[^;]*/g, '');
export function yard(area, paper) { const b = B1[area]; return pack({ n: 900 + area, name: b[0], paper, layout: `${b[5]}; facade(${b[1]},${b[2]},${b[3]},${b[4]},${b[0]}) 0,-6; entrance 0,-5.95` }, 1, {}, () => [doorAt(0, -5.4, 0, -1, 0, -5.93)], { start: { x: -1.5, z: 4.5 }, hides: [] }); }
export function hall(area, k, paper) {
  const b = B1[area], w = 4.8, side = Math.ceil(k / 2), len = 5.6 + 3.4 * (side - 1), h = b[8] === 'chand' ? 3.8 : 3.1, wl = inside[b[7]] || b[7], z = i => len / 2 - 2.5 - 3.4 * i, D = []; for (let i = 0; i < k; i++) { const e = i % 2 ? 1 : -1, q = z(i >> 1); D.push(doorAt(e * (w / 2 - .55), q, e, 0, e * (w / 2 - .06), q)); } D.push(doorAt(0, len / 2 - .55, 0, 1, 0, len / 2 - .06));
  let l = `room(${w},${len},${h},${b[6]},${wl}); ${b[9]}`; for (let i = 0; i < side; i++) { l += `; ${b[8]}(${h}) 0,${z(i).toFixed(2)}`; if (i) l += `; ${b[10]} L${(z(i) + 1.7).toFixed(2)}; ${b[10]} R${(z(i) + 1.7).toFixed(2)}`; }
  return pack({ n: 950 + area, name: 'Hallway', paper, layout: l }, area * 7 + k, {}, () => D, { hides: [-1, 1].map(e => ({ x: e * (w / 2 - .8), z: -len / 2 + .55, ry: 0, dx: 0, dz: 0 })) });
}
/* The place for the door of a room: in the wall behind the camera of the sketch, where nothing stands. */
function clear(g, x, zw) { let bad = 0; for (let z = zw - .3; z > zw - 1.9; z -= .25) for (let a = -.6; a <= .61; a += .3) { if (!g.open(x + a, z) && z < zw - .45) bad += Math.abs(a) < .4 ? 3 : 1; if (g.block(x + a, z)) bad += 2; } return bad; }
function spot(g, zw, lim, step) { let best = null, m = 1e9; for (let x = 0; x <= lim; x += step) for (const e of x ? [1, -1] : [1]) { const s = clear(g, e * x, zw) + x * .15; if (s < m) { m = s; best = e * x; } } return [best, m]; }
function sideSpot(g, st) { let best = null, m = 1e9; for (const e of [-1, 1]) for (let z = -st.d / 2 + .9; z < st.d / 2 - .8; z += .25) { let s = 0; const xw = e * st.w / 2; for (let a = -.6; a <= .61; a += .3) for (let q = .3; q < 1.6; q += .25) { if (!g.open(xw - e * q, z + a) && q > .45) s += 2; if (g.block(xw - e * q, z + a)) s += 2; } if (s < m) { m = s; best = [e, z]; } } return [best, m]; }
export function room(scene, seed, wants, area) {
  const b = B1[area], layout = strip(scene.layout), s = { ...scene, layout }, t = /^\s*(\w+)/.exec(layout)[1], pre = build(W.roomy(layout), scene.n), st = pre.st; if (t === 'attic') st.attic = 1; const g = W.grid(st, pre.root); pre.root.traverse(o => { if (o.isMesh) o.geometry.dispose(); });
  if (st.out) { const zw = 7.4, [x] = spot(g, zw, st.street ? 3 : 7, .5); s.layout = `${layout}; facade(${wall(b)},1,6.4,${b[4]}) ${x},${zw},180`; return pack(s, seed, wants, () => [doorAt(x, zw - .6, 0, 1, x, zw - .07)], { scene: scene.name }); }
  if (t === 'cave' || t === 'tunnel') { const zw = st.d / 2 - 1; s.layout = `${layout}; wall(${(st.w + 3).toFixed(1)},${(st.h + 2).toFixed(1)},${t === 'cave' ? 'stone' : 'brick'},.3) 0,${zw}`; const [x] = spot(g, zw - .2, t === 'cave' ? 1.4 : .5, .25); return pack(s, seed, wants, () => [doorAt(x, zw - .7, 0, 1, x, zw - .22)]); }
  const [x, m] = spot(g, st.d / 2, t === 'attic' ? .6 : st.w / 2 - .85, .25), [q, m2] = t === 'attic' ? [0, 99] : sideSpot(g, st); return pack(s, seed, wants, () => m <= m2 + 3 ? [doorAt(x, st.d / 2 - .55, 0, 1, x, st.d / 2 - .06)] : [doorAt(q[0] * (st.w / 2 - .55), q[1], q[0], 0, q[0] * (st.w / 2 - .06), q[1])]);
}
export const menu = scene => pack(scene, 1, { clues: 0 });
function pack(scene, seed, wants, fixed, more = {}) {
  const { st, root, warn } = build(more.scene || !fixed || /^\s*room\(4\.8/.test(scene.layout) ? scene.layout : W.roomy(scene.layout), scene.n); if (warn.length) throw new Error(`${scene.name}: ${warn}`); if (/^\s*attic/.test(scene.layout)) st.attic = 1; const g = W.grid(st, root), doors = fixed?.().map(d => { const c = g.near(d.x, d.z), [x, z] = g.at(c); return { ...d, x, z }; }), pl = W.plan(st, g, seed, { clues: 0, ...wants }, doors), B = new Blob(), by = new Map(), raw = new Map(), signs = [], M = new THREE.Matrix4(); if (more.hides) pl.hides = more.hides; turn = scene.n; root.updateMatrixWorld(true);
  root.traverse(o => {
    if (!o.isMesh) return; const m = o.material; if (m.userData.txt) { const [t, bg, fg, w, h, gl] = m.userData.txt; signs.push({ t, bg, fg, w: r3(w), h: r3(h), gl, m: o.matrixWorld.toArray().map(r3) }); return; }
    const c = paint(m), tx = m.map?.name || '', s = simple(o), cast = o.castShadow && c[3] ? 1 : 0;
    if (s) { M.multiplyMatrices(o.matrixWorld, s[1]); const e = M.elements, k = `${s[0]}|${tx}|${cast}`; if (!by.has(k)) by.set(k, { s: s[0], tx, cast, f: [] }); by.get(k).f.push(e[0], e[4], e[8], e[12], e[1], e[5], e[9], e[13], e[2], e[6], e[10], e[14], ...c, s[2], s[3], s[4], s[5]); }
    else { const k = `${tx}|${cast}`, a = arrays(o.geometry); if (!raw.has(k)) raw.set(k, { tx, cast, P: [], N: [], U: [], C: [], I: [] }); const R = raw.get(k), b = R.P.length / 3, v = new THREE.Vector3(), K = new THREE.Matrix3().getNormalMatrix(o.matrixWorld); for (let i = 0; i < a.p.length; i += 3) { v.fromArray(a.p, i).applyMatrix4(o.matrixWorld); R.P.push(r3(v.x), r3(v.y), r3(v.z)); v.fromArray(a.n, i).applyMatrix3(K).normalize(); R.N.push(r3(v.x), r3(v.y), r3(v.z)); R.C.push(...c); } R.U.push(...a.uv); for (const i of a.ix) R.I.push(b + i); }
  });
  const n = g.nx * g.nz, bits = new Uint8Array(n), fl = new Uint8Array(n), rf = new Uint8Array(n); for (let c = 0; c < n; c++) { const [x, z] = g.at(c); bits[c] = (g.wide[c] ? 1 : 0) | (g.solid[c] ? 2 : 0) | (g.block(x, z) ? 4 : 0); fl[c] = Math.min(255, Math.round(g.floor[c] * 200)); rf[c] = Math.max(0, Math.min(255, Math.round(g.roof(x, z) * 20))); }
  const spot = p => p && { x: r3(p.x), z: r3(p.z), ry: r3(p.ry), dx: p.dx || 0, dz: p.dz || 0, ...(p.px !== undefined && { px: r3(p.px), pz: r3(p.pz) }) };
  const lights = st.lights.length || st.out ? st.lights : [[st.w * .08, Math.min(st.h - .5, 2.4), -st.d * .05, st.torch ? .5 : 1]]; lights.sort((a, b) => b[3] - a[3]);
  let fog = st.fog || (st.torch ? .05 : st.d > 14 ? .03 : .008); if (st.out) fog = Math.min(fog, .05) + .012;
  const head = { name: scene.name, n: scene.n, out: st.out ? 1 : 0, rain: st.rain || 0, fog, amb: st.amb ?? (st.out ? .42 : .36), sun: st.sun, paper: [1, 3, 5].map(i => parseInt(scene.paper.slice(i, i + 2), 16) / 255), lights: lights.slice(0, 4).map(l => l.map(r3)),
    grid: { x0: g.x0, x1: g.x1, z0: g.z0, z1: g.z1, nx: g.nx, nz: g.nz, bits: B.add(bits), floor: B.add(fl), roof: B.add(rf) }, doors: pl.doors.map(spot), hides: pl.hides.map(spot), clues: pl.clues.map(spot), lock: spot(pl.lock), start: more.start || null, signs,
    batches: [...by.values()].map(b => ({ s: b.s, tx: b.tx, cast: b.cast, c: b.f.length / 20, f: B.add(Float32Array.from(b.f, r3)) })), raw: [...raw.values()].map(a => ({ tx: a.tx, cast: a.cast, nv: a.P.length / 3, ni: a.I.length, p: B.add(new Float32Array(a.P)), n: B.add(new Float32Array(a.N)), uv: B.add(Float32Array.from(a.U, r3)), c: B.add(new Float32Array(a.C)), ix: B.add(new Int32Array(a.I)) })) };
  root.traverse(o => { if (o.isMesh) o.geometry.dispose(); }); return B.out(head);
}
export const shapesOut = () => shapes.map(s => { const B = new Blob(); return B.out({ key: s.key, ...rawOut(B, s) }); });
export const play = n => [].concat(PLAY[n]).map(p => { const { acts, goal, fail, show, s, ...o } = p; return acts ? { ...o, s, acts: acts.map(a => a[0]) } : o; });
