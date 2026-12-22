// The ink look of the sketches, fast enough for a phone: one scene pass (colour + normal + id), one ink pass.
import * as THREE from 'three';
let ren, rt, quadScene, quadCam, u, scale = 1, W = 1, H = 1, canvas;

/* Every material also writes its world normal and an id, which the ink pass turns into outlines. */
export function patch(m) {
  if (m.userData.inked) return m; m.userData.inked = 1;
  m.onBeforeCompile = s => {
    s.vertexShader = 'attribute float aid;varying float vAid;varying vec3 vGN;\n' + s.vertexShader.replace('#include <begin_vertex>', '#include <begin_vertex>\nvAid=aid;vGN=mat3(modelMatrix)*normal;');
    s.fragmentShader = 'layout(location=1) out highp vec4 gInk;varying float vAid;varying vec3 vGN;\n' + s.fragmentShader.replace(/}\s*$/, 'gInk=vec4(normalize(vGN)*(gl_FrontFacing?1.:-1.),vAid);\n}');
  };
  m.customProgramCacheKey = () => 'ink'; m.needsUpdate = true; return m;
}
let nextId = 1;
/* Joins all meshes below a group into one mesh per material. */
export function fuse(root, shadow = false) {
  root.updateMatrixWorld(true); const inv = root.matrixWorld.clone().invert(), by = new Map();
  root.traverse(o => { if (!o.isMesh) return; const k = o.material.uuid + (shadow && o.castShadow ? 's' : ''); if (!by.has(k)) by.set(k, []); by.get(k).push(o); });
  const out = new THREE.Group(), M = new THREE.Matrix4(), N = new THREE.Matrix3(), v = new THREE.Vector3();
  for (const list of by.values()) {
    let nv = 0, ni = 0; for (const o of list) { const g = o.geometry; nv += g.attributes.position.count; ni += g.index ? g.index.count : g.attributes.position.count; }
    const p = new Float32Array(nv * 3), n = new Float32Array(nv * 3), t = new Float32Array(nv * 2), id = new Float32Array(nv), ix = new Uint32Array(ni); let a = 0, b = 0;
    for (const o of list) {
      const g = o.geometry, P = g.attributes.position; if (!g.attributes.normal) g.computeVertexNormals(); const Q = g.attributes.normal, U = g.attributes.uv; M.multiplyMatrices(inv, o.matrixWorld); N.getNormalMatrix(M); nextId = nextId % 997 + 1;
      for (let i = 0; i < P.count; i++) { v.fromBufferAttribute(P, i).applyMatrix4(M).toArray(p, (a + i) * 3); v.fromBufferAttribute(Q, i).applyMatrix3(N).normalize().toArray(n, (a + i) * 3); if (U) { t[(a + i) * 2] = U.getX(i); t[(a + i) * 2 + 1] = U.getY(i); } id[a + i] = nextId; }
      const c = g.index ? g.index.count : P.count; for (let i = 0; i < c; i++)ix[b + i] = a + (g.index ? g.index.getX(i) : i); a += P.count; b += c;
    }
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(p, 3)); g.setAttribute('normal', new THREE.BufferAttribute(n, 3)); g.setAttribute('uv', new THREE.BufferAttribute(t, 2)); g.setAttribute('aid', new THREE.BufferAttribute(id, 1)); g.setIndex(new THREE.BufferAttribute(ix, 1));
    const k = new THREE.Mesh(g, patch(list[0].material)); k.castShadow = shadow && list[0].castShadow; k.receiveShadow = shadow; out.add(k);
  }
  return out;
}
export function dispose(g) { g.traverse(o => { if (o.isMesh) { o.geometry.dispose(); if (o.material.userData.own) { o.material.map?.dispose(); o.material.dispose(); } } if (o.isLight) o.dispose?.(); }); }

