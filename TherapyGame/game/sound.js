// All sound is made here, no audio files.
let ac, out, noise, drone, hush, on = true;
export function start() {
  if (ac) { ac.resume?.(); return; } const A = window.AudioContext || window.webkitAudioContext; if (!A) return; ac = new A(); const comp = ac.createDynamicsCompressor(); out = ac.createGain(); out.gain.value = on ? .8 : 0; out.connect(comp); comp.connect(ac.destination);
  noise = ac.createBuffer(1, ac.sampleRate * 2, ac.sampleRate); const d = noise.getChannelData(0); for (let i = 0; i < d.length; i++)d[i] = Math.random() * 2 - 1;
  drone = ac.createGain(); drone.gain.value = .05; const f = ac.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = 170; drone.f = f; for (const h of [41.2, 43.6, 61.9]) { const o = ac.createOscillator(); o.type = 'sawtooth'; o.frequency.value = h; o.connect(f); o.start(); } f.connect(drone); drone.connect(out);
  const s = ac.createBufferSource(); s.buffer = noise; s.loop = true; const w = ac.createBiquadFilter(); w.type = 'bandpass'; w.frequency.value = 420; w.Q.value = .8; hush = ac.createGain(); hush.gain.value = .018; s.connect(w); w.connect(hush); hush.connect(out); s.start(); const l = ac.createOscillator(), lg = ac.createGain(); l.frequency.value = .07; lg.gain.value = 220; l.connect(lg); lg.connect(w.frequency); l.start();
}
export const mute = v => { on = !v; if (out) out.gain.setTargetAtTime(on ? .8 : 0, ac.currentTime, .05); };
export const sleep = v => { if (ac) v ? ac.suspend() : ac.resume(); };
export function mood(fear) { if (!ac) return; drone.gain.setTargetAtTime(.045 + fear * .1, ac.currentTime, .4); drone.f.frequency.setTargetAtTime(150 + fear * 420, ac.currentTime, .4); }
const env = (v, a, d, pan = 0) => { const g = ac.createGain(), t = ac.currentTime; g.gain.setValueAtTime(.0001, t); g.gain.linearRampToValueAtTime(v, t + a); g.gain.exponentialRampToValueAtTime(.0001, t + a + d); if (ac.createStereoPanner) { const p = ac.createStereoPanner(); p.pan.value = Math.max(-1, Math.min(1, pan)); g.connect(p); p.connect(out); } else g.connect(out); return g; };
const tone = (type, f0, f1, v, a, d, pan) => { const o = ac.createOscillator(); o.type = type; o.frequency.setValueAtTime(f0, ac.currentTime); o.frequency.exponentialRampToValueAtTime(Math.max(20, f1), ac.currentTime + a + d); o.connect(env(v, a, d, pan)); o.start(); o.stop(ac.currentTime + a + d + .05); };
const hiss = (type, f0, f1, q, v, a, d, pan) => { const s = ac.createBufferSource(), b = ac.createBiquadFilter(); s.buffer = noise; b.type = type; b.Q.value = q; b.frequency.setValueAtTime(f0, ac.currentTime); b.frequency.exponentialRampToValueAtTime(f1, ac.currentTime + a + d); s.connect(b); b.connect(env(v, a, d, pan)); s.start(0, Math.random()); s.stop(ac.currentTime + a + d + .05); };
export const play = (n, v = 1, pan = 0) => { if (ac && on && v > .02) SFX[n]?.(v, pan); };
const SFX = {
  step(v, p) { hiss('lowpass', 420, 120, 1, .16 * v, .005, .09, p); }, heavy(v, p) { tone('sine', 78, 38, .5 * v, .005, .2, p); hiss('lowpass', 260, 90, 1, .22 * v, .01, .16, p); },
  heart(v) { tone('sine', 62, 40, .7 * v, .008, .13); setTimeout(() => tone('sine', 54, 36, .5 * v, .008, .16), 190); },
  click(v, p) { for (let i = 0; i < 7; i++)setTimeout(() => hiss('bandpass', 1500 - i * 90, 900, 9, .3 * v, .001, .03, p), i * (45 + i * 7)); }, breath(v, p) { hiss('bandpass', 500, 1100, 3, .2 * v, .5, .7, p); },
  door(v) { tone('sawtooth', 130, 260, .05 * v, .15, .3); hiss('bandpass', 700, 240, 6, .25 * v, .12, .35); setTimeout(() => tone('sine', 90, 45, .5 * v, .003, .18), 380); }, knock(v) { for (const t of [0, 260, 520]) setTimeout(() => { tone('sine', 120, 60, .55 * v, .002, .1); hiss('lowpass', 700, 200, 1, .25 * v, .002, .06); }, t); },
  paper(v) { hiss('highpass', 2600, 4800, 1, .16 * v, .02, .2); }, tap(v) { hiss('bandpass', 1900, 1300, 4, .22 * v, .001, .04); }, good(v) { for (const [i, f] of [196, 247, 294].entries()) setTimeout(() => tone('triangle', f, f, .2 * v, .01, .9), i * 130); }, bad(v) { tone('sawtooth', 98, 58, .2 * v, .01, .6); tone('sawtooth', 104, 61, .2 * v, .01, .6); },
  strike(v) { hiss('bandpass', 900, 2600, 2, .35 * v, .02, .13); }, hit(v) { tone('square', 110, 40, .25 * v, .002, .18); hiss('lowpass', 1300, 200, 1, .6 * v, .002, .2); setTimeout(() => SFX.howl(v), 120); }, howl(v, p) { tone('sawtooth', 520, 150, .13 * v, .08, .9, p); tone('sawtooth', 548, 143, .13 * v, .08, .9, p); hiss('bandpass', 1500, 500, 3, .2 * v, .05, .8, p); },
  scream(v) { for (const f of [930, 987, 1310, 1420]) tone('sawtooth', f, f * .62, .13 * v, .012, .85); hiss('bandpass', 2600, 900, 1, .5 * v, .01, .7); tone('sine', 70, 32, .7 * v, .005, .7); }, sting(v) { for (const f of [311, 330, 349, 622]) tone('sawtooth', f, f * 1.02, .055 * v, .01, 1.1); }, gore(v) { for (let i = 0; i < 5; i++)setTimeout(() => hiss('lowpass', 900 - i * 90, 180, 5, .4 * v, .004, .09), i * 95); },
  note(v, p) { tone('triangle', p, p, .3 * v, .01, .7); }
};
export const note = f => { if (ac && on) tone('triangle', f, f, .3, .01, .8); };
