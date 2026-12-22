// Playing together. Everything travels as presence (absolute state), so a lost message never breaks a game,
// and people who may only view the page can still play. Without a connection the game runs alone.
let lobby = null, room = null, timer = 0, dirty = {}; const listeners = new Set();
export const net = {
  code: '', get on() { return !!room; }, get me() { return room?.peers().find(p => p.sameTab)?.peer || 'me'; },
  async ready() { if (lobby) return true; if (!window.claude?.use) return false; try { lobby = await Promise.race([window.claude.use('room'), new Promise(r => setTimeout(() => r(null), 9000))]); } catch { lobby = null; } return !!lobby; },
  async join(code) { if (!await this.ready()) throw new Error('offline'); await this.leave(); room = await lobby.join('g-' + code.toLowerCase()); this.code = code.toUpperCase(); room.onPeers(() => listeners.forEach(f => f()), () => { room = null; listeners.forEach(f => f()); }); },
  async leave() { const r = room; room = null; this.code = ''; dirty = {}; try { await r?.leave(); } catch { /* already gone */ } },
  put(patch) { Object.assign(dirty, patch); },
  tick(now) { if (!room || now - timer < 95 || !Object.keys(dirty).length) return; timer = now; const d = dirty; dirty = {}; room.presence(d).catch(() => { }); },
  others() { return room ? room.peers().filter(p => !p.sameTab && p.kind === 'viewer' && p.presence && Array.isArray(p.presence.p)) : []; },
  watch(f) { listeners.add(f); }
};
