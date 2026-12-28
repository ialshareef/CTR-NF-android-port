package dev.ctrnf.testapp;
import java.awt.*; import java.awt.event.*; import java.util.function.Supplier; import javax.swing.*;
/** A small window over the game on a computer: ping with signal bars, jitter, loss, the way, each player's own ping, and what is wrong, with the same limits as on the
 *  phone. It stays in front without taking the keyboard; drag it to another place, rest the mouse on it for the players' list, double-click to hide it. */
final class PingWindow extends JPanel {
    static final Color GOOD = new Color(0x5BE36B), MIDDLE = new Color(0xFFC83D), BAD = new Color(0xFF5B4D), GREY = new Color(0xB8C4D6);
    /** Each player's ping: while the mouse is on the window, and for some seconds when somebody has joined. */
    private final Quality.Came came = new Quality.Came();
    private boolean over, list;
    private final Quality.Trouble trouble = new Quality.Trouble();
    private Quality.Health h = new Quality.Health();
    PingWindow() { setPreferredSize(new Dimension(252, 76 + 18 * 7)); setOpaque(false); }

    static void show(Supplier<Quality.Health> health) {
        if (GraphicsEnvironment.isHeadless()) return;
        SwingUtilities.invokeLater(() -> {
            JWindow w = new JWindow();
            PingWindow p = new PingWindow();
            w.setAlwaysOnTop(true); w.setFocusableWindowState(false); w.setBackground(new Color(0, 0, 0, 0)); w.add(p); w.pack();
            Rectangle s = w.getGraphicsConfiguration().getBounds(); w.setLocation(s.x + s.width - w.getWidth() - 24, s.y + 48);
            Point[] from = {null};
            MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { from[0] = e.getPoint(); }
                @Override public void mouseDragged(MouseEvent e) { w.setLocation(e.getXOnScreen() - from[0].x, e.getYOnScreen() - from[0].y); }
                @Override public void mouseEntered(MouseEvent e) { p.over = true; p.list = true; p.repaint(); }
                @Override public void mouseExited(MouseEvent e) { p.over = false; }
                @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) w.setVisible(false); }
            };
            p.addMouseListener(m); p.addMouseMotionListener(m);
            new Timer(500, e -> { p.set(health.get(), System.nanoTime()); w.toFront(); }).start();
            w.setVisible(true);
        });
    }
    void set(Quality.Health now, long at) { h = now; list = came.look(now, at) | over; trouble.look(now.players > 0 || now.lost() ? now : null, at); repaint(); }

    static String ping(Quality.Health h) { return h.lost() || h.ping < 0 ? "-- ms" : h.ping + " ms"; }
    static String second(Quality.Health h) {
        if (h.lost()) return "";
        if (h.players == 0) return "Waiting for players";
        return "JITTER " + (h.jitter < 0 ? "--" : h.jitter + " ms") + (h.wifi ? "   Wi-Fi" : "   LOSS " + (h.loss < 0 ? "--" : h.loss + "%") + "   " + (h.near == h.players ? "Direct" : "Relay"));
    }
    static String warning(Quality.Trouble t) {
        switch (t.kind) { // whose it is stands behind
            case Quality.Trouble.GONE: return "No connection";
            case Quality.Trouble.LOSS: return "Data is getting lost";
            case Quality.Trouble.JITTER: return "Unstable connection";
            case Quality.Trouble.PING: return "High ping";
            default: return "";
        }
    }
    @Override protected void paintComponent(Graphics old) {
        Graphics2D g = (Graphics2D) old;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(10, 16, 28, 205)); g.fillRoundRect(0, 0, getWidth(), 76 + (h.lost() || !list ? 0 : 18 * h.ways.size()), 18, 18);
        int bars = h.bars();
        Color c = bars < 0 ? GREY : bars >= 3 ? GOOD : bars == 2 ? MIDDLE : BAD;
        for (int i = 0; i < 4; i++) { g.setColor(i < bars ? c : new Color(255, 255, 255, 60)); g.fillRoundRect(14 + i * 8, 28 - i * 5, 6, 8 + i * 5, 3, 3); }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12)); g.setColor(GREY); g.drawString("PING", 56, 32);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20)); g.setColor(c); g.drawString(ping(h), 94, 34);
        String w = warning(trouble);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12)); g.setColor(Color.WHITE); g.drawString(second(h), 14, 54);
        if (!w.isEmpty()) { g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12)); g.setColor(trouble.bad ? BAD : MIDDLE); g.drawString("\u26A0 " + w + (trouble.who.isEmpty() ? "" : ": " + trouble.who), 14, 70); }
        java.util.List<Quality.Way> all = h.sorted();
        if (list && !h.lost()) for (int k = 0; k < h.ways.size(); ++k) {
            Quality.Way p = all.get(k); int n = p.bars(), y = 88 + 18 * k;
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12)); g.setColor(Color.WHITE); g.drawString(p.name, 14, y);
            g.setColor(n < 0 ? GREY : n >= 3 ? GOOD : n == 2 ? MIDDLE : BAD); g.drawString(p.text() + (h.wifi || p.near ? "" : " (relay)"), 126, y);
        }
    }
}
