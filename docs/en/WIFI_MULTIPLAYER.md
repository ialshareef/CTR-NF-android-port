# Multiplayer on the same Wi-Fi (beta)

**English** · [العربية](../ar/WIFI_MULTIPLAYER.md)

Race friends in the same place, each on their own phone. One phone opens a room and the others scan its code. It needs no
internet, no account and no public server. From **1.4.0**, under **Multiplayer**.

> **This is still young.** It was tried with one phone and one computer, not yet with two phones. What was tried, and what was not, is listed below. Please [tell us how it went](#send-us-your-notes).

## What you need
- **The same app version** on every Android phone. A beta together with 1.4.0 was not tried.
- **Your own copy of the game on each phone**, update 1.21, all of the **same region**: all USA (CUSA13795) or all Europe (CUSA14876).
- **The same Wi-Fi**, or the hotspot of one of the phones. Guest networks often keep devices apart; those do not work.
- Up to 8 players fit in a room. Only 2 were ever tried.

## Start a race
**The host**
1. Main menu → **Multiplayer** → **Create room**. A code appears.
2. When everyone is in and ready, press **Start race**. The game opens on every phone.
3. In the game: **Online → Private Match → Go to Lobby**. Wait there until the others have joined, then start.

**Everyone else**
1. Main menu → **Multiplayer** → **Join: scan the code**, and point the camera at the host's screen. Without a camera, use
   **Paste a copied code**.
2. Press **Ready** and wait. The game opens by itself when the host starts.
3. In the game: **Online**, then the **friends list**, the host's name, **Join**.

The first time, the game may show its own agreements and an empty save: a room has a save of its own.

**Matchmaking works too**: everyone in the room chooses **Online → Matchmaking → Go to Lobby → Confirm** and meets in one lobby.

**With a computer in the room**: OCTR's PC version has tracks of its own that no phone has. If one of them is chosen, the phone goes back to its lobby, without a message.
Meet again and take another track. If nobody finds you in Matchmaking, leave it and search again: two lobbies in one room do not merge.

**The ping** stands next to the FPS. For everyone's ping by name swipe in from the right edge; the list also appears for some seconds when a
player joins, and on the room page. The host measures it: guests see their own way to the host, and how
the other guests reach the host. Turn it off under **Graphics → Readings over the game (overlay)**.

**Tip:** when the first racer finishes, the game gives everyone else 20 seconds. If that is too short, the host can choose
**Game Settings → Difficulty → No AI** in the lobby.

## Good to know
- **Your main save is neither read nor changed.** Rooms use a separate save.
- **Mods are off** in a room and the game runs at 30 FPS, so that all play the same game.
- **There is no pause.** If you leave the game it goes on, silent. After 3 minutes away it is closed.
- **If Wi-Fi drops during a race, the players are separated** and each goes on alone. Meet again in a new Private Match; the app need not be restarted.
- A code is valid for 10 minutes. The host can make a new one.
- If the Wi-Fi has no internet, turn mobile data off before the race.
- It warms the phone: the test phone reached 45.6 °C on its surface after several races in a row. Take breaks.

## Privacy and safety
- The host's phone is the server, only while its room is open, and only for its own Wi-Fi.
- Only someone who has the code can join. Show it only to people you want in the room.
- The camera is used only to read the code. Pictures are neither kept nor sent.
- **Not hidden:** the game's own traffic. Someone recording the same Wi-Fi could see player names. Use a network you trust.
- The game's files are not changed. While a room's game runs, the app changes it in memory only, so that it signs in at the host's phone.

## What was tried
One phone (REDMAGIC 9 Pro, Android 16) with one computer running OCTR's PC version, on the same network.

**In 1.4.0-beta.2, European edition, the phone as a guest:** the code was scanned, the game opened by itself, and the phone joined the computer's Private Match.
One race on Crash Cove ran to its end on both screens with the clocks less than half a second apart and matching places, and both went on to the podium. The two karts stayed near the start:
this tried the connection, not the driving.

**Before that, in a separate test app with the same Wi-Fi code, USA edition, the phone as the host:**
- The code was scanned with the camera; joining, ready and leaving work.
- A three-lap race on Crash Cove: the player on the phone finished first. The computer's kart was driven by a script and did not finish.
- An incoming app call in the middle of that race: 39 seconds away, and the race went on.
- Wi-Fi lost for about 15 seconds in a race: no crash, but the players were separated.

**In a test build of 1.4.0-beta.4, European edition:** the computer waited in Matchmaking until the phone opened the lobby, and a race began on both. When the computer chose
a track that only the PC version has, the phone went back to its lobby and nothing crashed.

**In 1.4.0-beta.5, European edition, the phone as the host:** a computer joined by Wi-Fi, both met through Matchmaking at once, and they raced on Mystery Caves for more
than four minutes without a break, at about 30 FPS. The race was ended before its finish.

**Not tried:** two phones with each other, more than two players, a phone's hotspot, a phone call, other phones, cups, battles, and long sessions.

## Next: play over the internet
An experiment with it is in 1.4.0: [Race over the internet](INTERNET_ROOMS.md). The rest is a plan, **not a promise, and has no date**.
1. **Now:** make races on the same Wi-Fi dependable with your reports, first of all between two phones.
2. **Then:** more players, other modes, and coming back after a lost connection.
3. **Internet rooms:** dependable between two homes, with a low ping, on a small service of our own. We have also asked one community project for
   permission to use its service and will not connect to it without a yes.

## Send us your notes
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write in the
[Discord community](https://discord.gg/XZSWypEPZ7). Please say:
- the phones (model and Android version), and who was the host;
- the game's region, and the number of players;
- home Wi-Fi or a hotspot;
- how far you came: scan, room, lobby, race, finish;
- what went wrong, and when.

Never send game files, saves or a room code.

## For developers
- The room and its server: `LanRoom`, `LanServer`, `LanWire`. Joining: `WifiClient`, `Qr`, `WifiCamera`. The room's life and screen: `WifiSession`,
  `WifiService`, `WifiActivity`. One start's memory patch: `WifiPatch`, `WifiNames`. All in `port/app`; tests in `tests/wifi`.
- The code holds the host's private address, a port, a random 128-bit value and half of the SHA-256 of the host's key. Requests and answers are proved with HMAC.
- The server is this project's own code (GPL-2.0-or-later). What the game expects was learned from OCTR's GPL client code, our own logs and
  reading the game on our own copy. The author had earlier studied a public PS4 server whose licence forbids competing products; none of its code
  is used or included.
