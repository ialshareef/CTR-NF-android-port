package dev.ctrnf.testapp;
import java.awt.*; import java.net.*; import java.nio.file.*; import javax.swing.*;
/** RoomHost RELAY_URL CONTROLFILE usa|eu : an internet room's host on a computer (no game by itself). CONTROLFILE: "start" or "stop". Its code is in a window and in link.txt, its key in key.pem beside the control file. Any computer is let in. Ends after 25 minutes. */
public final class RoomHost {
    static volatile boolean[][] q; static volatile String line = "";
    public static void main(String[] a) throws Exception {
        LanRoom room = new LanRoom("PC_host", a[2].equals("eu") ? "CUSA14876" : "CUSA13795", "net-1", System::currentTimeMillis); room.computers(LanRoom.ASK); java.security.KeyPair key = LanWire.newKey();
        InetAddress ip = RelayLink.address(1); byte[] secret = LanWire.random(16);
        LanServer s = new LanServer(room, ip, 24, 8080, LanServer.LOBBY, key, x -> System.out.println(java.time.LocalTime.now().withNano(0) + " " + x));
        Runnable code = () -> { try { String l = new WifiClient.Link(ip, s.httpPort, room.codeKey(), WifiClient.print(s.modulus()), secret).toString(); q = Qr.draw(l.getBytes("UTF-8")); Files.write(Paths.get(a[1]).resolveSibling("link.txt"), l.getBytes("UTF-8")); } catch (Exception e) { System.out.println(e); } };
        code.run();
        JPanel p = new JPanel() { @Override protected void paintComponent(Graphics g) {
            g.setColor(Color.WHITE); g.fillRect(0, 0, getWidth(), getHeight());
            boolean[][] m = q; int n = m.length, c = (Math.min(getWidth(), getHeight() - 90)) / (n + 8), x0 = (getWidth() - n * c) / 2, y0 = 4 * c;
            g.setColor(Color.BLACK);
            for (int y = 0; y < n; ++y) for (int x = 0; x < n; ++x) if (m[y][x]) g.fillRect(x0 + x * c, y0 + y * c, c, c);
            g.setFont(new Font("Segoe UI", Font.BOLD, 26)); String t = line; g.drawString(t, (getWidth() - g.getFontMetrics().stringWidth(t)) / 2, getHeight() - 30);
        } };
        line = "وجّه كاميرا الهاتف إلى هذا الرمز";
        JFrame f = new JFrame("CTR internet room"); f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); f.setContentPane(p); f.setSize(860, 980); f.setLocationRelativeTo(null); f.setAlwaysOnTop(true); f.setVisible(true);
        room.whenChanged(() -> { for (LanRoom.Player pl : room.players()) if (pl.asked) new Thread(() -> room.answer(pl.name, true)).start(); System.out.println(java.time.LocalTime.now().withNano(0) + " room " + room.json()); line = room.players().size() > 1 ? "انضم الهاتف" : "وجّه كاميرا الهاتف إلى هذا الرمز"; p.repaint(); });
        Path c = Paths.get(a[1]); RelayLink relay = new RelayLink(new URI(a[0]), secret, true, new int[] {s.httpPort, LanServer.LOBBY}, x -> System.out.println(java.time.LocalTime.now().withNano(0) + " " + x)); long told = 0;
        Files.write(c.resolveSibling("key.pem"), ("-----BEGIN PUBLIC KEY-----\n" + java.util.Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(key.getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----\n").getBytes());
        System.out.println("ready"); long end = System.currentTimeMillis() + 25 * 60_000;
        while (System.currentTimeMillis() < end) {
            Thread.sleep(300); room.sweep(); if (System.currentTimeMillis() - told > 15_000) { told = System.currentTimeMillis(); System.out.println("relay " + relay.ping + " ms, " + relay.messagesOut + " messages, " + relay.bytesOut / 1024 + " KB out, " + relay.bytesIn / 1024 + " in, " + relay.dropped + " left out"); }
            if (room.codeLeft() < 60_000) { room.newCode(); code.run(); p.repaint(); System.out.println("new code"); }
            if (Files.exists(c)) { String x = new String(Files.readAllBytes(c)).trim(); Files.delete(c); System.out.println("do " + x); if (x.equals("start")) room.start(true); if (x.equals("stop")) break; }
        }
        room.close(); Thread.sleep(1500); s.close(); relay.close(); System.exit(0);
    }
}
