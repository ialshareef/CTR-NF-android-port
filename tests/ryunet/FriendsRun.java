package dev.ctrnf.testapp;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

/** The app's side for friends_test.py: "show" prints what Friends read, in the words of the file; "send" ends a group of orders. */
final class FriendsRun {
    public static void main(String[] a) throws Exception {
        Friends f = new Friends(new File(a[0]));
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        for (String l; (l = in.readLine()) != null; ) {
            if (l.equals("send")) { while (!f.send()) Thread.sleep(50); System.out.println("sent"); }
            else if (l.equals("show")) System.out.println(show(f.read()));
            else try { f.ask(l); } catch (IllegalArgumentException e) { /* the test asks for some that must not go out */ }
        }
    }
    private static String show(Friends.View v) {
        StringBuilder s = new StringBuilder("state " + v.state);
        for (Friends.Friend f : v.friends) s.append("|friend ").append(f.online ? 1 : 0).append(' ').append(f.players).append(' ').append(f.max).append(' ').append(f.closed ? 1 : 0).append(' ').append(f.name);
        for (String n : v.incoming) s.append("|incoming ").append(n);
        for (String n : v.outgoing) s.append("|outgoing ").append(n);
        for (String n : v.invited) s.append("|invited ").append(n);
        for (Friends.Found p : v.found) s.append("|player ").append(p.online ? 1 : 0).append(' ').append(p.relation).append(' ').append(p.name);
        for (Friends.Note n : v.notes) s.append("|note ").append(n.number).append(' ').append(n.kind).append(' ').append(n.text.replace('|', '/'));
        return s.toString();
    }
}
