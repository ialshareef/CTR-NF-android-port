// The relay of internet rooms: a Cloudflare Worker with one Durable Object per room. It passes encrypted messages between the
// phones of a room (up to 8) and keeps nothing: no names, no codes, no log. What it passes on it cannot read (RelayLink.java).
// The exception is a public room: its host asks for it to be listed, with its code and its players' names, for as long as it is there.
//
//   GET /r/<32 hex: the room>   a WebSocket, with X-Room-Token (32 hex, one phone's own) and X-Room-Role (host | guest)
//   GET /public                 the public rooms: {"rooms":[{code, edition, build, state, players, since}]}
//   text to a phone             "me 2": its place; "in 3", "out 3": who came and went
//   text from the host          "public {json}": list this room, or how it is now; to be said again every minute
//   binary                      parts [place:1][length:2][bytes]: to the relay the place is whom for, from the relay whom from
const MOST = 8, MOST_MESSAGE = 1 << 17, OPEN_MS = 6 * 3600e3, PER_SECOND = 400;
const LISTED_MS = 150e3, MOST_LISTED = 200;

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname, from = request.headers.get('CF-Connecting-IP') || '';
    if (path === '/public' && request.method === 'GET') {
      if (env.LISTS && !(await env.LISTS.limit({ key: from })).success) return new Response('', { status: 429 });
      return list(env).fetch('https://list/');
    }
    const m = /^\/r\/([0-9a-f]{32})$/.exec(path);
    if (!m || request.method !== 'GET') return new Response('CTR port relay\n', { status: m ? 405 : 404 });
    if (request.headers.get('Upgrade') !== 'websocket') return new Response('', { status: 426 });
    if (!/^[0-9a-f]{32}$/.test(request.headers.get('X-Room-Token') || '')) return new Response('', { status: 400 });
    // so that one network cannot use up everyone's daily share, or try many rooms; the address is only counted, never kept
    if (env.JOINS && !(await env.JOINS.limit({ key: from })).success) return new Response('', { status: 429 });
    return env.ROOMS.get(env.ROOMS.idFromName(m[1])).fetch(request);
  },
};

const list = env => env.LIST.get(env.LIST.idFromName('all'));

/** What a host says of its room, or null: only what a room's card needs, and nothing that could be anything else. */
function card(text) {
  try {
    const r = JSON.parse(text), ok = (v, p) => typeof v === 'string' && p.test(v);
    if (!ok(r.code, /^CTRNF2:[A-Za-z0-9_-]{67}$/) || !ok(r.edition, /^[A-Z]{4}[0-9]{5}$/) || !ok(r.build, /^[a-z0-9.-]{1,16}$/) || !Array.isArray(r.players)) return null;
    if (r.players.length < 1 || r.players.length > MOST || !r.players.every(n => ok(n, /^[A-Za-z0-9_-]{3,16}$/))) return null;
    return { code: r.code, edition: r.edition, build: r.build, state: r.state === 'playing' ? 'playing' : 'open', players: r.players };
  } catch { return null; }
}

