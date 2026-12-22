// How the Hollow Creeper hunts. One player's phone decides for everybody: the one with the lowest id in its room.
export const LURK = 0, ROAM = 1, HUNT = 2, SEARCH = 3, STUN = 4, EAT = 5;
const rand = (a, b) => a + Math.random() * (b - a);
export const fresh = () => ({ z: -1, x: 0, y: 0, r: 0, md: LURK, d: -1, c: ['', 0], q: 0 });
export class Mind {
  constructor(level, zones, boss) { this.l = level / 100; this.k = zones; this.boss = boss; this.reset(); }
  reset() { this.age = 0; this.t = 0; this.flow = null; this.ft = 0; this.goal = null; this.tg = ''; this.lost = 0; this.knows = false; this.stay = rand(10, 18); this.still = 0; this.hits = {}; this.wrongs = {}; this.sp = 0; this.rage = 0; }
  dir(a, b) { const d = (b - a + this.k) % this.k; return d === 0 ? 0 : d <= this.k / 2 ? 1 : -1; }
  gap(a, b) { const d = (b - a + this.k) % this.k; return Math.min(d, this.k - d); }
  move(c, to, dir) { c.z = to; c.d = dir > 0 ? 0 : 1; c.q++; this.flow = null; this.goal = null; this.stay = rand(9, 17) * (1 + this.l); this.lost = 0; }
  /* ps: all players still in the level. zone: the loaded zone if this phone stands in the creeper's room. */
  step(c, dt, ps, zone, anyClue, solved) {
    this.age += dt; const up = ps.filter(p => !p.down && !p.out); if (!up.length && c.md !== EAT) { return; }
    for (const p of ps) { if (this.wrongs[p.id] === undefined) this.wrongs[p.id] = p.wr; if (p.wr !== this.wrongs[p.id]) { this.wrongs[p.id] = p.wr; if (!p.down) { this.tg = p.id; this.lost = 0; c.md = HUNT; c.q++; if (c.z !== p.zi) { this.move(c, p.zi, Math.random() < .5 ? 1 : -1); } } } }
    if (c.z < 0) { if (this.age > (this.boss ? 7 : 26 - this.l * 14) || (anyClue && this.age > 5)) { c.md = ROAM; const far = [...Array(this.k).keys()].sort((a, b) => Math.min(...up.map(p => this.gap(p.zi, b))) - Math.min(...up.map(p => this.gap(p.zi, a))))[0]; this.move(c, far, 1); this.t = rand(3, 7); } return; }
    if (c.md === EAT) { this.still -= dt; if (this.still <= 0) { const v = ps.find(p => p.id === c.c[0]); c.md = ROAM; this.tg = ''; this.move(c, ((v?.zi ?? 0) + Math.ceil(this.k / 2)) % this.k, 1); this.t = rand(9, 14); } return; }
    if (!zone) {                                        // nobody is with it: it walks from room to room toward the players
      this.t -= dt; if (this.t > 0) return; const p = up.reduce((m, q) => this.gap(c.z, q.zi) < this.gap(c.z, m.zi) ? q : m), d = this.dir(c.z, p.zi); if (d) { this.move(c, (c.z + d + this.k) % this.k, d); if (c.md !== HUNT) c.md = ROAM; } this.t = rand(6, 12) * (1.1 - this.l * .5) * (solved ? .6 : 1); return;
    }
    const g = zone.g; if (c.d >= 0) { const e = zone.doors[c.d]; c.x = e.x; c.y = e.z; c.r = Math.atan2(-e.dx, -e.dz); c.d = -1; this.flow = null; this.still = .9; }
    for (const p of ps) { if (this.hits[p.id] === undefined) this.hits[p.id] = p.ht; if (p.ht !== this.hits[p.id]) { this.hits[p.id] = p.ht; if (p.zi === c.z && Math.hypot(p.x - c.x, p.z - c.y) < 2.9 && c.md !== STUN) { c.md = STUN; this.still = 4.6 - this.l * 1.4; this.tg = p.id; this.sp = 0; } } }
    this.still -= dt; if (c.md === STUN) { this.sp = 0; if (this.still <= 0) { c.md = SEARCH; this.lost = 2.5; this.goal = null; } return; } if (this.still > 0) { this.sp = 0; return; }
    const here = up.filter(p => p.zi === c.z), see = p => { const dx = p.x - c.x, dz = p.z - c.y, d = Math.hypot(dx, dz); if (p.hid) return false; const range = (6.5 + this.l * 5) * (zone.out ? 1.35 : 1) + (p.light ? 2 : 0) + (p.run ? 2 : 0); if (d > range) return false; const a = Math.abs(Math.atan2(Math.sin(Math.atan2(dx, dz) - c.r), Math.cos(Math.atan2(dx, dz) - c.r))); return (a < 1.05 || d < 2.4 || (p.run && d < 7)) && g.sees(c.x, c.y, p.x, p.z); };
    let t = up.find(p => p.id === this.tg); const dist = p => Math.hypot(p.x - c.x, p.z - c.y);
    const seen = here.filter(see).sort((a, b) => dist(a) - dist(b))[0]; if (seen && (c.md !== HUNT || !t || t.zi !== c.z || dist(seen) < dist(t) - 2)) { t = seen; this.tg = t.id; if (c.md !== HUNT) { c.md = HUNT; this.flow = null; } }
    let sp = 1.25 + this.l * .6, gx, gz;
    if (c.md === HUNT && t) {
      sp = (2.75 + this.l * .95) * (solved ? 1.08 : 1) * (this.boss ? 1.05 : 1) * (t.busy ? .55 : 1);
      if (t.zi !== c.z) { const d = this.dir(c.z, t.zi); if (this.gap(c.z, t.zi) > 1) { c.md = ROAM; } else { const e = zone.doors[d > 0 ? 1 : 0]; gx = e.x; gz = e.z; if (Math.hypot(gx - c.x, gz - c.y) < .55) { this.move(c, t.zi, d); this.t = rand(1, 2); return; } } }
      else {
        if (see(t)) { this.lost = 0; this.knows = true; this.last = [t.x, t.z]; } else { this.lost += dt; if (this.lost > 1.1 || dist(t) > 3.4) this.knows = false; } this.last ||= [t.x, t.z];
        if (t.hid && !this.knows) { if (this.lost > .4 && Math.hypot(this.last[0] - c.x, this.last[1] - c.y) < 1.1) { c.md = SEARCH; this.lost = 0; this.goal = null; } [gx, gz] = this.last; } else { gx = t.x; gz = t.z; if (this.lost > 5) { c.md = SEARCH; this.goal = null; this.lost = 0; } }
        if (dist(t) < .85 && (!t.hid || this.knows)) { c.md = EAT; c.c = [t.id, c.c[1] + 1]; c.q++; c.r = Math.atan2(t.x - c.x, t.z - c.y); this.still = 2.8; this.sp = 0; return; }
      }
    } else if (c.md === HUNT) c.md = ROAM;
    if (c.md === SEARCH || c.md === ROAM) {
      this.stay -= dt; if (c.md === SEARCH) { sp *= 1.25; this.lost += dt; if (this.lost > 7) { c.md = ROAM; this.stay = 0; this.lost = 0; } }
      if (!this.goal || Math.hypot(this.goal[0] - c.x, this.goal[1] - c.y) < .6) {
        if (this.leave) { const d = this.leave; this.leave = 0; this.move(c, (c.z + d + this.k) % this.k, d); this.t = rand(5, 10); return; }
        if (this.stay <= 0 && c.md === ROAM) { const o = up.filter(p => p.zi !== c.z), d = o.length ? this.dir(c.z, o[0].zi) : Math.random() < .5 ? 1 : -1, e = zone.doors[d > 0 ? 1 : 0]; this.goal = [e.x, e.z]; this.leave = d; } else { { // later levels: it walks closer to where somebody is
          const near = here.filter(p => !p.hid)[0]; for (let i = 0, best = 1e9; i < (near ? 1 + Math.round(this.l * 6) : 1); i++) { const q = g.at(g.free[Math.floor(Math.random() * g.free.length)]), d = near ? Math.hypot(q[0] - near.x, q[1] - near.z) : 0; if (d < best) { best = d; this.goal = q; } } } if (Math.random() < .35) this.still = rand(.6, 1.8); } this.flow = null;
      }
      [gx, gz] = this.goal;
    } else { this.leave = 0; }
    this.ft -= dt; if (!this.flow || this.ft <= 0) { this.buf = this.buf?.length === g.nx * g.nz ? this.buf : new Uint16Array(g.nx * g.nz); this.flow = g.flow(gx, gz, this.buf); this.ft = .3; }
    let i = g.cell(c.x, c.y); if (i < 0 || g.wide[i]) i = g.near(c.x, c.y); let b = i; for (const d of [1, -1, g.nx, -g.nx, g.nx + 1, g.nx - 1, -g.nx + 1, -g.nx - 1]) { const e = i + d; if (g.wide[e] || this.flow[e] >= this.flow[b]) continue; if (Math.abs(d) !== 1 && Math.abs(d) !== g.nx) { const s = d > 0 ? g.nx : -g.nx; if (g.wide[i + s] || g.wide[i + d - s]) continue; } b = e; }
    let [tx, tz] = b === i ? [gx, gz] : g.at(b); const dx = tx - c.x, dz = tz - c.y, d = Math.hypot(dx, dz); this.sp += (sp - this.sp) * Math.min(1, dt * 5); if (d > .02) { const s = Math.min(d, this.sp * dt); c.x += dx / d * s; c.y += dz / d * s; const a = Math.atan2(dx, dz) - c.r; c.r += Math.atan2(Math.sin(a), Math.cos(a)) * Math.min(1, dt * 7); }
  }
}
