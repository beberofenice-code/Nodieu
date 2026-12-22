// Turns a sketch layout into a place to walk in: merged meshes, a floor grid, doors, hiding places and clue spots.
import * as THREE from 'three';
import { build, G, make } from '../tools/engine.js';
import { fuse, dispose } from './look.js';
export const C = .25;                                   // grid cell in metres
export const rng = s => () => { s |= 0; s = s + 0x6D2B79F5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const V = new THREE.Vector3();

export function grid(st, root) {
  const out = st.out, x0 = out ? (st.street ? -8 : -15) : -st.w / 2, x1 = -x0, z0 = out ? -24 : -st.d / 2, z1 = out ? 9 : st.d / 2, nx = Math.round((x1 - x0) / C), nz = Math.round((z1 - z0) / C);
  const solid = new Uint8Array(nx * nz), floor = new Float32Array(nx * nz), high = new Uint8Array(nx * nz), g = { x0, x1, z0, z1, nx, nz, solid, floor };
  g.roof = (x, z) => {                                 // height of the ceiling above a point
    if (out) return 9; if (st.cave) { const k = (x - st.cave(z)) / (st.w * .37); return Math.abs(k) >= 1 ? 0 : st.h * .72 * Math.sqrt(1 - k * k); }
    if (st.torch) { const r = st.w / 2; return Math.abs(x) >= r ? 0 : r * .6 + Math.sqrt(r * r - x * x); }
    if (st.attic) return .7 + (st.h - .7) * (1 - Math.abs(x) / (st.w / 2)); return st.h;
  };
  const cell = (x, z) => { const i = Math.floor((x - x0) / C), j = Math.floor((z - z0) / C); return i < 0 || j < 0 || i >= nx || j >= nz ? -1 : j * nx + i; }; g.cell = cell;
  const inv = new THREE.Matrix4(), box = new THREE.Box3();
  root.updateMatrixWorld(true);
  for (const p of root.children) {
    if (p.isMesh) continue;                            // the shell itself: walls come from the bounds
    p.traverse(o => {
      if (!o.isMesh) return; const ge = o.geometry, ty = ge.type; if (ty === 'TubeGeometry' || ty === 'TorusGeometry' || ty === 'PlaneGeometry' || ty === 'ShapeGeometry') return;
      if (ty === 'BufferGeometry') {                   // trees, corn: only the parts at body height
        const q = ge.attributes.position; for (let i = 0; i < q.count; i += 2) { V.fromBufferAttribute(q, i).applyMatrix4(o.matrixWorld); if (V.y > .65 && V.y < 2) { const c = cell(V.x, V.z); if (c >= 0) { if (V.y < 1.4) solid[c] = 1; else high[c] = 1; } } } return;
      }
      let b; if (ty === 'IcosahedronGeometry') { const r = ge.parameters.radius * .85; b = new THREE.Box3(new THREE.Vector3(-r, -r * .7, -r), new THREE.Vector3(r, r * .7, r)); } else { if (!ge.boundingBox) ge.computeBoundingBox(); b = ge.boundingBox; }
      box.copy(b).applyMatrix4(o.matrixWorld); if (box.min.y > 1.9 || box.max.y < .09 || box.max.x < x0 || box.min.x > x1 || box.max.z < z0 || box.min.z > z1) return;
      const low = box.max.y <= .62 && (box.max.x - box.min.x) * (box.max.z - box.min.z) > .35; inv.copy(o.matrixWorld).invert(); const round = ty === 'CylinderGeometry' || ty === 'SphereGeometry';
      const i0 = Math.max(0, Math.floor((box.min.x - x0) / C)), i1 = Math.min(nx - 1, Math.floor((box.max.x - x0) / C)), j0 = Math.max(0, Math.floor((box.min.z - z0) / C)), j1 = Math.min(nz - 1, Math.floor((box.max.z - z0) / C));
      const thin = Math.min(box.max.x - box.min.x, box.max.z - box.min.z) < C * 1.5;
      for (let j = j0; j <= j1; j++)for (let i = i0; i <= i1; i++) {
        const c = j * nx + i, x = x0 + (i + .5) * C, z = z0 + (j + .5) * C;
        if (low) { V.set(x, (box.min.y + box.max.y) / 2, z).applyMatrix4(inv); if (b.containsPoint(V)) floor[c] = Math.max(floor[c], box.max.y); continue; }
        if (box.max.y > 1.5) { V.set(x, Math.min(1.7, box.max.y - .02), z).applyMatrix4(inv); if (b.distanceToPoint(V) < C * .4) high[c] = 1; }
        if (solid[c] || box.min.y > 1.45) continue;
        for (const y of [.7, 1.2]) { if (y < box.min.y || y > box.max.y) { if (!(box.max.y < .7 && box.max.y > .3)) continue; } V.set(x, Math.min(y, box.max.y - .02), z).applyMatrix4(inv); if (thin ? b.distanceToPoint(V) < C * .55 : b.containsPoint(V) && (!round || V.x * V.x + V.z * V.z < (b.max.x + .1) ** 2)) { solid[c] = 1; break; } }
      }
    });
  }
  // The body has a width: grow every solid cell by one, and keep off the walls.
  const wide = g.wide = new Uint8Array(nx * nz);
  for (let j = 0; j < nz; j++)for (let i = 0; i < nx; i++) {
    const x = x0 + (i + .5) * C, z = z0 + (j + .5) * C; let s = i < 1 || j < 1 || i >= nx - 1 || j >= nz - 1 || g.roof(x - .2, z) < 1.75 || g.roof(x + .2, z) < 1.75;
    for (const [a, b] of [[0, 0], [1, 0], [-1, 0], [0, 1], [0, -1]]) if (!s && solid[(j + b) * nx + i + a]) s = true; wide[j * nx + i] = s ? 1 : 0;
  }
  // Keep only the largest connected floor.
  const seen = new Int32Array(nx * nz).fill(-1); let best = -1, bn = 0, id = 0; const q = new Int32Array(nx * nz);
  for (let s = 0; s < nx * nz; s++) { if (wide[s] || seen[s] >= 0) continue; let a = 0, b = 1; q[0] = s; seen[s] = id; while (a < b) { const c = q[a++]; for (const d of [1, -1, nx, -nx]) { const e = c + d; if (!wide[e] && seen[e] < 0) { seen[e] = id; q[b++] = e; } } } if (b > bn) { bn = b; best = id; } id++; }
  g.free = []; for (let s = 0; s < nx * nz; s++) { if (seen[s] !== best) wide[s] = 1; else g.free.push(s); }
  g.at = c => [x0 + (c % nx + .5) * C, z0 + (Math.floor(c / nx) + .5) * C];
  g.open = (x, z) => { const c = cell(x, z); return c >= 0 && !wide[c]; };
  g.tall = (x, z) => { const c = cell(x, z); return c < 0 || solid[c]; };
  g.block = (x, z) => { const c = cell(x, z); return c < 0 ? !out || x < x0 - 3 || x > x1 + 3 || z < z0 - 3 || z > z1 + 3 : high[c]; };
  g.y = (x, z) => { const c = cell(x, z); return c < 0 ? 0 : floor[c]; };
  g.sees = (ax, az, bx, bz) => { const d = Math.hypot(bx - ax, bz - az), n = Math.ceil(d / .2); for (let i = 1; i < n; i++) if (g.tall(ax + (bx - ax) * i / n, az + (bz - az) * i / n)) return false; return true; };
  g.flow = (x, z, into) => {                           // steps to a point from everywhere
    const f = into || new Uint16Array(nx * nz); f.fill(65535); let s = cell(x, z); if (s < 0 || wide[s]) s = g.near(x, z); if (s < 0) return f; let a = 0, b = 1; q[0] = s; f[s] = 0;
    while (a < b) { const c = q[a++]; for (const d of [1, -1, nx, -nx]) { const e = c + d; if (!wide[e] && f[e] === 65535) { f[e] = f[c] + 1; q[b++] = e; } } } return f;
  };
  g.near = (x, z) => { let r = -1, m = 1e9; for (const c of g.free) { const [a, b] = g.at(c), d = (a - x) ** 2 + (b - z) ** 2; if (d < m) { m = d; r = c; } } return r; };
  return g;
}

/* Finds places: two doors far apart, then hiding places, clue spots and the lock, all reachable. */
export function plan(st, g, seed, wants, fixed) {      // fixed: doors that are already in the walls
  const r = rng(seed), used = [], far = (x, z, m) => used.every(u => Math.hypot(u.x - x, u.z - z) > m), wall = [];
  for (const c of g.free) {
    const [x, z] = g.at(c), i = c % g.nx, j = Math.floor(c / g.nx); let dir = null, m = 1e9;
    for (const [dx, dz] of [[0, -1], [0, 1], [-1, 0], [1, 0]]) { let k = 0; while (k < 3 && !g.wide[(j + dz * (k + 1)) * g.nx + i + dx * (k + 1)]) k++; if (k < 1 && k < m) { const o = g.wide[c - dx - dz * g.nx] || g.wide[c + dz + dx * g.nx] || g.wide[c - dz - dx * g.nx]; if (!o) { m = k; dir = [dx, dz]; } } }
    if (dir) { const e = Math.min(x - g.x0, g.x1 - x, z - g.z0, g.z1 - z) < .5; wall.push({ x, z, ry: Math.atan2(-dir[0], -dir[1]), dx: dir[0], dz: dir[1], e }); }
  }
  const all = wall.length ? wall : g.free.map(c => { const [x, z] = g.at(c); return { x, z, ry: 0, dx: 0, dz: -1 }; });
  const edges = all.filter(w => w.e), pool = edges.length > 8 ? edges : all; const doors = []; if (fixed) { doors.push(...fixed); used.push(...fixed); } let a = pool[Math.floor(r() * pool.length)];
  const farthest = p => pool.reduce((m, w) => { const d = Math.hypot(w.x - p.x, w.z - p.z) * (.85 + r() * .3); return d > m[0] ? [d, w] : m; }, [-1, p])[1]; if (!fixed) { a = farthest(a); const b = farthest(a); doors.push(a, b); used.push(a, b); }
  const take = (list, m) => { for (let q = m; q > .3; q *= .75) { const l = list.filter(w => far(w.x, w.z, q)); if (l.length) { const w = l[Math.floor(r() * l.length)]; used.push(w); return w; } } return list[Math.floor(r() * list.length)]; };
  const out = { doors, hides: [], clues: [], lock: null, exit: null }; const n = g.free.length * C * C;
  if (wants.exit) out.exit = take(pool, 4);
  if (wants.lock) out.lock = take(fixed ? pool : all, 3);
  for (let i = 0; i < (n > 60 ? 3 : n > 18 ? 2 : 1); i++)out.hides.push(take(st.out ? g.free.map(c => { const [x, z] = g.at(c); return { x, z, ry: r() * 6 }; }) : fixed ? pool : all, 3));
  for (let i = 0; i < wants.clues; i++) { const w = take(g.free.map(c => { const [x, z] = g.at(c); return { x, z, ry: r() * 6 }; }), 3); out.clues.push(w); }
  return out;
}

/* A door with a sign and a line of light under it. */
export function doorMesh(name, open = 1) {
  const g = new G(); g.sub('door', 0, 0, 0); g.b(.9, .03, .05, 0, .02, .09, open ? 'glow' : 'redglow'); g.txt(name, 1.3, .24, 0, 2.38, .07, '#16181c', open ? '#f1ede0' : '#e2432f', 1); g.children.at(-1).material.userData.own = 1; g.children.at(-1).material.color.setScalar(1.5); return fuse(g);
}
export function clueMesh() { const g = new G(); g.b(.3, .008, .4, 0, 0, 0, 'glow', 0, 24); for (let i = 0; i < 4; i++)g.b(.2, .012, .018, 0, .02 + (1.5 - i) * -.026, (i - 1.5) * .07, 'black', 0, 24); return fuse(g); }
export function lockMesh() { const g = new G(); g.sub('console'); g.b(.5, .3, .04, 0, 1.55, 0, .25); g.b(.42, .22, .02, 0, 1.59, .03, 'redglow'); g.c(.03, .03, .4, 0, 1.2, 0, .2); return fuse(g); }
export function hideMesh(st) { const g = new G(); if (st.out) { for (const [x, z, s] of [[0, 0, 1.5], [.7, .3, 1.2], [-.7, .2, 1.25]]) g.sub('bush', x, z, x * 90, 0, s); } else g.sub('wardrobe'); return fuse(g); }

/* Rooms were drawn for one picture. To walk and hide in them, the smaller ones get wider and longer; wall props move along. */
export const roomy = l => l.replace(/^(\s*room\()([\d.]+),([\d.]+)/, (_, a, w, d) => a + (+w < 10 ? +w + 2 : w) + ',' + (+d < 10 ? +d + 2 : d));
export function makeZone(scene, seed, wants, doorNames, tier) {
  const { st, root } = build(roomy(scene.layout), scene.n); if (/^\s*attic/.test(scene.layout)) st.attic = 1;
  const g = grid(st, root), pl = plan(st, g, seed, wants), group = new THREE.Group(), z = { n: scene.n, name: scene.name, st, g, pl, group, out: !!st.out, rain: st.rain, paper: [1, 3, 5].map(i => parseInt(scene.paper.slice(i, i + 2), 16) / 255), lights: [], fronts: [] };
  root.traverse(o => { if (o.isMesh && o.material.map && !o.material.userData.inked && o.material.emissiveMap) o.material.userData.own = 1; });
  z.fog = st.fog || (st.torch ? .05 : st.d > 14 ? .03 : .008); if (z.out) z.fog = Math.min(z.fog, .05) + .012; group.add(fuse(root, true));
  root.traverse(o => { if (o.isMesh && !o.geometry.userData.keep) o.geometry.dispose(); });
  z.doors = pl.doors.map((p, i) => { const m = doorMesh(doorNames[i]); const o = Math.min(.1, 0) + .2; m.position.set(p.x + p.dx * o, g.y(p.x, p.z), p.z + p.dz * o); m.rotation.y = p.ry; group.add(m); z.fronts.push({ m, nx: -p.dx, nz: -p.dz }); return { ...p, i, name: doorNames[i] }; });
  z.hides = pl.hides.map(p => { const m = hideMesh(st); m.position.set(p.x + (p.dx || 0) * .05, g.y(p.x, p.z), p.z + (p.dz || 0) * .05); m.rotation.y = p.ry; group.add(m); return { ...p, m }; });
  if (pl.lock) { const m = lockMesh(); m.position.set(pl.lock.x + pl.lock.dx * .12, g.y(pl.lock.x, pl.lock.z), pl.lock.z + pl.lock.dz * .12); m.rotation.y = pl.lock.ry; group.add(m); z.lock = pl.lock; z.lock.m = m; }
  z.clues = pl.clues.map(p => ({ ...p, y: g.y(p.x, p.z) }));
  if (pl.exit) { z.exit = pl.exit; z.exitShut = doorMesh('LOCKED', 0); z.exitOpen = doorMesh('WAY OUT', 1); for (const m of [z.exitShut, z.exitOpen]) { m.position.set(pl.exit.x + pl.exit.dx * .2, g.y(pl.exit.x, pl.exit.z), pl.exit.z + pl.exit.dz * .2); m.rotation.y = pl.exit.ry; group.add(m); z.fronts.push({ m, nx: -pl.exit.dx, nz: -pl.exit.dz }); } }
  // Lights. The number is always the same so that the phone compiles the shaders only once for inside and once for outside.
  const hemi = new THREE.HemisphereLight(0xffffff, z.out ? 0x555555 : 0x777777, (st.amb ?? (z.out ? .42 : .36)) * (1 - .15 * tier)); group.add(hemi);
  if (z.out) { const L = new THREE.DirectionalLight(0xffffff, 1.05 * st.sun); L.position.set(-14, 26, -24); L.target.position.set(0, 0, -7); L.castShadow = true; L.shadow.mapSize.set(1024, 1024); Object.assign(L.shadow.camera, { left: -26, right: 26, top: 26, bottom: -26, far: 90 }); L.shadow.bias = -.002; L.shadow.normalBias = .06; group.add(L, L.target); z.moonDir = new THREE.Vector3(-.42, .42, -.8).normalize(); z.moonR = 30; }
  else if (!st.lights.length) st.lights.push([st.w * .08, Math.min(st.h - .5, 2.4), -st.d * .05, st.torch ? .5 : 1]);
  st.lights.sort((a, b) => b[3] - a[3]); for (let i = 0; i < 4; i++) { const q = st.lights[i], L = new THREE.PointLight(0xffffff, 0, 0, 1.25); if (q) { L.position.set(q[0], q[1], q[2]); L.userData.i = q[3] * (z.out ? 9 : 5.2) * (1 - .15 * tier); } else L.userData.i = 0; L.intensity = L.userData.i; if (!i && !z.out) { L.castShadow = true; L.shadow.mapSize.setScalar(512); L.shadow.bias = -.004; L.shadow.normalBias = .05; L.shadow.camera.near = .12; } group.add(L); z.lights.push(L); }
  z.area = g.free.length * C * C; z.free = () => dispose(group); return z;
}
