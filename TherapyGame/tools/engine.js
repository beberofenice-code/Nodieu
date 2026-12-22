// Therapy sketch engine: builds a 3D scene from a one-line layout and draws it as an ink sketch.
// Units are metres. Props stand on the floor at their origin and face +z.
import * as THREE from 'three';
export const W = 1200, H = 750;
const DRAFT = typeof location !== 'undefined' && location.search.includes('draft'), SS = DRAFT ? 1 : 2;
let seed = 1;
export const reseed = n => { seed = (n * 7919 + 13) >>> 0; };
export const R = (a = 1, b) => { seed = (seed * 1664525 + 1013904223) >>> 0; const u = ((seed >>> 8) & 0xffff) / 65536; return b === undefined ? u * a : a + u * (b - a); };
export const pick = a => a[Math.floor(R() * a.length)];
// Runs f with its own seed, so that filling a cache never changes the random numbers of a scene.
export const apart = (key, f) => { const s = seed; seed = [...String(key)].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7); const r = f(); seed = s; return r; };
const rad = d => d * Math.PI / 180;

/* ---------- surface textures (each covers 2 x 2 m) ---------- */
const texCache = {}, matCache = {};
function tex(name) {
  if (texCache[name]) return texCache[name];
  const save = seed; seed = 4242 + name.length * 77 + name.charCodeAt(0);
  const c = document.createElement('canvas'); c.width = c.height = 512; const x = c.getContext('2d');
  const base = { planks: 150, siding: 175, brick: 135, stone: 130, cobble: 110, tile: 195, check: 200, paper: 165, plaster: 185, concrete: 150, shingle: 95, asphalt: 95, dirt: 105, grass: 90, wood: 140, metal: 150, corr: 150, water: 120, rock: 105, padded: 205, rust: 120, hedge: 70, carpet: 120, mud: 85, snow: 225, cloth: 170 }[name] ?? 150;
  const g = v => `rgb(${v},${v},${v})`; x.fillStyle = g(base); x.fillRect(0, 0, 512, 512); x.lineCap = 'round';
  const line = (a, b, d, e, v = 40, w = 3) => { x.strokeStyle = g(v); x.lineWidth = w; x.beginPath(); x.moveTo(a, b); x.lineTo(d, e); x.stroke(); };
  const crack = (n, v = 50) => { for (let i = 0; i < n; i++) { let a = R(512), b = R(512), t = R(6.3); x.strokeStyle = g(v); x.lineWidth = 2; x.beginPath(); x.moveTo(a, b); for (let k = 0; k < 9; k++) { t += R(-.7, .7); a += Math.cos(t) * 22; b += Math.sin(t) * 22; x.lineTo(a, b); } x.stroke(); } };
  const blot = (n, v, r = 60, al = .25) => { for (let i = 0; i < n; i++) { x.globalAlpha = al; x.fillStyle = g(v); x.beginPath(); x.ellipse(R(512), R(512), R(8, r), R(8, r), R(3), 0, 7); x.fill(); x.globalAlpha = 1; } };
  const dash = (n, v, l, ang, j = .3, w = 2) => { for (let i = 0; i < n; i++) { const a = R(512), b = R(512), t = ang + R(-j, j); line(a, b, a + Math.cos(t) * l, b + Math.sin(t) * l, v, w); } };
  const rows = (rh, bw, off, v = 45, w = 4) => { for (let r = 0; r * rh < 512; r++) { line(0, r * rh, 512, r * rh, v, w); for (let k = 0; k <= 512 / bw; k++) { const a = k * bw + (r % 2 ? off : 0); x.fillStyle = g(base + R(-28, 22)); x.fillRect(a + 2, r * rh + 2, bw - 4, rh - 4); line(a, r * rh, a, r * rh + rh, v, w); } } };
  const cells = (n, v) => { for (let i = 0; i < n; i++)for (let j = 0; j < n; j++) { const s = 512 / n; x.fillStyle = g(base + R(-25, 30)); x.strokeStyle = g(v); x.lineWidth = 4; x.beginPath(); const cx = (i + .5 + (j % 2 ? .5 : 0)) * s, cy = (j + .5) * s; for (const q of [0, -512]) { for (let k = 0; k < 9; k++) { const t = k / 8 * 6.283, rr = s * .47 * (k % 8 ? R(.82, 1.05) : 1); x[k ? 'lineTo' : 'moveTo'](cx + q + Math.cos(t) * rr, cy + Math.sin(t) * rr); } } x.fill(); x.stroke(); } };
  ({
    planks() { for (let i = 0; i < 8; i++) { x.fillStyle = g(base + R(-25, 20)); x.fillRect(i * 64, 0, 64, 512); line(i * 64, 0, i * 64, 512, 30, 4); const y = R(512); line(i * 64, y, i * 64 + 64, y, 30, 4); } dash(60, 105, 70, 1.57, .03); },
    siding() { for (let i = 0; i < 11; i++) line(0, i * 46.5, 512, i * 46.5, 60, 4); dash(26, 120, 60, 0, .03); blot(5, 90); },
    brick() { rows(42.67, 128, 64); blot(5, 60); }, stone() { rows(128, 256, 128, 45, 5); crack(4); blot(6, 80); },
    cobble() { cells(8, 40); }, tile() { rows(128, 128, 0, 95, 4); crack(3); blot(4, 110); },
    check() { for (let i = 0; i < 4; i++)for (let j = 0; j < 4; j++) { x.fillStyle = g((i + j) % 2 ? 75 : 205); x.fillRect(i * 128, j * 128, 128, 128); } crack(3); blot(4, 70); },
    paper() { for (let i = 0; i < 8; i++) { line(i * 64, 0, i * 64, 512, 115, 3); for (let j = 0; j < 6; j++) { x.strokeStyle = g(110); x.lineWidth = 3; x.beginPath(); x.ellipse(i * 64 + 32, j * 85 + (i % 2) * 42, 9, 20, 0, 0, 7); x.stroke(); } } blot(7, 85, 80); },
    plaster() { crack(6, 90); blot(9, 110, 90); }, concrete() { crack(5, 70); blot(12, 90, 70); dash(60, 110, 4, 0, 3); },
    shingle() { rows(42.67, 64, 32, 35, 4); }, asphalt() { crack(7, 45); dash(260, 70, 3, 0, 3); blot(6, 60, 80); },
    dirt() { dash(220, 60, 9, 0, .7); blot(12, 70, 50); }, mud() { dash(160, 45, 22, 0, .4); blot(9, 140, 45, .2); },
    grass() { dash(700, 35, 20, -1.57, .5); dash(200, 135, 18, -1.57, .5); }, wood() { for (let i = 0; i < 6; i++) line(i * 85, 0, i * 85, 512, 50, 3); dash(120, 95, 80, 1.57, .05); },
    metal() { line(0, 0, 512, 0, 60, 4); line(0, 0, 0, 512, 60, 4); blot(5, 105, 60); }, corr() { for (let i = 0; i < 16; i++) line(i * 32, 0, i * 32, 512, 75, 6); blot(7, 80, 60); },
    water() { dash(130, 60, 80, 0, .03, 3); dash(60, 215, 60, 0, .03, 3); }, rock() { crack(14, 45); blot(12, 60, 70); dash(120, 60, 16, .8, .5); },
    padded() { for (let i = 0; i < 4; i++) { line(i * 128, 0, i * 128, 512, 95, 5); line(0, i * 128, 512, i * 128, 95, 5); for (let j = 0; j < 4; j++) { x.fillStyle = g(60); x.beginPath(); x.arc(i * 128 + 64, j * 128 + 64, 7, 0, 7); x.fill(); } } blot(4, 130); },
    rust() { blot(26, 70, 60); blot(10, 170, 40); dash(60, 70, 50, 1.57, .05); }, hedge() { dash(900, 30, 12, 0, 3); dash(250, 125, 10, 0, 3); },
    carpet() { for (let i = 0; i < 4; i++)for (let j = 0; j < 4; j++) { x.strokeStyle = g(65); x.lineWidth = 6; x.strokeRect(i * 128 + 22, j * 128 + 22, 84, 84); x.strokeStyle = g(170); x.strokeRect(i * 128 + 46, j * 128 + 46, 36, 36); } },
    snow() { dash(60, 170, 22, 0, .3); }, cloth() { dash(70, 105, 90, 1.5, .15); blot(4, 110); }
  }[name] ?? (() => { }))();
  seed = save; const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.anisotropy = 8; t.name = name; return texCache[name] = t;
}
function mat(m) {
  if (m && m.isMaterial) return m;
  if (matCache[m]) return matCache[m];
  const D = THREE.DoubleSide, L = (c, o) => new THREE.MeshLambertMaterial({ color: c, side: D, ...o }), B = c => new THREE.MeshBasicMaterial({ color: c, side: D });
  let r;
  if (typeof m === 'number') r = L(new THREE.Color(m, m, m));
  else if (m === 'glow') r = B(new THREE.Color(5, 5, 5)); else if (m === 'dim') r = B(new THREE.Color(1.5, 1.5, 1.5)); else if (m === 'pane') r = B(new THREE.Color(.85, .85, .85));
  else if (m === 'red') r = L(new THREE.Color(.75, .03, .03)); else if (m === 'redglow') r = B(new THREE.Color(3, .12, .1)); else if (m === 'black') r = B(new THREE.Color(.012, .012, .012));
  else r = L(new THREE.Color(1, 1, 1), { map: tex(m) });
  return matCache[m] = r;
}
function textMat(t, bg, fg, w, h, glow) {
  const c = document.createElement('canvas'); c.width = 1024; c.height = Math.max(64, Math.round(1024 * h / w)); const x = c.getContext('2d');
  x.fillStyle = bg; x.fillRect(0, 0, c.width, c.height); x.fillStyle = fg; x.textAlign = 'center'; x.textBaseline = 'middle';
  const ls = String(t).split('/'); let fs = c.height / ls.length * .78; x.font = `bold ${fs}px serif`; const mw = Math.max(...ls.map(l => x.measureText(l).width)); if (mw > c.width * .9) fs *= c.width * .9 / mw; x.font = `bold ${fs}px serif`;
  ls.forEach((l, i) => x.fillText(l, c.width / 2, c.height * (i + .5) / ls.length + fs * .04));
  const tx = new THREE.CanvasTexture(c); tx.anisotropy = 8; const M = glow ? THREE.MeshBasicMaterial : THREE.MeshLambertMaterial; const m = new M({ map: tx, side: THREE.DoubleSide, transparent: false }); if (!glow) { m.emissive.setScalar(.42); m.emissiveMap = tx; } if (bg === 'transparent') { m.alphaTest = .4; m.userData.cut = 1; } if (glow) m.color.setScalar(3); m.userData.txt = [String(t), bg, fg, w, h, glow ? 1 : 0]; return m;
}

