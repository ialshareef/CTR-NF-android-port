# Race over the internet (experiment)

**English** · [العربية](../ar/INTERNET_ROOMS.md)

Race friends who are somewhere else, each on their own phone. One opens an internet room and sends its code; the others paste it. No account and no other
app is needed. From **1.4.0**.

> **This is an experiment.** It was tried with one phone and one computer **in the same home** only, never between two homes. That is what we need you for.
> Friends in the same place: [Multiplayer on the same Wi-Fi](WIFI_MULTIPLAYER.md) needs no internet.

## What you need
- **The same app version** on every phone.
- **Your own copy of the game on each phone**, update 1.21, all of the **same region**: all USA (CUSA13795) or all Europe (CUSA14876).
- Internet on every phone. Wi-Fi is better than mobile data.

## Start a race
**The host**
1. Main menu → **Multiplayer** → **Create internet room** → **Copy the code**, and send it to your friends privately. It is valid for 10 minutes.
2. When everyone is in and ready, press **Start race**.
3. In the game: **Online → Private Match → Go to Lobby**. Wait there until the others have joined, then start.

**Everyone else**
1. Copy the code, then main menu → **Multiplayer** → **Paste a copied code**.
2. Press **Ready** and wait. The game opens by itself when the host starts.
3. In the game: **Online**, then the **friends list**, the host's name, **Join**.

The save, mods, 30 FPS and the missing pause are as in [Multiplayer on the same Wi-Fi](WIFI_MULTIPLAYER.md#good-to-know).

## The public server: no code (trial)
Play with whoever is online, also people you do not know.
1. Main menu → **Multiplayer**. Under **Public server** you see who is online now. Press **Enter the public server**.
2. You are put in a room with the others and see their names. Nobody there? Your phone opens a room, and whoever comes next joins you.
3. Press **Open the game**, then **Online → Matchmaking → Go to Lobby → Confirm**. All in the room who do so meet in one lobby. The race starts by itself from two players on.

- Whoever comes during a race waits on the search screen and joins after it. After two and a half minutes the app opens a lobby for them, which is meant to join the others'
  when their race ends.
- A room holds 8. When it is full, the next player opens another one; the page lists the rooms.
- The first phone hosts the room. **When it leaves, the room ends for everyone**: press **Enter the public server** again.
- Only players with the same region of the game and the same app version meet.
- **Strangers in your room can learn your internet address (IP)**, and everyone who opens the page sees your name. Do not use your real name. There is no way yet to report or remove a player.

## Your own service (optional)
Nobody needs this to play. A player who does not want to depend on the shared daily share can run the small relay in their own free Cloudflare account and
use it for the rooms they open:
1. Set it up as described in [`relay/README.md`](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.4/relay/README.md). This needs a computer and a Cloudflare account; only the host does it.
2. **Multiplayer → Over the internet → Service → My own service…**, and type its address, for example `ctr-rooms.name.workers.dev`. The app asks it once whether it is
   such a relay before saving. **Service** switches back to the app's own at any time.

**Friends set nothing:** the address is in the room's code. The app shows it to them and asks before it connects. Whoever runs a relay can see the IP addresses that
connect to it, but not what is sent. Join only if you trust the sender. All players still need the same app version.

## The ping
The ping stands next to the FPS with four signal bars: the time to the farthest player and back.
- **Green, below 150 ms:** good. **Above 250 ms:** karts may jump.
- The phones try to reach each other **directly**. Where a router does not allow that, the race goes through the relay, and the ping is higher. The app
  chooses by itself, and changes over when a way fails.
- **Everyone's ping by name:** swipe in from the right edge while playing. The list stands in the quick settings, best connection first. It also appears over the
  game for some seconds when a player joins, and on the room page.
- Under it stand, as long as another player is there, **JITTER** (how much the ping changes), **LOSS** (what did not arrive in the last 20 seconds) and
  **Direct** or **Relay**. A warning names what is wrong (no connection, data getting lost, unstable connection or high ping) and, among several players, whose it is.
- Each of these can be turned off: **Graphics → Readings over the game (overlay)**, or while playing in the quick settings.

## Privacy and safety
- **The players of a room can learn each other's internet address (IP)**, because their phones connect directly. Play only with people you trust. The app
  has no switch yet to use the relay only.
- What the phones send each other is encrypted with a key that is in the room's code. The relay passes it on and cannot read it. **Whoever has the code can
  ask to join**, so never post it in public.
- The relay runs on Cloudflare. We keep no names, codes or logs of rooms there, except for open public rooms (below). Cloudflare sees the IP addresses that connect, also when a phone asks its
  servers how it is seen from outside.
- A room with a code is on no list. Only the **public server's** rooms are: for as long as such a room is open, the relay holds its code and its players' names,
  so that others can find it. That also means that whoever runs the relay could join a public room.
- There is no chat.
- It is not connected to Activision's servers, RyuNet or any other service.

## Limits
- The app's service has a **free share per day for everybody together**. When it is used up, no internet room opens until the next day (00:00 UTC). It may be
  changed or ended at any time during this experiment.
- When the line to the service breaks for a moment, the app connects again and keeps the game's connection. When a phone loses the internet altogether for some seconds, the players may still be separated and each goes on alone: meet again in a new Private Match or in Matchmaking.
- A room ends after 6 hours.

## What was tried
One phone (REDMAGIC 9 Pro, Android 16) and one computer running OCTR's PC version, both in the same home, in a separate test app with the same code:
- **Through the relay:** joined, met in the lobby and raced on Crash Cove with matching clocks and places. About 210-245 ms, 30 FPS. Neither player drove three laps.
- **Directly:** lobby and the start of a race, 3-8 ms. That is so low because both were on the same network; between two homes it will be higher.
- **On 2026-12-28**, directly and with the app's present service: joined, met in the lobby and drove part of a race on Crash Cove together. 3-9 ms, loss 0%, 30 FPS.
- **Your own service:** with an address typed in the app, the computer joined through the code alone and a race began. That address was this project's own relay; one in another account was not tried.
- **With pretended routers on a computer:** ordinary home routers reach each other directly; two routers of the strict kind do not and stay on the relay.

- **Matchmaking, on 2026-12-28:** a phone and two computers in one home, in a room on the same Wi-Fi, met in one lobby and drove part of a race on Twilight Tour together.
- **Public server, on 2026-12-28:** the phone entered it, a computer in the same home found it there without a code, and both met through Matchmaking and began a race. 3-9 ms, 30 FPS.
  The same worked with the **European edition** in the published 1.4.0-beta.3. The race was ended after its start both times.
- **A short break of the line:** in the first try the service's line broke for a second and the game lost its connection. That is corrected and passes an automated test that breaks the lines on purpose; it was not seen again with the game itself.
- **In test builds of 1.4.0-beta.4, on 2026-12-28, European edition:** a short race each in an internet room with a code and on the public server, phone and computer in the same home, about 5 ms, close to 30 FPS.

**Not tried:** the public server with strangers, two homes, two phones, more than two players over the internet, mobile data, and a whole race with the direct connection.

## Send us your notes
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write in the [Discord community](https://discord.gg/XZSWypEPZ7):
- the phones, the game's region, and how many players;
- the country of each player (no address), and Wi-Fi or mobile data;
- **the ping, jitter and loss you saw** in the race, and whether it said Direct or Relay;
- how far you came: code, room, lobby, race, finish; and what went wrong.

Never send game files, saves, an IP address or a room code.

## For developers
`RelayLink` (the way through the relay), `DirectPath` (the direct way), and the relay itself in [`relay/`](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.4/relay/README.md). Tests: `tests/net`.
