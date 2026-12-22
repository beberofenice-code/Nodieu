// Jason, Merber, Ella and the Hollow Creeper. Each is a set of joints that swing.
import * as THREE from 'three';
import { G } from '../tools/engine.js';
import { fuse } from './look.js';
const E = [-1, 1];
export const CAST = [
  { id: 'jason', name: 'Jason', line: 'Red backpack. Runs longer.', stamina: 7, strike: 8, fix: 3 },
  { id: 'merber', name: 'Merber', line: 'Long coat. Strikes again sooner.', stamina: 5, strike: 5, fix: 3 },
  { id: 'ella', name: 'Ella', line: 'Red scarf. Helps others up faster.', stamina: 5, strike: 8, fix: 1.5 }
];
const joint = (parent, x, y, z, f) => { const g = new G(); f(g); const j = new THREE.Group(); j.add(fuse(g)); j.position.set(x, y, z); parent.add(j); return j; };

export function hero(k) {
  const o = new THREE.Group(), body = new THREE.Group(); o.add(body); const skin = .82, top = [.34, .5, .62][k], leg = [.2, .14, .24][k], tall = [1, 1.05, .94][k];
  const torso = joint(body, 0, .92, 0, g => {
    g.c(.19, .16, .52, 0, .02, 0, top, 12).scale.z = .68; g.c(.17, .17, .12, 0, -.06, 0, leg, 12).scale.z = .7; g.c(.055, .06, .1, 0, .53, 0, skin, 8);
    if (k === 0) { g.b(.3, .4, .17, 0, .1, -.2, 'red'); g.b(.22, .16, .06, 0, .13, -.3, 'red'); for (const e of E) g.b(.045, .42, .03, e * .11, .1, .125, 'red'); g.c(.1, .13, .09, 0, .48, -.03, top, 10); }
    if (k === 1) { g.c(.17, .3, .72, 0, -.55, 0, top, 14).scale.z = .72; g.b(.02, 1.05, .02, 0, -.5, .2, .1); for (const y of [-.1, .1, .3]) g.s(.018, .05, y, .16, .08); g.b(.16, .14, .05, -.09, .42, .11, .4, 0, 0, 25); g.b(.16, .14, .05, .09, .42, .11, .4, 0, 0, -25); }
    if (k === 2) { g.c(.1, .13, .1, 0, .48, 0, 'red', 12); g.b(.09, .42, .035, .07, .08, .15, 'red', 0, 4); g.c(.17, .27, .3, 0, -.24, 0, .2, 14).scale.z = .75; }
  });
  const head = joint(torso, 0, .66, 0, g => {
    g.s(.115, 0, .07, .01, skin, .92, 1.18, 1); for (const e of E) g.s(.014, e * .042, .085, .115, 'black'); g.b(.02, .035, .025, 0, .045, .118, skin); g.b(.045, .008, .01, 0, .005, .112, .2);
    if (k === 0) { g.s(.125, 0, .115, -.018, .09, 1, 1, 1); for (let i = 0; i < 5; i++)g.b(.05, .06, .05, -.08 + i * .04, .19, .06 - Math.abs(i - 2) * .015, .09, 0, 20, i * 14 - 28); }
    if (k === 1) { g.s(.125, 0, .12, -.02, .3, 1.02, .95, 1.02); g.c(.129, .129, .06, 0, .1, -.01, .22, 16); g.s(.03, 0, .25, -.02, .3); g.t(.036, .006, -.044, .085, .12, .06); g.t(.036, .006, .044, .085, .12, .06); }
    if (k === 2) { g.s(.13, 0, .1, -.025, .07, 1.02, 1.1, 1); g.b(.23, .36, .09, 0, -.24, -.085, .07); for (const e of E) g.b(.045, .26, .1, e * .11, -.12, 0, .07); }
  });
  const arms = E.map(e => joint(torso, e * .225, .47, 0, g => { g.s(.062, 0, 0, 0, top); g.c(.055, .042, .3, 0, -.3, 0, top, 9); g.c(.042, .035, .24, 0, -.54, 0, k === 0 ? skin : top, 9); g.s(.042, 0, -.57, .005, skin, .8, 1.2, 1); if (e > 0) { g.c(.024, .03, .2, 0, -.62, .06, .15, 9, 90); g.c(.036, .03, .03, 0, -.535, .175, 'dim', 10, 90); } }));
  const legs = E.map(e => joint(body, e * .085, .9, 0, g => { g.c(.08, .062, .46, 0, -.46, 0, leg, 9); g.c(.06, .045, .42, 0, -.86, 0, leg, 9); g.b(.1, .08, .25, 0, -.9, .045, k === 2 ? .1 : .3); }));
  o.userData.joints = { torso, head, arm0: arms[0], arm1: arms[1], leg0: legs[0], leg1: legs[1] }; o.scale.setScalar(tall); let ph = 0, lie = 0;
  o.userData.pose = (dt, speed, s = {}) => {
    ph += dt * (3 + speed * 2.6); const a = Math.min(1, speed / 2) * (.45 + speed * .07), sw = Math.sin(ph) * a; legs[0].rotation.x = sw; legs[1].rotation.x = -sw; arms[0].rotation.x = -sw * .9; arms[1].rotation.x = s.light ? -1.15 + sw * .15 : sw * .9;
    for (const [i, e] of E.entries()) arms[i].rotation.z = e * .09; body.position.y = Math.abs(Math.cos(ph)) * a * .06; torso.rotation.x = speed > 3 ? .2 : .04; torso.rotation.y = sw * .2; head.rotation.y = -sw * .15 + Math.sin(ph * .13) * .1;
    if (s.strike > 0) { arms[1].rotation.x = -2.7 + (1 - s.strike) * 3; torso.rotation.y = .7 - (1 - s.strike) * 1.3; }
    if (s.busy) { arms[0].rotation.x = arms[1].rotation.x = -1; torso.rotation.x = .25; }
    lie += ((s.down ? 1 : 0) - lie) * Math.min(1, dt * 7); body.rotation.x = -1.5 * lie; body.position.y += .16 * lie; if (s.down) { arms[0].rotation.z = -.8; arms[1].rotation.z = .5 + Math.sin(performance.now() / 600) * .15; }
  };
  return o;
}