/* ---------- geometry helper group ---------- */
function boxUV(g, w, h, d) { const u = g.attributes.uv, s = [[d, h], [d, h], [w, d], [w, d], [w, h], [w, h]]; for (let f = 0; f < 6; f++)for (let i = 0; i < 4; i++) { const k = f * 4 + i; u.setXY(k, u.getX(k) * s[f][0] / 2, u.getY(k) * s[f][1] / 2); } return g; }
export class G extends THREE.Group {
  constructor() { super(); this.lights = []; }
  m(geo, m, x, y, z, rx = 0, ry = 0, rz = 0) { const k = new THREE.Mesh(geo, mat(m)); k.position.set(x, y, z); k.rotation.set(rad(rx), rad(ry), rad(rz)); k.castShadow = !['glow', 'dim', 'redglow', 'pane'].includes(m); k.receiveShadow = true; this.add(k); return k; }
  b(w, h, d, x = 0, y = 0, z = 0, m = .55, ry = 0, rx = 0, rz = 0) { return this.m(boxUV(new THREE.BoxGeometry(w, h, d), w, h, d), m, x, y + h / 2, z, rx, ry, rz); }
  c(r1, r2, h, x = 0, y = 0, z = 0, m = .55, seg = 14, rx = 0, rz = 0) { const g = new THREE.CylinderGeometry(r1, r2, h, seg); const u = g.attributes.uv; for (let i = 0; i < u.count; i++)u.setXY(i, u.getX(i) * Math.max(1, Math.round(r2 * 3)), u.getY(i) * h / 2); return this.m(g, m, x, y + h / 2, z, rx, 0, rz); }
  s(r, x = 0, y = 0, z = 0, m = .55, sx = 1, sy = 1, sz = 1) { const k = this.m(new THREE.SphereGeometry(r, 18, 12), m, x, y, z); k.scale.set(sx, sy, sz); return k; }
  t(r, tb, x, y, z, m = .4, rx = 0, ry = 0, arc = 360) { return this.m(new THREE.TorusGeometry(r, tb, 6, 28, rad(arc)), m, x, y, z, rx, ry); }
  roof(w, h, d, x = 0, y = 0, z = 0, m = 'shingle', ry = 0) { // gable, ridge along z
    const s = Math.hypot(w / 2, h), a = Math.atan2(h, w / 2) * 180 / Math.PI, q = new THREE.Group();
    const sh = new THREE.Shape([new THREE.Vector2(-w / 2 * .93, 0), new THREE.Vector2(w / 2 * .93, 0), new THREE.Vector2(0, h * .95)]);
    const k = new THREE.Mesh(new THREE.ExtrudeGeometry(sh, { depth: d * .92, bevelEnabled: false }), mat('siding')); k.position.z = -d * .46; q.add(k);
    for (const e of [-1, 1]) { const p = new THREE.Mesh(boxUV(new THREE.BoxGeometry(s, .12, d), s, .12, d), mat(m)); p.position.set(e * w / 4, h / 2, 0); p.rotation.z = -e * rad(a); q.add(p); }
    q.position.set(x, y, z); q.rotation.y = rad(ry); q.traverse(o => { o.castShadow = o.receiveShadow = true; }); this.add(q); return q;
  }
  tube(pts, r, m = .4, seg = 24) { return this.m(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts.map(p => new THREE.Vector3(...p))), seg, r, 6), m, 0, 0, 0); }
  txt(t, w, h, x, y, z, bg = '#222', fg = '#eee', glow = 0, ry = 0) { const k = this.m(new THREE.PlaneGeometry(w, h), .5, x, y, z, 0, ry); k.material = textMat(t, bg, fg, w, h, glow); k.castShadow = false; return k; }
  l(x, y, z, i = 1) { this.lights.push([x, y, z, i]); }
  sub(name, x = 0, z = 0, ry = 0, y = 0, sc = 1, ...a) { const g = make(name, a); g.position.set(x, y, z); g.rotation.y = rad(ry); g.scale.setScalar(sc); this.add(g); g.updateMatrix(); for (const q of g.lights) { const v = new THREE.Vector3(q[0], q[1], q[2]).applyMatrix4(g.matrix); this.lights.push([v.x, v.y, v.z, q[3]]); } return g; }
  legs(w, d, h, r = .06, m = .4) { for (const a of [-1, 1])for (const b of [-1, 1]) this.b(r, h, r, a * (w / 2 - r), 0, b * (d / 2 - r), m); }
}
export const P = {};
export function make(name, a = []) { const g = new G(); if (!P[name]) throw new Error('unknown prop ' + name); g.name = name; g.userData.a = a; P[name](g, ...a); return g; }

