package dev.ctrnf.testapp;
import java.net.InetAddress;
import java.nio.file.*;
/** The room server on a computer, for the tests with the loader's network code and with the PC game.
 *  -Dphones=NAME : this player counts as a phone, though it joins as a computer does.
 *  LanHost ADDRESS PREFIX DIR EDITION HOSTNAME [TRACE] : writes DIR/room.properties (port, code, host's key) and DIR/key.pem; yes to every computer. */
public final class LanHost {
    private static void keep(Path to, LanRoom room) {
        StringBuilder b = new StringBuilder();
        for (LanRoom.Player p : room.players()) if (!p.host) b.append(p.name + " " + p.key + " " + p.address + "\n");
        try { Files.write(to, b.toString().getBytes()); } catch (java.io.IOException e) { System.out.println(e); }
    }
    /** The name of -Dphones: from now on a phone. */
    private static void phone(LanRoom.Player p) {
        if (p.name.equals(System.getProperty("phones"))) try { java.lang.reflect.Field k = LanRoom.Player.class.getDeclaredField("kind"); k.setAccessible(true); k.set(p, LanRoom.PHONE); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    public static void main(String[] a) throws Exception {
        LanRoom room = new LanRoom(a[4], a[3], "test", System::currentTimeMillis);
        room.computers(LanRoom.ASK);
        Path d = Paths.get(a[2]), kept = d.resolve("kept.key"), who = d.resolve("kept.players"); // so that a test server can be started again under a running game
        java.security.KeyPair k;
        if (Files.exists(kept)) try (java.io.ObjectInputStream in = new java.io.ObjectInputStream(Files.newInputStream(kept))) { k = (java.security.KeyPair) in.readObject(); }
        else { k = LanWire.newKey(); try (java.io.ObjectOutputStream o = new java.io.ObjectOutputStream(Files.newOutputStream(kept))) { o.writeObject(k); } }
        if (Files.exists(who)) for (String l : Files.readAllLines(who)) { String[] x = l.split(" "); room.ask(x[0], x[1], x[2]); room.answer(x[0], true); }
        LanServer s = new LanServer(room, InetAddress.getByName(a[0]), Integer.parseInt(a[1]), 8080, LanServer.LOBBY, k, x -> { System.out.println(java.time.LocalTime.now().withNano(0) + " " + x); System.out.flush(); });
        s.trace = a.length > 5;
        room.whenChanged(() -> { for (LanRoom.Player p : room.players()) if (p.asked) new Thread(() -> { room.answer(p.name, true); phone(p); }).start(); keep(who, room); System.out.println("room " + room.json()); });
        Files.write(d.resolve("key.pem"), ("-----BEGIN PUBLIC KEY-----\n" + java.util.Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(k.getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----\n").getBytes());
        Files.write(d.resolve("room.properties"), ("port=" + s.httpPort + "\ncode=" + room.code() + "\nhostkey=" + room.host().key + "\n").getBytes());
        while (System.in.read() >= 0) { }
        Thread.sleep(Long.MAX_VALUE);
    }
}