const FS = `precision highp float;uniform sampler2D tC,tN,tZ;uniform highp sampler2D tD;uniform vec2 res,look;uniform float un,near,far,fog,sd,isOut,rain,fear,blood,dark,time;uniform vec3 paper;uniform vec4 moon;varying vec2 vUv;
float ns(vec2 p){return texture2D(tZ,p/256.).r;}
float fb(vec2 p){return ns(p)*.5+ns(p*2.1+7.)*.3+ns(p*4.3+3.)*.2;}
float dl(vec2 u){float z=texture2D(tD,u).r*2.-1.;return 2.*near*far/(far+near-z*(far-near));}
float edge(vec2 p,float w){vec2 u=p/res;float d=dl(u);vec4 n=texture2D(tN,u);float e=0.;
 for(int i=0;i<2;i++){vec2 o=(i==0?vec2(w,0):vec2(0,w))/res;float a=dl(u+o),b=dl(u-o);vec4 na=texture2D(tN,u+o),nb=texture2D(tN,u-o);
  e=max(e,smoothstep(.02,.07,abs(a+b-2.*d)/d));e=max(e,smoothstep(.25,.6,1.-min(dot(n.xyz,na.xyz),dot(n.xyz,nb.xyz)))*.9);e=max(e,(abs(n.w-na.w)+abs(n.w-nb.w)>.5)?.75:0.);}
 return e*exp(-d*(fog*.7+.012));}
float hat(vec2 p,float ang,float sp,float k){float c=cos(ang),s=sin(ang);vec2 q=vec2(c*p.x+s*p.y,-s*p.x+c*p.y);q.y+=(ns(q/vec2(160.,40.)+k)-.5)*9.;float l=abs(fract(q.y/sp)-.5)*2.;float br=smoothstep(.12,.35,ns(vec2(q.x/90.+floor(q.y/sp)*7.3,k)));return smoothstep(.45,.85,l)*br*(.65+.35*ns(q/5.));}
float h1(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
void main(){vec2 s=vUv*res/un,q=s+look,S=res/un;float amp=2.+fear*5.;
 vec2 wb=(vec2(ns(s/70.+sd),ns(s/70.+31.+sd))-.5)*amp;vec2 pw=(s+wb)*un,uv=pw/res;
 vec4 cc=texture2D(tC,uv),nn=texture2D(tN,uv);float d=dl(uv),sky=step(far*.97,d);
 vec3 c=min(cc.rgb,vec3(6.));float red=clamp((c.r-max(c.g,c.b))*2.2/(.25+c.r),0.,1.);float lum=dot(c,vec3(.35,.45,.2));if(red>.3)lum=max(lum,c.r*.6);
 float lit=step(1.2,lum);lum=pow(clamp(lum,0.,6.),.62);
 float t=1.-clamp(lum,0.,1.);float fa=(1.-exp(-d*fog))*(1.-sky);t=mix(t,isOut>.5?.5:.82,fa*(1.-lit));
 float md=length(s-moon.xy);
 if(sky>.5){if(isOut>.5){vec2 k=q*vec2(.6,1.);float cl=fb(vec2(k.x/260.,k.y/95.)+sd*0.),ba=fb(vec2(k.x/90.,k.y/40.+3.));t=.62+smoothstep(.42,.72,cl)*.22-ba*.14;t=min(t,mix(.2,1.,smoothstep(0.,330.,md)));if(moon.w>.5&&md<moon.z)t=0.;}else t=.97;}
 t=clamp(t+dark*.35*(1.-lit)+smoothstep(.35,.8,length(vUv-.5))*(.28+fear*.25),0.,1.);
 vec3 an=abs(nn.xyz);float a1=an.y>.6?.06:(an.x>an.z?1.05:-.85);if(sky>.5)a1=.32;
 float w=t*t*.7+t*.08,hh=hat(q,a1,5.4,1.)*smoothstep(.22,.5,t)*.6;
 if(t>.45)hh=max(hh,hat(q,a1+.55,4.8,5.)*smoothstep(.45,.68,t)*.64);
 if(t>.66)hh=max(hh,hat(q,a1+1.5,4.4,9.)*smoothstep(.66,.86,t)*.68);
 float e=clamp(edge(pw,max(1.,.75*un))*(.65+.45*ns(q/38.)),0.,1.);
 float ink=1.-(1.-w)*(1.-hh)*(1.-e*.93);
 float gl=0.,rg=0.;for(int i=1;i<13;i++){float fi=float(i),r=fi*fi*.42+3.,a=fi*2.4+h1(floor(s))*.9;vec3 k=texture2D(tC,(s+vec2(cos(a),sin(a))*r)*un/res).rgb;float b=max(0.,k.g-1.2);gl+=min(b,2.)*(1.-fi/14.);rg+=min(max(0.,k.r-1.2-b*1.3),1.6)*(1.-fi/14.);}
 gl=clamp(gl/5.,0.,1.);rg=clamp(rg/4.,0.,1.);
 if(isOut>.5&&moon.w>.5)gl=max(gl,sky*exp(-max(0.,md-moon.z)/45.)*.55);
 float direct=smoothstep(1.05,1.5,lum)*(1.-red);ink*=1.-gl*.6;
 if(rain>.5){vec2 r=vec2(s.x+s.y*.14,s.y+time*(rain>1.5?60.:900.));if(rain<1.5){float cl=floor(r.x/7.);float ln=step(.9,h1(vec2(cl,floor((r.y+h1(vec2(cl,3.))*400.)/95.))))*smoothstep(.5,.95,1.-abs(fract(r.x/7.)-.5)*2.);gl=max(gl,ln*.5);ink*=1.-ln*.45;}else{vec2 g=floor(r/16.);float f=1.-smoothstep(1.,2.4,length(r-g*16.-vec2(h1(g),h1(g+9.))*12.-2.));f*=step(.6,h1(g+4.));gl=max(gl,f*.7);ink*=1.-f*.6;}}
 float gr=(fb(s/3.)-.5)*.14;vec3 pc=paper*(1.+gr*.8);ink=clamp(ink*(1.+gr*1.6),0.,1.);
 vec3 o=mix(pc,mix(vec3(.045,.05,.065),vec3(.62,.035,.03),red*(.55+.45*(1.-t))),max(ink,red*(.55+.3*hat(q,a1,5.,3.))));
 float hi=max(direct*.97,gl*.72*(.75+.25*hat(q,.9,5.,20.)))*(1.-e*.85);if(sky>.5&&moon.w>.5&&md<moon.z)hi=.95;
 o=mix(o,vec3(.985,.97,.90),clamp(hi,0.,1.));o=mix(o,vec3(.80,.06,.04),rg*.6*(1.-e*.6));
 float ed=length((vUv-.5)*vec2(1.,1.));float bl=smoothstep(.86-blood*.62,1.05-blood*.5,ed+(fb(s/46.)-.5)*.5);o=mix(o,vec3(.42,.02,.02)*(.6+.6*fb(s/9.)),bl*step(.01,blood)*.93);
 o=mix(o,vec3(.02,.02,.03),smoothstep(.5,1.1,dark)*.75);
 gl_FragColor=vec4(o,1.);}`;