/* ---------- renderer ---------- */
const idVS = `varying vec3 vN;varying vec2 vUv;void main(){vUv=uv;vec4 p=vec4(position,1.);vN=normalize(mat3(modelMatrix)*normal);gl_Position=projectionMatrix*modelViewMatrix*p;}`;
const idFS = `uniform float id;uniform sampler2D mp;uniform float cut;varying vec3 vN;varying vec2 vUv;void main(){if(cut>.5&&texture2D(mp,vUv).a<.4)discard;gl_FragColor=vec4(normalize(vN)*(gl_FrontFacing?1.:-1.),id);}`;
const FS = `
precision highp float;uniform sampler2D tC,tN,tD;uniform vec2 res;uniform float near,far,fog,sd,isOut,rain;uniform vec3 paper;uniform vec3 moon;varying vec2 vUv;
float h1(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float ns(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h1(i),h1(i+vec2(1,0)),f.x),mix(h1(i+vec2(0,1)),h1(i+vec2(1,1)),f.x),f.y);}
float fb(vec2 p){return ns(p)*.5+ns(p*2.1+7.)*.3+ns(p*4.3+3.)*.2;}
float dl(vec2 u){float z=texture2D(tD,u).r*2.-1.;return 2.*near*far/(far+near-z*(far-near));}
vec2 wob(vec2 p,float k,float a){return p+(vec2(ns(p/70.+k+sd),ns(p/70.+k+31.+sd))-.5)*a+(vec2(ns(p/14.+k),ns(p/14.+k+9.))-.5)*a*.22;}
float edge(vec2 p,float w){vec2 u=p/res;float d=dl(u);vec4 n=texture2D(tN,u);float e=0.;
 for(int i=0;i<2;i++){vec2 o=(i==0?vec2(w,0):vec2(0,w))/res;float a=dl(u+o),b=dl(u-o);vec4 na=texture2D(tN,u+o),nb=texture2D(tN,u-o);
  e=max(e,smoothstep(.02,.07,abs(a+b-2.*d)/d));e=max(e,smoothstep(.25,.6,1.-min(dot(n.xyz,na.xyz),dot(n.xyz,nb.xyz)))*.9);e=max(e,(abs(n.w-na.w)+abs(n.w-nb.w)>.5)?.8:0.);}
 float f=exp(-d*fog*.7);return e*f;}
float hat(vec2 p,float ang,float sp,float k){float c=cos(ang),s=sin(ang);vec2 q=vec2(c*p.x+s*p.y,-s*p.x+c*p.y);q.y+=(ns(q/vec2(160.,40.)+k)-.5)*9.;float l=abs(fract(q.y/sp)-.5)*2.;float id=floor(q.y/sp);float br=smoothstep(.12,.35,ns(vec2(q.x/90.+id*7.3,id+k)));return smoothstep(.45,.85,l)*br*(.65+.35*ns(q/5.));}
void main(){vec2 p=vUv*res;float un=res.x/1200.;vec2 q=p/un;
 vec2 pw=wob(q,0.,2.2)*un;vec2 uv=pw/res;vec4 cc=texture2D(tC,uv);vec4 nn=texture2D(tN,uv);float d=dl(uv);float sky=step(far*.97,d);
 vec3 c=min(cc.rgb,vec3(6.));float red=clamp((c.r-max(c.g,c.b))*2.2/(.25+c.r),0.,1.);float lum=dot(c,vec3(.35,.45,.2));if(red>.3)lum=max(lum,c.r*.6);
 float fa=(1.-exp(-d*fog))*(1.-sky);
 float skyT=0.;vec2 mp=(q-moon.xy);float md=length(mp);
 if(isOut>.5){float cl=fb(vec2(q.x/260.+sd,q.y/95.));float ba=fb(vec2(q.x/90.+sd*2.,q.y/40.+3.));skyT=mix(.26,.62,q.y/750.)+smoothstep(.42,.72,cl)*.2-ba*.12;skyT*=1.-exp(-md/170.)*-.0;skyT=min(skyT,mix(.16,1.,smoothstep(0.,330.,md)));}
 lum=pow(clamp(lum,0.,6.),.62);
 float t=1.-clamp(lum,0.,1.);
 float fogT=isOut>.5?.24:.62; t=mix(t,fogT,fa*(1.-step(1.2,lum)));
 if(sky>.5){t=isOut>.5?skyT:.95;if(md<moon.z)t=0.;}
 if(isOut<.5)t=clamp(t+(1.-step(1.2,lum))*.2*smoothstep(.25,.75,length(vUv-.5)),0.,1.);
 vec3 an=abs(nn.xyz);float a1=an.y>.6?.06:(an.x>an.z?1.05:-.85);if(sky>.5)a1=.32;
 float w=t*t*.62+t*.08;
 float hh=hat(q,a1,5.2,1.)*smoothstep(.22,.5,t)*.62;
 hh=max(hh,hat(q,a1+.55,4.6,5.)*smoothstep(.45,.68,t)*.66);
 hh=max(hh,hat(q,a1+1.5,4.2,9.)*smoothstep(.66,.86,t)*.7);
 float e=0.;float pr=.65+.45*ns(q/38.+sd);
 e=edge(pw,.9*un)*pr;e=max(e,edge(wob(q,17.,5.)*un,.6*un)*.55*smoothstep(.35,.6,ns(q/60.+4.)));
 if(sky>.5&&isOut>.5)e*=1.;
 float ink=1.-(1.-w)*(1.-hh)*(1.-clamp(e,0.,1.)*.93);
 // glow halo
 float gl=0.,rg=0.;for(int i=1;i<44;i++){float fi=float(i);float r=fi*fi*.075+3.;vec2 o=vec2(cos(fi*2.4+h1(q)*.5),sin(fi*2.4+h1(q)*.5))*r;vec3 k=texture2D(tC,(q+o)*un/res).rgb;float b=max(0.,k.g-1.2);float rr=max(0.,k.r-1.2-b*1.3);gl+=min(b,2.)*(1.-fi/46.);rg+=min(rr,1.6)*(1.-fi/46.);}
 gl=clamp(gl/14.,0.,1.);rg=clamp(rg/14.,0.,1.);
 if(isOut>.5&&moon.z>0.)gl=max(gl,sky*exp(-max(0.,md-moon.z)/45.)*.55);
 float direct=smoothstep(1.05,1.5,lum)*(1.-red);
 ink*=1.-gl*.6;
 vec2 b=min(q,vec2(1200.,750.)-q);float bd=min(b.x,b.y)+ (fb(q/vec2(46.,46.)+sd)-.5)*34.;float fr=smoothstep(6.,24.,bd);
 ink*=fr;
 if(rain>.5){vec2 r=vec2(q.x+q.y*.14,q.y);float cl=floor(r.x/7.);float rr=h1(vec2(cl,floor((r.y+h1(vec2(cl,3.))*400.)/95.)+sd));float ln=step(.9,rr)*smoothstep(.75,.95,1.-abs(fract(r.x/7.)-.5)*2.);if(rain>1.5){vec2 g=floor(q/13.);vec2 o=vec2(h1(g+sd),h1(g+9.+sd))*9.+2.;float f=1.-smoothstep(1.,2.4,length(q-g*13.-o));ln=f*step(.55,h1(g+4.));}gl=max(gl,ln*.7*fr);ink*=1.-ln*.6;}
 float gr=(h1(floor(q*1.5))-.5)*.05+(fb(q/3.)-.5)*.10;
 vec3 pc=paper*(1.+gr*.8);ink=clamp(ink*(1.+gr*2.2),0.,1.);
 vec3 inkc=mix(vec3(.055,.06,.075),vec3(.62,.035,.03),red*(.55+.45*(1.-t)));
 float ri=max(ink,red*fr*(.55+.3*hat(q,a1,5.,3.)));
 vec3 o=mix(pc,inkc,ri);
 float hi=smoothstep(.78,1.,lum)*(1.-red)*(1.-sky)*(1.-fa)*.5*(.55+.45*hat(q,a1+.2,4.4,12.));
 if(md<moon.z&&sky>.5)hi=.95;
 hi=max(max(hi,direct*.97),gl*.72*(.72+.28*hat(q,.9,5.,20.)))*fr*(1.-clamp(e,0.,1.)*.85);
 o=mix(o,vec3(.985,.97,.90),clamp(hi,0.,1.));
 o=mix(o,vec3(.80,.06,.04),rg*.65*fr*(.7+.3*hat(q,.9,5.,20.))*(1.-e*.6));
 gl_FragColor=vec4(o,1.);}`;