/* The Hollow Creeper: thin and too tall. Ribs with nothing inside but a red light, and a pale face with a hole in it. */
export function creeper() {
  const o = new THREE.Group(), body = new THREE.Group(); o.add(body);
  const torso = joint(body, 0, 1.2, 0, g => {
    g.c(.05, .05, .75, 0, 0, -.08, 'black', 8); for (let i = 0; i < 6; i++) { const r = .15 + .05 * Math.sin(i / 5 * 3.1), k = g.t(r, .014, 0, .12 + i * .1, 0, .16, 80); k.scale.y = .75; } g.s(.05, 0, .38, 0, 'redglow', 1, 1.7, 1); g.c(.13, .09, .14, 0, -.08, 0, 'black', 10); g.b(.52, .06, .1, 0, .72, -.03, 'black');
    for (let i = 0; i < 9; i++)g.b(.05, .3 + (i * 37 % 7) * .06, .012, -.24 + i * .06, .1 - (i * 37 % 7) * .03, -.12, .1, 0, 6, (i % 3 - 1) * 8); g.c(.03, .045, .24, 0, .74, .02, 'black', 8, 16);
  });
  const head = joint(torso, 0, 1.02, .08, g => { g.s(.15, 0, .06, -.03, .06, .95, 1.35, 1); g.s(.135, 0, .05, .03, .85, .9, 1.4, .95); g.s(.082, 0, .02, .108, 'black', 1, 1.75, .8); for (const e of E) { g.s(.02, e * .055, .15, .125, 'black', 1, 1.8, .7); g.b(.007, .13, .006, e * .055, .0, .148, 'red', 0, -6); } for (let i = 0; i < 6; i++)g.b(.01, .05, .01, -.045 + i * .018, i % 2 ? .1 : -.13, .15, .9); });
  const arms = E.map(e => joint(torso, e * .27, .72, 0, g => { g.s(.05, 0, 0, 0, 'black'); g.c(.034, .026, .62, 0, -.62, 0, 'black', 7); g.s(.036, 0, -.62, 0, 'black'); g.c(.026, .02, .58, 0, -1.18, .07, 'black', 7, -8); for (let i = 0; i < 4; i++)g.c(.012, .001, .27, -.04 + i * .027, -1.44, .15, .6, 5, -14 - i * 3, (i - 1.5) * 9); }));
  const legs = E.map(e => joint(body, e * .09, 1.18, 0, g => { g.c(.05, .034, .6, 0, -.6, .02, 'black', 7, 6); g.s(.045, 0, -.6, .04, 'black'); g.c(.034, .024, .58, 0, -1.16, 0, 'black', 7, -5); g.b(.07, .04, .26, 0, -1.18, .06, 'black'); }));
  let ph = 0, hold = 0, acc = 0; o.userData.head = head; o.userData.joints = { torso, head, arm0: arms[0], arm1: arms[1], leg0: legs[0], leg1: legs[1] };
  o.userData.pose = (dt, speed, md) => { // moves in steps, like a broken film
    acc += dt; if (acc < .085) return; const d = acc; acc = 0; ph += d * (2.2 + speed * 2.1); const a = Math.min(1, speed) * .62, sw = Math.sin(ph) * a, j = () => (Math.random() - .5) * .09; legs[0].rotation.x = sw + j(); legs[1].rotation.x = -sw + j();
    const reach = md === 2 || md === 5 ? 1 : 0; hold += (reach - hold) * .4; for (const [i, e] of E.entries()) { arms[i].rotation.x = -hold * 1.35 + (i ? sw : -sw) * .6 * (1 - hold * .6) + j(); arms[i].rotation.z = e * (.1 + hold * .12) + j(); }
    torso.rotation.x = .16 + hold * .22 + j() * .5; torso.rotation.z = j() * .6; head.rotation.z = Math.sin(ph * .37) * .3 + j(); head.rotation.x = -hold * .28 + (md === 4 ? .9 : 0); head.rotation.y = md === 1 || md === 3 ? Math.sin(ph * .5) * .8 : j();
    body.position.y = md === 4 ? -.55 : 0; body.rotation.x = md === 4 ? .35 : 0; if (md === 4) { legs[0].rotation.x = -1; legs[1].rotation.x = .5; }
  };
  return o;
}