export function init(cv) {
  canvas = cv; ren = new THREE.WebGLRenderer({ canvas: cv, antialias: false, powerPreference: 'high-performance' }); ren.outputColorSpace = THREE.LinearSRGBColorSpace; ren.shadowMap.enabled = true; ren.shadowMap.type = THREE.PCFShadowMap; ren.shadowMap.autoUpdate = false;
  const n = 256, z = new Uint8Array(n * n * 4); let s = 7; const r = () => (s = (s * 16807) % 2147483647) / 2147483647; for (let i = 0; i < n * n; i++)z[i * 4] = r() * 255;
  const tz = new THREE.DataTexture(z, n, n); tz.wrapS = tz.wrapT = THREE.RepeatWrapping; tz.minFilter = tz.magFilter = THREE.LinearFilter; tz.needsUpdate = true;
  u = Object.fromEntries(Object.entries({ tZ: tz, tC: null, tN: null, tD: null, res: new THREE.Vector2(), look: new THREE.Vector2(), un: 1, near: .08, far: 160, fog: 0, sd: 0, isOut: 0, rain: 0, fear: 0, blood: 0, dark: 0, time: 0, paper: new THREE.Vector3(.7, .7, .7), moon: new THREE.Vector4() }).map(([k, value]) => [k, { value }]));
  quadScene = new THREE.Scene(); quadCam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
  quadScene.add(new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({ uniforms: u, fragmentShader: FS, vertexShader: 'varying vec2 vUv;void main(){vUv=uv;gl_Position=vec4(position.xy,0.,1.);}', depthTest: false })));
  resize(); return ren;
}
export function resize() {
  const w = canvas.clientWidth || innerWidth, h = canvas.clientHeight || innerHeight, dpr = Math.min(devicePixelRatio || 1, 2), cap = Math.sqrt(1.15e6 / (w * h * dpr * dpr)); const k = dpr * Math.min(1, cap) * scale;
  W = Math.max(2, Math.round(w * k)); H = Math.max(2, Math.round(h * k)); ren.setSize(W, H, false); rt?.depthTexture?.dispose(); rt?.dispose();
  rt = new THREE.WebGLRenderTarget(W, H, { count: 2, type: THREE.HalfFloatType, minFilter: THREE.NearestFilter, magFilter: THREE.NearestFilter }); rt.textures[0].minFilter = rt.textures[0].magFilter = THREE.LinearFilter; rt.depthTexture = new THREE.DepthTexture(W, H, THREE.UnsignedIntType);
  u.tC.value = rt.textures[0]; u.tN.value = rt.textures[1]; u.tD.value = rt.depthTexture; u.res.value.set(W, H); u.un.value = Math.min(W, H) / 560; return w / h;
}
/* Drops the resolution when frames are slow, and never raises it again in the same visit. */
let slow = 0; export function pace(dt) { if (dt > .2) return; slow = slow * .97 + (dt > .036 ? 1 : 0) * .03; if (slow > .6 && scale > .5) { scale *= .82; slow = 0; resize(); } }
const v = new THREE.Vector3(), eul = new THREE.Euler(0, 0, 0, 'YXZ');
export function draw(scene, cam, z, fx) {
  eul.setFromQuaternion(cam.quaternion); const f = 280 / Math.tan(cam.fov * Math.PI / 360) * Math.max(1, H / W);
  // Hatching follows the turn of the camera, so it seems to lie on the world. Wrapped to keep the numbers small.
  u.look.value.set(-eul.y * f, eul.x * f); u.near.value = cam.near; u.far.value = cam.far; u.fog.value = z.fog; u.isOut.value = z.out ? 1 : 0; u.rain.value = z.rain || 0; u.paper.value.set(...z.paper);
  u.sd.value = Math.floor(fx.time * 5) % 7 * 3.1; u.time.value = fx.time % 100; u.fear.value = fx.fear; u.blood.value = fx.blood; u.dark.value = fx.dark;
  if (z.moonDir) { v.copy(z.moonDir).multiplyScalar(100).add(cam.position).project(cam); u.moon.value.set((v.x + 1) / 2 * W / u.un.value, (v.y + 1) / 2 * H / u.un.value, z.moonR, v.z < 1 && v.z > -1 ? 1 : 0); } else u.moon.value.w = 0;
  ren.setRenderTarget(rt); ren.setClearColor(0, 1); ren.clear(); ren.render(scene, cam); ren.setRenderTarget(null); ren.render(quadScene, quadCam);
}
export const shadows = () => { ren.shadowMap.needsUpdate = true; };
