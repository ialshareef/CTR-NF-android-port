// relay-check.mjs URL [SECONDS] : the relay itself (wrangler dev, or on Cloudflare) with two or three WebSockets. No phone, no game.
const url = process.argv[2], secs = +(process.argv[3] || 5), hex = () => [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('');
const room = hex(); let bad = 0; const ok = (n, c, x = '') => { console.log((c ? 'PASS ' : 'FAIL ') + n, c ? '' : x); bad += !c; };
const wait = ms => new Promise(r => setTimeout(r, ms));
function open(token, role, r = room) { return new Promise(done => { const w = new WebSocket(url + '/r/' + r, { headers: { 'X-Room-Token': token, 'X-Room-Role': role } }); w.binaryType = 'arraybuffer'; w.log = []; w.onerror = () => done(null); w.onclose = () => { w.gone = true; };
  w.onmessage = m => { if (typeof m.data === 'string') { w.log.push(m.data); if (m.data.startsWith('me')) done(w); } else w.got?.(new Uint8Array(m.data)); }; }); }
const H = hex(), G = hex();
ok('no guest before the host', !await open(G, 'guest'));
const h = await open(H, 'host'), g = await open(G, 'guest'); ok('host 1, guest 2', h?.log[0] === 'me 1' && g?.log[0] === 'me 2', [h?.log, g?.log]);
ok('no second host', !await open(hex(), 'host')); await wait(500); ok('the host is told', h.log.includes('in 2'), h.log);
const trips = []; let sent = 0; g.got = d => { const b = d.slice(); b[0] = 1; g.send(b); }; h.got = d => trips.push(performance.now() - new DataView(d.buffer).getFloat64(3));
for (const end = performance.now() + secs * 1000; performance.now() < end; await wait(40)) { const b = new Uint8Array(3 + 250), v = new DataView(b.buffer); b[0] = 2; v.setUint16(1, 250); v.setFloat64(3, performance.now()); h.send(b); sent++; }
await wait(1500); trips.sort((a, b) => a - b); const at = f => trips[Math.floor(trips.length * f)]?.toFixed(0);
ok('everything comes back', trips.length === sent, trips.length + ' of ' + sent); console.log(`there and back twice through the relay, ms: middle ${at(.5)}, 95% ${at(.95)}, 99% ${at(.99)}, most ${at(.9999)}; ${sent} messages`);
const g2 = await open(G, 'guest'); await wait(600); ok('the same phone again: its place, the old line closed', g2?.log[0] === 'me 2' && g.gone && !h.log.includes('out 2'), [g2?.log, h.log]);
g2.close(); await wait(800); ok('leaving is told', h.log.includes('out 2'), h.log); h.close(); await wait(300); process.exit(bad ? 1 : 0);
