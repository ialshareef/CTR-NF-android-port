package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The public rooms the relay lists (relay/src/worker.js): internet rooms anyone may join without being given a code. What the
 *  list says comes from strangers, so only what looks right is taken from it. Plain Java. */
final class PublicRooms {
    static final class Room {
        final WifiClient.Link link; final String code, edition, build; final boolean playing; final long since; final List<String> players = new ArrayList<>();
        private Room(WifiClient.Link link, Map<String, Object> m) {
            this.link = link; code = MiniJson.text(m, "code"); edition = MiniJson.text(m, "edition"); build = MiniJson.text(m, "build");
            playing = MiniJson.text(m, "state").equals("playing"); since = MiniJson.number(m, "since", 0);
        }
    }

    /** The relay refuses for now: too many questions, or its day is used up. */
    static final class Busy extends IOException { Busy() { super("busy"); } }

    static List<Room> read(String json) {
        List<Room> all = new ArrayList<>();
        for (Object x : MiniJson.array(MiniJson.object(MiniJson.parse(json)).get("rooms"))) {
            Map<String, Object> m = MiniJson.object(x);
            WifiClient.Link l = WifiClient.Link.of(MiniJson.text(m, "code"));
            if (l == null || l.secret == null || l.service != null) continue; // never to another relay than the list's own
            Room r = new Room(l, m);
            for (Object n : MiniJson.array(m.get("players"))) if (n instanceof String && ((String) n).matches("[A-Za-z0-9_-]{3,16}") && r.players.size() < LanRoom.MAX) r.players.add((String) n);
            if (!r.players.isEmpty()) all.add(r);
        }
        return all;
    }
    /** relay: wss://host (ws:// for tests). Not on the UI thread. */
    static List<Room> fetch(URI relay) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new java.net.URL(("ws".equals(relay.getScheme()) ? "http://" : "https://") + relay.getAuthority() + "/public").openConnection();
        h.setInstanceFollowRedirects(false);
        h.setUseCaches(false);
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        try {
            int status = h.getResponseCode();
            if (status == 429) throw new Busy();
            if (status != 200) throw new IOException("the list is not there (" + status + ")");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 1 << 20) throw new IOException("too long a list"); }
            }
            try { return read(new String(o.toByteArray(), StandardCharsets.UTF_8)); } catch (IllegalArgumentException e) { throw new IOException("not a list"); }
        } finally { h.disconnect(); }
    }
    /** Those this game can join now: the fullest first, then the oldest. */
    static List<Room> fitting(List<Room> all, String edition, String build) {
        List<Room> some = new ArrayList<>();
        for (Room r : all) if (r.edition.equals(edition) && r.build.equals(build) && r.players.size() < LanRoom.MAX) some.add(r);
        some.sort(Comparator.<Room>comparingInt(r -> -r.players.size()).thenComparingLong(r -> r.since).thenComparing(r -> r.code));
        return some;
    }
    /** Two who came at the same moment have each opened a room: the later one goes to the older. null: mine is not listed yet, or stays. */
    static Room older(List<Room> all, String mine, String edition, String build) {
        Room me = null;
        for (Room r : all) if (r.code.equals(mine)) me = r;
        if (me == null) return null;
        Room best = null;
        for (Room r : fitting(all, edition, build)) if (r.since < me.since || r.since == me.since && r.code.compareTo(mine) < 0) if (best == null || r.since < best.since) best = r;
        return best;
    }
    static boolean lists(List<Room> all, String mine) { for (Room r : all) if (r.code.equals(mine)) return true; return false; }
    static int people(List<Room> all, String edition, String build) { int n = 0; for (Room r : all) if (r.edition.equals(edition) && r.build.equals(build)) n += r.players.size(); return n; }

    /** What the host tells the relay of its room. */
    static String card(LanRoom room, String code) {
        StringBuilder b = new StringBuilder();
        boolean playing = false;
        for (LanRoom.Player p : room.players()) if (!p.asked) { b.append(b.length() == 0 ? "" : ",").append(LanWire.json(p.name)); playing |= p.playing; }
        return "public {\"code\":" + LanWire.json(code) + ",\"edition\":" + LanWire.json(room.edition) + ",\"build\":" + LanWire.json(room.build) + ",\"state\":\"" + (playing ? "playing" : "open") + "\",\"players\":[" + b + "]}";
    }
}
