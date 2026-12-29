package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;

/** The two files between the app and the game's friends (Friends.java): what is read, what is refused, what waits. */
public class FriendsTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static boolean refused(Friends f, String order) { try { f.ask(order); return false; } catch (IllegalArgumentException e) { return true; } }

    public static void main(String[] args) throws Exception {
        Friends.View v = Friends.parse("state 2\nfriend 1 3 8 0 Kart-two\nfriend 1 1 8 0 Alone\nfriend 0 0 8 1 off_line\nincoming A\noutgoing B\ninvited C\n"
            + "search 1 kar\nplayer 1 none Kart3\nresult sent B\nroom 1\nmember D\nnote 4 3 C\nnote 5 100 Maintenance in 5 minutes\nnote 6 102 \n");
        check(v.state == Friends.READY && v.friends.size() == 3 && v.friends.get(0).room() && !v.friends.get(1).room() && !v.friends.get(2).online && v.friends.get(2).closed, "friends");
        check(v.incoming.get(0).equals("A") && v.outgoing.get(0).equals("B") && v.invited.get(0).equals("C") && v.members.get(0).equals("D") && v.host && v.closed, "requests, invitations, room");
        check(v.searching && v.query.equals("kar") && v.found.get(0).relation.equals("none") && v.result.equals("sent") && v.who.equals("B"), "search and result");
        check(v.notes.size() == 3 && v.notes.get(1).text.equals("Maintenance in 5 minutes") && v.notes.get(2).text.isEmpty(), "notes");
        Friends.View bad = Friends.parse("state x\nstate\nfriend 1 1 8 0 a/b\nfriend 1 z 8 0 ok\nfriend 1\nroom\nincoming\nincoming a b\nplayer 1 none <i>\nnote x 1 y\nnote 1\n\nunknown 7\n");
        check(bad.state == Friends.OFF && bad.friends.isEmpty() && bad.incoming.isEmpty() && bad.found.isEmpty() && bad.notes.isEmpty(), "damaged lines are left out");

        File dir = Files.createTempDirectory("friends").toFile(), todo = new File(dir, "do.txt");
        try {
            Friends f = new Friends(new File(dir, "panel"));
            f.clear();
            check(f.dir.isDirectory() && f.read().state == Friends.OFF, "nothing said yet");
            f = new Friends(dir);
            check(f.fresh(v).size() == 3 && f.fresh(v).isEmpty(), "each note is told once");
            f.ask("request Kart-two");
            check(new String(Files.readAllBytes(todo.toPath())).equals("request Kart-two\n") && f.send(), "an order goes out at once");
            f.ask("closed 1"); f.ask("closed 0"); f.ask("closed 1"); f.ask("invite Kart-two");
            check(!f.send(), "the next ones wait until the game has taken it");
            Files.delete(todo.toPath());
            check(f.send() && new String(Files.readAllBytes(todo.toPath())).equals("closed 0\nclosed 1\ninvite Kart-two\n"), "then all go, the last word last");
            check(refused(f, "request a b") && refused(f, "request ../x") && refused(f, "delete A") && refused(f, "hidden 2") && refused(f, "join ") && refused(f, "join A\nremove B")
                && refused(f, "request ABCDEFGHIJKLMNOPQ"), "no other words, no other names");
            f.clear();
            check(!todo.exists(), "a new game starts with none");
            for (int k = 1; k <= 10; ++k) { Friends.Note n = new Friends.Note(); n.kind = k; n.text = "Kart"; String s = Friends.say(n); check(s != null && (k == 6 || s.contains("Kart")), "note " + k); }
            Friends.Note n = new Friends.Note(); n.kind = 77; n.text = "x";
            check(Friends.say(n) == null, "an unknown note says nothing");
        } finally { Saves.deleteTree(dir); }
        System.out.println("FriendsTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