/** The public rooms, in one object for all. A room that is not heard of again falls out by itself. */
export class List {
  constructor(ctx) { this.ctx = ctx; }
  async fetch(request) {
    const now = Date.now();
    this.rooms ??= new Map(Object.entries((await this.ctx.storage.get('rooms')) || {}));
    for (const [id, r] of this.rooms) if (now - r.seen > LISTED_MS) this.rooms.delete(id);
    if (request.method !== 'POST') return new Response(JSON.stringify({ rooms: [...this.rooms.values()].map(({ seen, ...r }) => r) }), { headers: { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' } });
    const { id, room } = await request.json(), had = this.rooms.get(id);
    if (!room) this.rooms.delete(id);
    else if (had || this.rooms.size < MOST_LISTED) this.rooms.set(id, { ...room, since: had?.since ?? now, seen: now });
    await this.ctx.storage.put('rooms', Object.fromEntries(this.rooms));
    return new Response('');
  }
}

export class Room {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
    this.rate = new Map();
    this.said = [];
  }
  /** Puts this room on the list (null: off it). */
  listed(room) { this.ctx.waitUntil(list(this.env).fetch('https://list/', { method: 'POST', body: JSON.stringify({ id: this.ctx.id.toString(), room }) }).catch(() => {})); }
  announce(ws, me, text) {
    const now = Date.now();
    this.said = this.said.filter(t => now - t < 60e3);
    const room = me.place === 1 && text.length < 1000 && text.startsWith('public ') ? card(text.slice(7)) : null;
    if (!room || this.said.push(now) > 40) return;
    if (!me.listed) ws.serializeAttachment({ ...me, listed: true });
    this.listed(room);
  }
  // The places taken are kept with the sockets, so that they are still known after the object slept (hibernation).
  sockets() {
    const all = [];
    for (const ws of this.ctx.getWebSockets()) {
      const who = ws.deserializeAttachment();
      if (who && !who.left && ws.readyState === 1) all.push({ ws, ...who });
    }
    return all;
  }
  async fetch(request) {
    const token = request.headers.get('X-Room-Token'), host = request.headers.get('X-Room-Role') === 'host';
    const all = this.sockets();
    const old = all.find(x => x.token === token); // the same phone again, before its lost line was noticed
    const others = all.filter(x => x !== old);
    let place = old?.place ?? 0;
    if (old && (place === 1) !== host) return new Response('', { status: 409 });
    if (!old) {
      const kept = (await this.ctx.storage.get('places')) || {};
      if (host) {
        if (others.some(x => x.place === 1) || (kept.host && kept.host !== token)) return new Response('', { status: 409 });
        place = 1;
      } else {
        if (!others.some(x => x.place === 1)) return new Response('', { status: 404 });
        const had = kept[token];
        if (had && !others.some(x => x.place === had)) place = had;
        else for (let k = 2; k <= MOST && !place; k++) if (!others.some(x => x.place === k)) place = k;
        if (!place) return new Response('', { status: 409 });
      }
      for (const t of Object.keys(kept)) if (t !== 'host' && kept[t] === place) delete kept[t];
      if (host) kept.host = token; else kept[token] = place;
      await this.ctx.storage.put('places', kept);
      if (host) await this.ctx.storage.setAlarm(Date.now() + OPEN_MS);
    } else this.drop(old.ws, 4000);
    const pair = new WebSocketPair();
    this.ctx.acceptWebSocket(pair[1]);
    pair[1].serializeAttachment({ token, place });
    pair[1].send('me ' + place);
    for (const x of others) {
      pair[1].send('in ' + x.place);
      try { x.ws.send('in ' + place); } catch { /* it is closing */ }
    }
    return new Response(null, { status: 101, webSocket: pair[0] });
  }
  drop(ws, code) {
    const who = ws.deserializeAttachment();
    ws.serializeAttachment({ ...who, left: true });
    try { ws.close(code); } catch { /* closed already */ }
    return who;
  }
  webSocketMessage(ws, message) {
    const me = ws.deserializeAttachment();
    if (!me || me.left) return;
    const now = Math.floor(Date.now() / 1000), r = this.rate.get(ws) || { now, n: 0 };
    if (r.now !== now) { r.now = now; r.n = 0; }
    this.rate.set(ws, r);
    if (++r.n > PER_SECOND || (message.byteLength ?? message.length) > MOST_MESSAGE) return this.left(ws, 1008);
    if (typeof message === 'string') return this.announce(ws, me, message);
    const to = new Map(this.sockets().map(x => [x.place, x.ws])), b = new Uint8Array(message), view = new DataView(message);
    for (let at = 0; at + 3 <= b.length;) {
      const place = b[at], end = at + 3 + view.getUint16(at + 1);
      if (end > b.length) return this.left(ws, 1008);
      const target = place !== me.place && to.get(place);
      if (target) {
        const part = b.slice(at, end);
        part[0] = me.place;
        try { target.send(part); } catch { /* it is closing */ }
      }
      at = end;
    }
  }
  left(ws, code) {
    this.rate.delete(ws);
    const who = ws.deserializeAttachment();
    if (!who || who.left) return;
    this.drop(ws, code);
    if (who.listed) this.listed(null);
    for (const x of this.sockets()) try { x.ws.send('out ' + who.place); } catch { /* it is closing */ }
  }
  webSocketClose(ws) { this.left(ws, 1000); }
  webSocketError(ws) { this.left(ws, 1011); }
  async alarm() { // nobody plays this long: the room ends, and nothing of it stays
    for (const x of this.sockets()) if (this.drop(x.ws, 1001).listed) this.listed(null);
    await this.ctx.storage.deleteAll();
  }
}