let ren, rtC, rtN, quad, qs, qc, u, idBase;
export function init(canvas) {
  ren = new THREE.WebGLRenderer({ canvas, preserveDrawingBuffer: true }); ren.setSize(W, H, false); ren.shadowMap.enabled = true; ren.shadowMap.type = THREE.PCFSoftShadowMap; ren.outputColorSpace = THREE.LinearSRGBColorSpace;
  const o = { type: THREE.HalfFloatType, minFilter: THREE.LinearFilter, magFilter: THREE.LinearFilter }; rtC = new THREE.WebGLRenderTarget(W, H, o);
  rtN = new THREE.WebGLRenderTarget(W * SS, H * SS, { type: THREE.FloatType, minFilter: THREE.NearestFilter, magFilter: THREE.NearestFilter }); rtN.depthTexture = new THREE.DepthTexture(W * SS, H * SS, THREE.UnsignedIntType);
  u = { tC: { value: rtC.texture }, tN: { value: rtN.texture }, tD: { value: rtN.depthTexture }, res: { value: new THREE.Vector2(W * SS, H * SS) }, near: { value: .05 }, far: { value: 300 }, fog: { value: 0 }, sd: { value: 0 }, isOut: { value: 0 }, rain: { value: 0 }, paper: { value: new THREE.Vector3() }, moon: { value: new THREE.Vector3() } };
  qs = new THREE.Scene(); qc = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1); quad = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({ uniforms: u, fragmentShader: FS, vertexShader: 'varying vec2 vUv;void main(){vUv=uv;gl_Position=vec4(position.xy,0.,1.);}', depthTest: false })); qs.add(quad);
  idBase = new THREE.ShaderMaterial({ vertexShader: idVS, fragmentShader: idFS, side: THREE.DoubleSide, uniforms: { id: { value: 0 }, mp: { value: null }, cut: { value: 0 } } });
}

