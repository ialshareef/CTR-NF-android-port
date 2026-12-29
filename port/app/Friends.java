package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The friends' and room's part of OCTR's menu. OCTR's own code in the online layer does it all; the loader passes its words
 *  through two files (src/runtime_panel.c in port/patches/0024): view.txt, what there is to show, and do.txt, what the
 *  player chose. This class reads and writes them; QuickPanel shows them.
 *
 *  Plain Java (no Android): tests/launcher/FriendsTest.java, tests/ryunet/friends_test.py. */
final class Friends {
    static final int OFF = 0, WAITING = 1, READY = 2, REFUSED = 3, UNREACHABLE = 4;
    private static final int LONGEST = 1 << 17;

    static final class Friend {
        String name; boolean online, closed; int players, max;
        /** In a room with others: one may ask to come in, unless it takes only whom this friend invites. */
        boolean room() { return online && players > 1; }
    }
    static final class Found { String name, relation; boolean online; }
    static final class Note { long number; int kind; String text; }
    static final class View {
        int state = OFF;
        final List<Friend> friends = new ArrayList<>();
        final List<String> incoming = new ArrayList<>(), outgoing = new ArrayList<>(), invited = new ArrayList<>(), members = new ArrayList<>();
        final List<Found> found = new ArrayList<>();
        final List<Note> notes = new ArrayList<>();
        String query = "", result = "", who = "";
        boolean searching, host, closed;
        String text = "";
    }

    final File dir;
    private final Set<String> orders = new LinkedHashSet<>();
    private long told;
    Friends(File dir) { this.dir = dir; }

    /** An empty folder for a new game. */
    void clear() throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no folder for the friends");
        for (String n : new String[] {"view.txt", "view.part", "do.txt", "do.part", "do.now"}) Files.deleteIfExists(new File(dir, n).toPath());
    }

    static boolean name(String s) { return s.matches("[A-Za-z0-9_-]{1,16}"); }

    /** What there is now; an empty one before the game has said anything. */
    View read() {
        File f = new File(dir, "view.txt");
        try { return f.length() > LONGEST ? new View() : parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); }
        catch (IOException e) { return new View(); }
    }
    /** A line that is not understood is left out, whatever a server put into it. */
    static View parse(String text) {
        View v = new View();
        v.text = text;
        for (String line : text.split("\n")) {
            String[] w = line.split(" ");
            String last = w[w.length - 1];
            try {
                switch (w[0]) {
                    case "state": v.state = Integer.parseInt(w[1]); break;
                    case "friend":
                        if (w.length != 6 || !name(last)) break;
                        Friend f = new Friend();
                        f.online = w[1].equals("1"); f.players = Integer.parseInt(w[2]); f.max = Integer.parseInt(w[3]); f.closed = w[4].equals("1"); f.name = last;
                        v.friends.add(f);
                        break;
                    case "incoming": case "outgoing": case "invited": case "member":
                        if (w.length == 2 && name(last)) (w[0].equals("incoming") ? v.incoming : w[0].equals("outgoing") ? v.outgoing : w[0].equals("invited") ? v.invited : v.members).add(last);
                        break;
                    case "search": if (w.length == 3 && name(last)) { v.searching = w[1].equals("1"); v.query = last; } break;
                    case "player":
                        if (w.length != 4 || !name(last)) break;
                        Found p = new Found();
                        p.online = w[1].equals("1"); p.relation = w[2]; p.name = last;
                        v.found.add(p);
                        break;
                    case "result": if (w.length >= 2) { v.result = w[1]; v.who = w.length == 3 && name(last) ? last : ""; } break;
                    case "room": v.host = true; v.closed = w[1].equals("1"); break;
                    case "note":
                        if (w.length < 3) break;
                        Note n = new Note();
                        n.number = Long.parseLong(w[1]); n.kind = Integer.parseInt(w[2]);
                        String[] all = line.split(" ", 4);
                        n.text = all.length == 4 ? all[3] : "";
                        v.notes.add(n);
                        break;
                    default: break;
                }
            } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) { /* damaged: left out */ }
        }
        return v;
    }

    /** The notes that this game screen has not told yet. */
    List<Note> fresh(View v) {
        List<Note> l = new ArrayList<>();
        for (Note n : v.notes) if (n.number > told) { l.add(n); told = n.number; }
        return l;
    }

    /** Something the player chose: "request NAME", "hidden 1"... Kept until the game has taken what was said before. */
    synchronized void ask(String order) {
        if (!order.matches("(request|accept|decline|remove|invite|join|search|kick) [A-Za-z0-9_-]{1,16}|(hidden|closed) [01]|invite-online")) throw new IllegalArgumentException("no such order");
        orders.remove(order); // the last word counts: "closed 1", "closed 0", "closed 1"
        orders.add(order);
        send();
    }
    /** Hands the game what is waiting; true: nothing waits any more. */
    synchronized boolean send() {
        if (orders.isEmpty()) return true;
        File to = new File(dir, "do.txt"), part = new File(dir, "do.part");
        if (to.exists()) return false; // the game has not taken the last ones yet
        try {
            Files.write(part.toPath(), (String.join("\n", orders) + "\n").getBytes(StandardCharsets.US_ASCII));
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { return false; }
        orders.clear();
        return true;
    }

    /** A note in the player's language, null: nothing to say. The kinds are OCTR's RF_EVENT_* and runtime_panel.c's own. */
    static String say(Note n) {
        String who = L.ltr(n.text);
        switch (n.kind) {
            case 1: return who + L.t(" متصل الآن", " is online");
            case 2: return who + L.t(" يطلب صداقتك", " sent you a friend request");
            case 3: return who + L.t(" يدعوك إلى غرفته", " invites you to their room");
            case 4: return who + L.t(" قبل طلب صداقتك", " accepted your friend request");
            case 5: return L.t("أُرسلت الدعوة: ", "Invitation sent: ") + who;
            case 6: return L.t("لا يوجد صديق متصل الآن.", "No friend is online now.");
            case 7: return who + L.t(" أخرجك من غرفته قبل قليل. حاول بعد ثوانٍ.", " removed you from their room a moment ago. Try again in a few seconds.");
            case 8: return who + L.t(" غرفته مغلقة: اطلب منه دعوة.", " has a closed room: ask them for an invitation.");
            case 9: return who + L.t(" غرفته ممتلئة.", " has a full room.");
            case 10: return who + L.t(" أخرجك من غرفته.", " removed you from their room.");
            case 100: return L.t("رسالة من الخادم: ", "Message from the server: ") + n.text;
            case 101: return who + L.t(" صار مضيف الغرفة.", " is now the host.");
            case 102: return L.t("أنت الآن مضيف الغرفة.", "You are now the host.");
            default: return null;
        }
    }
}
