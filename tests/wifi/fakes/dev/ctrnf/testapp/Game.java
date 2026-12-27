package dev.ctrnf.testapp;
class Game {
    static volatile Game current;
    boolean wifi = true;
    volatile boolean on = true, quiet;
    volatile long saved;
    static volatile long killedAt;
    boolean running() { return on; }
    void hush(boolean b) { quiet = b; }
    void kill() { on = false; killedAt = System.currentTimeMillis(); }
    long lastSaveWrite() { return saved; }
    void line(String s) { }
}