/* ---------- layout language ---------- */
export function build(src, n) {
  reseed(n); const st = { out: 0, w: 0, d: 0, h: 0, cam: null, fog: 0, rain: 0, tilt: 0, amb: null, moon: null, sun: 1, lights: [], n, blockers: [] }; const root = new G(); const warn = [];
  const rm = st.rm = (g) => { };
  const place = (g, x, y, z, ry, s) => { g.position.set(x, y, z); g.rotation.y = rad(ry); g.scale.setScalar(s); root.add(g); g.updateMatrixWorld(true); st.blockers.push(g); for (const q of g.lights) { const v = new THREE.Vector3(q[0], q[1], q[2]).applyMatrix4(g.matrixWorld); st.lights.push([v.x, v.y, v.z, q[3]]); } };
  for (const raw of src.split(';')) {
    const it = raw.trim(); if (!it) continue; const mt = it.match(/^(\w+)(?:\(([^)]*)\))?\s*(.*)$/); if (!mt) { warn.push('bad: ' + it); continue; }
    const name = mt[1], a = mt[2] === undefined ? [] : mt[2].split(',').map(v => { v = v.trim(); return v === '' ? undefined : isNaN(+v) ? v : +v; }), pos = mt[3].split(/\s+/).filter(Boolean);
    if (SHELL[name]) { SHELL[name](st, root, ...a); continue; }
    if (!P[name]) { warn.push('unknown: ' + name); continue; }
    let y = 0, s = 1, ry = null; const spots = [];
    for (const k of pos) {
      let q;
      if (k[0] === '@') y = +k.slice(1); else if (k[0] === '*') s = +k.slice(1); else if (/^r-?[\d.]+$/.test(k)) ry = +k.slice(1);
      else if (q = k.match(/^([BLRF])(-?[\d.,-]+)$/)) q[2].split(',').forEach(v => spots.push([q[1], +v]));
      else if (q = k.match(/^~(\d+):(.+)$/)) { const v = q[2].split(',').map(Number); for (let i = 0; i < +q[1]; i++)spots.push([R(v[0], v[1]), R(v[2], v[3]), R(360)]); }
      else if (q = k.match(/^#(\d+)x(\d+):(.+)$/)) { const v = q[3].split(',').map(Number); for (let i = 0; i < +q[1]; i++)for (let j = 0; j < +q[2]; j++)spots.push([v[0] + (v[1] - v[0]) * (+q[1] > 1 ? i / (q[1] - 1) : 0), v[2] + (v[3] - v[2]) * (+q[2] > 1 ? j / (q[2] - 1) : 0)]); }
      else { const v = k.split(',').map(Number); if (v.length < 2 || v.some(isNaN)) { warn.push('bad pos ' + k + ' in ' + it); continue; } spots.push(v); }
    }
    if (!spots.length) spots.push([0, 0]);
    for (const p of spots) {
      const g = make(name, a);
      if (typeof p[0] === 'string') {
        g.updateMatrixWorld(true); const off = -new THREE.Box3().setFromObject(g).min.z * s + .02, w = st.w / 2, d = st.d / 2;
        if (p[0] === 'B') place(g, p[1], y, -d + off, 0, s); if (p[0] === 'L') place(g, -w + off, y, p[1], 90, s); if (p[0] === 'R') place(g, w - off, y, p[1], -90, s); if (p[0] === 'F') place(g, p[1], y, d - off, 180, s);
      } else place(g, p[0], y, p[1], p[2] ?? ry ?? 0, s);
      if (ry !== null && typeof p[0] === 'string') g.rotation.y += rad(ry);
    }
  }
  return { st, root, warn };
}
export const SHELL = {
  room(st, g, w = 6, d = 6, h = 2.8, fl = 'planks', wl = 'paper', cl = 'plaster') {
    Object.assign(st, { w, d, h }); const f = g.b(w, .1, d, 0, -.1, 0, fl); g.b(w, .1, d, 0, h, 0, cl);
    g.b(w, h, .1, 0, 0, -d / 2 - .05, wl); g.b(.1, h, d, -w / 2 - .05, 0, 0, wl); g.b(.1, h, d, w / 2 + .05, 0, 0, wl); g.b(w, h, .1, 0, 0, d / 2 + .05, wl);
    if (['paper', 'plaster', 'cloth'].includes(wl)) { g.b(w, .16, .04, 0, 0, -d / 2 + .02, .3); g.b(.04, .16, d, -w / 2 + .02, 0, 0, .3); g.b(.04, .16, d, w / 2 - .02, 0, 0, .3); g.b(w, .08, .06, 0, h - .08, -d / 2 + .03, .35); g.b(.06, .08, d, -w / 2 + .03, h - .08, 0, .35); g.b(.06, .08, d, w / 2 - .03, h - .08, 0, .35); }
  },
  attic(st, g, w = 6, d = 8, h = 3.2, fl = 'planks', wl = 'wood') { Object.assign(st, { w, d, h }); st.cam = [.5, 1.5, d / 2 - .3, -.2, 1.1, -d / 2, 68]; g.b(w, .1, d, 0, -.1, 0, fl); g.b(w, h, .1, 0, 0, -d / 2 - .05, wl); g.b(w, h, .1, 0, 0, d / 2 + .05, wl); const kw = .7, s = Math.hypot(w / 2, h - kw), an = Math.atan2(h - kw, w / 2) * 57.3; for (const e of [-1, 1]) { g.b(.08, kw, d, e * w / 2, 0, 0, wl); g.b(s, .06, d, e * w / 4, kw + (h - kw) / 2, 0, wl, 0, 0, -e * an); for (let z = -d / 2 + .5; z < d / 2; z += 1.3)g.b(s, .16, .12, e * w / 4 * .97, kw + (h - kw) / 2 - .18, z, .28, 0, 0, -e * an); } g.b(.15, .2, d, 0, h - .3, 0, .28); },
  tunnel(st, g, r = 2, len = 30, m = 'brick', water = 0) { Object.assign(st, { w: r * 2, d: len, h: r * 1.6, torch: 1, amb: .6 }); const k = g.c(r, r, len, 0, -len / 2 + r * .6, 0, m, 30, 90); k.geometry = new THREE.CylinderGeometry(r, r, len, 30, 1, true); const uv = k.geometry.attributes.uv; for (let i = 0; i < uv.count; i++)uv.setXY(i, uv.getX(i) * Math.round(r * 3), uv.getY(i) * len / 2); g.b(r * 1.9, .1, len, 0, -.1, 0, water ? 'water' : 'concrete'); if (water) for (const e of [-1, 1]) g.b(r * .5, .2, len, e * r * .78, -.02, 0, 'stone'); g.b(r * 2, r * 2, .1, 0, -.5, -len / 2, 'black'); for (let z = -len / 2 + 3; z < len / 2; z += 5)g.t(r * .985, .07, 0, r * .6, z, .3); },
  cave(st, g, w = 6, len = 26, h = 4, bend = 1) { Object.assign(st, { cave: z => bend * Math.sin((len / 2 - z) / len * 3) * 1.6, w, d: len, h, torch: 1.3, amb: .75 }); const A = 40, B = 70, ge = new THREE.PlaneGeometry(1, 1, A, B), p = ge.attributes.position, q = ge.attributes.uv; for (let j = 0; j <= B; j++)for (let i = 0; i <= A; i++) { const k = j * (A + 1) + i, t = i / A * Math.PI, f = 1 + R(-.1, .1), z = len / 2 - j / B * len, bx = bend * Math.sin(j / B * 3) * 1.6, nr = 1 - .22 * Math.sin(j * .7) ** 2; p.setXYZ(k, Math.cos(t) * w / 2 * f * nr + bx, Math.sin(t) * h * f * nr - .1, z + R(-.3, .3)); q.setXY(k, i / A * w * .9, j / B * len / 2); } ge.computeVertexNormals(); g.m(ge, 'rock', 0, 0, 0); g.b(w * 2.2, .1, len, 0, -.1, 0, 'dirt'); g.b(w * 2, h * 2, .1, 0, 0, -len / 2 + .5, 'black'); },
  out(st, g, fl = 'grass', fog = .025) { st.out = 1; st.fog = fog; st.w = 40; st.d = 40; const k = g.b(260, .1, 260, 0, -.1, -60, fl); k.castShadow = false; if (['grass', 'mud', 'dirt', 'snow'].includes(fl)) { for (let i = 0; i < 46; i++) { const z = R(2, -26), x = (R() < .5 ? -1 : 1) * R(1.6, 14); g.sub('tuft', x, z, 0, 0, 1, 14, .6, R(.25, .6)); if (i % 5 === 0) g.sub('rock', x + 1, z, R(360), 0, 1, R(.15, .5)); } } },
  street(st, g, w = 7, fog = .022, fl = 'asphalt') { SHELL.out(st, g, 'concrete', fog); st.street = 1; g.b(w, .06, 160, 0, -.03, -50, fl); for (const e of [-1, 1]) { g.b(2.2, .16, 160, e * (w / 2 + 1.1), 0, -50, 'concrete'); } if (fl === 'asphalt') for (let z = 8; z > -80; z -= 4)g.b(.14, .02, 1.8, 0, .03, z, .75); },
  path(st, g, w = 1.8, amp = 1.5, fl = 'dirt', z0 = 12, z1 = -60) { const ge = new THREE.PlaneGeometry(1, 1, 1, 60), p = ge.attributes.position, q = ge.attributes.uv; for (let j = 0; j <= 60; j++) { const z = z0 + (z1 - z0) * j / 60, x = Math.sin((z - z0) * .13) * amp; for (let i = 0; i < 2; i++) { p.setXYZ(j * 2 + i, x + (i - .5) * w * R(.85, 1.15), .03, z); q.setXY(j * 2 + i, i * w / 2, z / 2); } } ge.computeVertexNormals(); const c = document.createElement('canvas'); g.m(ge, fl === 'dirt' ? .55 : fl, 0, 0, 0); },
  pond(st, g, x = 0, z = -10, rx = 10, rz = 6) { const k = g.c(1, 1, .05, x, 0, z, 'water', 40); k.scale.set(rx, 1, rz); const u2 = k.geometry.attributes.uv, p = k.geometry.attributes.position; for (let i = 0; i < u2.count; i++)u2.setXY(i, p.getX(i) * rx / 3, p.getZ(i) * rz / 3); },
  trees(st, g, n = 40, clear = 3, kind = 'mix', z0 = 4, z1 = -40, spread = 24) { for (let i = 0; i < n; i++) { const e = R() < .5 ? -1 : 1, z = R(z0, z1), x = e * (clear + R() ** 1.4 * spread); const k = kind === 'mix' ? pick(['tree', 'tree', 'pine', 'trunk']) : kind; const t = g.sub(k, x, z, R(360), 0, R(.75, 1.35)); } },
  back(st, g, z = -35, kind = 'pine', n = 40) { for (let i = 0; i < n; i++)g.sub(kind, R(-45, 45), z + R(-8, 4), R(360), 0, R(.9, 1.7)); },
  row(st, g, side = 'L', kind = 'house', n = 6, dist = 10, z0 = 2, gap = 9) { const e = side === 'L' ? -1 : 1; for (let i = 0; i < n; i++) { const a = kind === 'house' ? [pick([0, 1, 2]), R(5.5, 7), pick([1, 2, 2])] : kind === 'shop' ? [pick(['BAKERY', 'TAILOR', 'DRUGS', 'TOYS', 'BOOKS', 'PAWN', 'RADIO', 'SHOES', 'CLOSED', 'BARBER', 'GROCER']), R(5.5, 7.5), pick([2, 2, 3])] : kind === 'block' ? [R(7, 9), pick([3, 4, 5]), 8, pick(['brick', 'concrete', 'stone'])] : []; g.sub(kind, e * (dist + (kind === 'house' ? R(0, 1.5) : 0)), z0 - i * gap, e < 0 ? 90 : -90, 0, 1, ...a); } },
  cam(st, g, x, y, z, tx, ty, tz, f = 60) { st.cam = [x, y, z, tx, ty, tz, f]; }, fog(st, g, f) { st.fog = f; }, tilt(st, g, a) { st.tilt = a; }, rain(st) { st.rain = 1; }, snow(st) { st.rain = 2; },
  amb(st, g, a) { st.amb = a; }, moon(st, g, x = 900, y = 600, r = 38, s = 1) { st.moon = [x, y, r]; st.sun = s; }, light(st, g, x, y, z, i = 1) { st.lights.push([x, y, z, i]); }
};
export function render(src, n, paper) {
  const { st, root, warn } = build(src, n); const sc = new THREE.Scene(); sc.add(root); const { w, d, h } = st; let c = st.cam;
  if (!c && st.out && !st.street) c = pick([[0, 1.45, 4.4, 0, 2.3, -10, 56], [-2, 1.3, 4.2, 1, 2.4, -10, 56], [2, 1.2, 4.2, -1, 2.4, -10, 56], [.8, .6, 3.6, 0, 3, -10, 60], [0, 2.7, 4.8, 0, 1.7, -10, 55]]);
  if (!c && st.torch) { const z = Math.min(d / 2 - .6, st.cave ? 3.4 : 4.8), f = st.cave ? 58 : 64, bx = st.cave ? st.cave(z) : 0, tx = st.cave ? st.cave(z - 5) : 0; c = pick([[.15 + bx, 1.5, z, tx, 1.15, z - 10, f], [bx - w * .12, 1.2, z, tx + w * .05, 1.3, z - 10, f], [bx + w * .12, 1.65, z, tx - w * .05, 1, z - 10, f]]); }
  if (!c) c = st.out ? pick([[0, 1.6, 9, 0, 2.4, -10, 62], [-2.6, 1.5, 9, 1.5, 2.6, -10, 62], [2.6, 1.3, 9, -1.5, 2.8, -10, 62], [1.2, .7, 9, 0, 3.4, -10, 66], [0, 3.6, 10, 0, 1.8, -10, 60]]) : w < d * .5 ? pick([[.2, 1.5, d / 2 - .3, 0, 1.3, -d / 2, 66], [-w * .25, 1.1, d / 2 - .3, w * .05, 1.4, -d / 2, 70], [w * .25, 1.7, d / 2 - .3, -w * .05, 1.1, -d / 2, 70]]) : [[w * .38, 1.6, d / 2 - .25, -w * .18, 1.0, -d / 2, 66], [-w * .38, 1.6, d / 2 - .25, w * .18, 1.0, -d / 2, 66], [.15, 1.45, d / 2 - .15, 0, 1.1, -d / 2, 68], [-w * .36, .75, d / 2 - .25, w * .16, 1.25, -d / 2, 68], [w * .43, h - .4, d / 2 - .25, -w * .12, .35, -d * .22, 66]][n % 5];
  const cam = new THREE.PerspectiveCamera(c[6], W / H, .05, 300); cam.position.set(c[0], c[1], c[2]); cam.lookAt(c[3], c[4], c[5]); cam.rotateZ(rad(st.tilt)); cam.updateMatrixWorld(true);
  const bb = new THREE.Box3(); for (const g of st.blockers) { bb.setFromObject(g).expandByScalar(.25); if (bb.containsPoint(cam.position) && bb.getSize(new THREE.Vector3()).length() < 9) { root.remove(g); warn.push('note: removed prop at camera'); } }
  if (st.out) { const m = st.moon ?? pick([[880, 610, 34], [300, 620, 30], [640, 640, 26], [980, 540, 40]]); st.moon = m; const hs = new THREE.HemisphereLight(0xffffff, 0x555555, st.amb ?? .42); sc.add(hs); const v = new THREE.Vector3(m[0] / 600 - 1, m[1] / 375 - 1, .9).unproject(cam).sub(cam.position).normalize(); const L = new THREE.DirectionalLight(0xffffff, 1.7 * st.sun); L.position.set(v.x * 40 + (v.x < 0 ? -14 : 14), 34, -10 + (n % 3) * 9); L.target.position.set(0, 0, -8); L.castShadow = true; L.shadow.mapSize.set(2048, 2048); Object.assign(L.shadow.camera, { left: -32, right: 32, top: 32, bottom: -32, far: 120 }); L.shadow.bias = -.002; L.shadow.normalBias = .05; sc.add(L, L.target); }
  else { sc.add(new THREE.HemisphereLight(0xffffff, 0x888888, st.amb ?? .36)); if (!st.lights.length) st.lights.push([w * .08, h - .5, -d * .05, 1]); st.moon = [0, 0, 0]; if (!st.fog) st.fog = d > 14 ? .03 : .004; }
  if (!st.out) st.lights.push(st.torch ? [cam.position.x, h * .5, cam.position.z - 1.2, st.torch * .8] : [cam.position.x, cam.position.y + .25, cam.position.z - .1, .28]);
  st.lights.sort((a, b) => b[3] - a[3]); st.lights.slice(0, 7).forEach((q, i) => { const L = new THREE.PointLight(0xffffff, q[3] * (st.out ? 11 : 6.5), 0, 1.25); L.position.set(q[0], q[1], q[2]); if (i < 2) { L.castShadow = true; L.shadow.mapSize.setScalar(DRAFT ? 512 : 1024); L.shadow.bias = -.004; L.shadow.normalBias = .04; L.shadow.camera.near = .12; } sc.add(L); });
  u.far.value = 300; u.fog.value = st.fog; u.sd.value = n * 3.17 % 50; u.isOut.value = st.out; u.rain.value = st.rain; u.paper.value.set(...paper); u.moon.value.set(...st.moon);
  ren.setClearColor(0, 1); ren.setRenderTarget(rtC); ren.clear(); ren.render(sc, cam);
  let id = 1; const mats = []; root.traverse(o => { if (o.isMesh) { const m = idBase.clone(); m.uniforms.id.value = id++; if (o.material.userData.cut) { m.uniforms.cut.value = 1; m.uniforms.mp.value = o.material.map; } o.material = m; mats.push(m); } });
  const sh = ren.shadowMap.enabled; ren.shadowMap.enabled = false; ren.setRenderTarget(rtN); ren.setClearColor(0, 0); ren.clear(); ren.render(sc, cam); ren.shadowMap.enabled = sh; ren.setRenderTarget(null); ren.render(qs, qc);
  root.traverse(o => { if (o.isMesh) o.geometry.dispose(); }); mats.forEach(m => m.dispose()); sc.traverse(o => { if (o.isLight && o.shadow?.map) o.shadow.map.dispose(); });
  return { warn, meshes: id, st: { cam: c } };
}
