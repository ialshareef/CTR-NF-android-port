# The relay for internet rooms (experiment)
From 1.4.0-beta.3. `src/worker.js` is a Cloudflare Worker with one Durable Object per room. It passes encrypted messages between the phones
of a room and cannot read them; the app's side is `port/app/RelayLink.java`. The host's phone stays the room's server (`LanServer`).

**Straight from phone to phone** (`port/app/DirectPath.java`): the phones ask Cloudflare's free STUN servers how they are seen from outside, tell each
other through the relay, and send the game's quick messages directly where both routers allow it, encrypted the same way. A router that takes
another port for everyone (symmetric), but the next one each time, is guessed; two such, or one with random ports against a home router, do not work; then, and while a direct way is silent, the relay carries them. The connections (login, rooms) always use the relay.
`tests/net/DirectTest.java` tries this behind pretended routers.

**Put it on Cloudflare** (the owner of the account signs in; no key goes into this repository or the app):
1. `npx wrangler login`, and accept in the browser.
2. `npx wrangler deploy` in this folder. It prints the relay's address, `https://ctr-rooms.<name>.workers.dev`.

`<name>` is public, in the app too. By itself Cloudflare may take it from the owner's e-mail address: choose a neutral one before the first deploy.
**Public rooms:** a host may ask for its room to be listed (`public {json}` over its own line); `GET /public` answers with the rooms, their codes and players' names. A room leaves the
list with its host, or after 150 seconds of silence. The app uses only its own relay for these. `tests/net/PublicTest.java URL` tries it (`npx wrangler dev`, or on Cloudflare).
**Your own relay with the published app:** after the deploy, choose Multiplayer → Over the internet → Service → My own service… and type the address without `https://`.
It goes into the codes of the rooms you open, so your friends set nothing. The app checks that `GET /` answers 404 with "CTR port relay"; do not change that answer.

The app reads its own address from `ctrnf.relay` in `port/app/AndroidManifest.xml` (`wss://...`); while that is empty it offers no internet rooms.
The address there is this project's own relay: if you build a changed app of your own, put in the address of your own relay, or leave it empty.
About 40 joins a minute from one address (`JOINS`). Cloudflare counts loosely: on 2026-12-28 the first refusal
came after about 140 joins in 36 seconds, so this slows a flood down but does not protect the daily share. To end the service for old versions, answer 410: the app then asks for an update.

Use the Workers **Free** plan: when its daily share is used up, requests fail until the next day instead of costing money.

**A computer in a room (for tests):** `tests/net/RoomGuest.java` is a computer's way into a room; `PingWindow.java` shows its ping, jitter, loss and way in a small window over
the game. Drag it anywhere, double-click hides it.

**Tests:** `tests/net/net-test.sh` (phones as separate networks, with a stand-in for the relay, delay and loss) and `tests/net/worker_test.py`
(this code with stand-ins for Cloudflare's classes). Neither has tried Cloudflare itself or the game.

**On Cloudflare (2026-12-27):** `relay-check.mjs` passed from one computer. There and back between two "players" took 310 ms in
the middle (95%: about 350-370), so about 155 ms one way: the address `workers.dev` was reached through Marseille. In the first minutes after the
first deploy Cloudflare itself answered some requests with 404 and "error code: 1042"; the app must not take that for "no such room".
