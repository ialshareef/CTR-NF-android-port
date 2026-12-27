# The relay for internet rooms (experiment)
Not in any release. `src/worker.js` is a Cloudflare Worker with one Durable Object per room. It passes encrypted messages between the phones
of a room and cannot read them; the app's side is `port/app/RelayLink.java`. The host's phone stays the room's server (`LanServer`).

**Put it on Cloudflare** (the owner of the account signs in; no key goes into this repository or the app):
1. `npx wrangler login`, and accept in the browser.
2. `npx wrangler deploy` in this folder. It prints the relay's address, `https://ctr-rooms.<name>.workers.dev`.

Use the Workers **Free** plan: when its daily share is used up, requests fail until the next day instead of costing money.

**Tests:** `tests/net/net-test.sh` (phones as separate networks, with a stand-in for the relay, delay and loss) and `tests/net/worker_test.py`
(this code with stand-ins for Cloudflare's classes). Neither has tried Cloudflare itself or the game.

**On Cloudflare (2026-12-27):** `relay-check.mjs` passed from one computer in Saudi Arabia. There and back between two "players" took 310 ms in
the middle (95%: about 350-370), so about 155 ms one way: the address `workers.dev` was reached through Marseille. In the first minutes after the
first deploy Cloudflare itself answered some requests with 404 and "error code: 1042"; the app must not take that for "no such room".
