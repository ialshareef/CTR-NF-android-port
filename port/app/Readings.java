package dev.ctrnf.testapp;

import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/** The readings over the game that the player can turn on and off one by one. Kept as "show_" + key in the app's settings; what
 *  was never chosen is as in FIRST: the speed, and the two chips' use, clock and temperature, and in a room the ping, a warning and who joined. The whole overlay has its own switch ("stats"). */
final class Readings {
    static final String[] GAME = {"fps", "use", "clock"}, NET = {"ping", "people", "jitter", "loss", "route", "trouble"}, HEAT = {"skin", "battery", "cpu", "gpu", "thermal"}, MEMORY = {"ram", "game"};
    static final java.util.List<String> FIRST = java.util.Arrays.asList("fps", "use", "clock", "cpu", "gpu", "ping", "trouble", "people");
    static final String[][] GROUPS = {GAME, NET, HEAT, MEMORY};

    static String title(int group) {
        switch (group) {
            case 0: return L.t("السرعة", "Speed");
            case 1: return L.t("الاتصال (في الغرف)", "Connection (in rooms)");
            case 2: return L.t("الحرارة", "Temperature");
            default: return L.t("الذاكرة", "Memory");
        }
    }
    static String name(String key) {
        switch (key) {
            case "fps": return L.t("الإطارات في الثانية (FPS)", "Frames per second (FPS)");
            case "use": return L.t("استهلاك المعالج والرسوميات (%)", "CPU and GPU usage (%)");
            case "clock": return L.t("تردد المعالج والرسوميات (MHz)", "CPU and GPU clock (MHz)");
            case "ping": return L.t("البنق وعلامة الإشارة", "Ping and signal bars");
            case "people": return L.t("إظهار اللاعبين لثوانٍ عند دخول أحد", "Show the players for some seconds when one joins");
            case "jitter": return L.t("التذبذب (Jitter)", "Jitter");
            case "loss": return L.t("فقد البيانات", "Packet loss");
            case "route": return L.t("نوع الاتصال: مباشر أو عبر الخدمة", "Connection type: direct or relay");
            case "trouble": return L.t("تنبيه عند مشاكل الاتصال", "Warning when the connection has a problem");
            case "skin": return L.t("حرارة الجهاز", "Phone temperature");
            case "battery": return L.t("حرارة البطارية", "Battery temperature");
            case "cpu": return L.t("حرارة المعالج (CPU)", "CPU temperature");
            case "gpu": return L.t("حرارة الرسوميات (GPU)", "GPU temperature");
            case "thermal": return L.t("تنبيه النظام عند السخونة", "The system's heat warning");
            case "ram": return L.t("ذاكرة الجهاز (RAM)", "Phone memory (RAM)");
            default: return L.t("ذاكرة اللعبة", "Game memory");
        }
    }
    /** Its short name on the card over the game and on the quick settings' buttons. */
    static String label(String key) {
        switch (key) {
            case "use": return L.t("الاستهلاك", "Usage");
            case "clock": return "MHz";
            case "skin": return L.t("الجهاز", "Device");
            case "battery": return L.t("البطارية", "Battery");
            case "game": return L.t("اللعبة", "Game");
            case "thermal": return L.t("حراري", "Thermal");
            default: return key.toUpperCase(java.util.Locale.ROOT);
        }
    }
    static String setting(String key) { return "show_" + key; }
    static boolean on(Properties app, String key) { return !app.getProperty(setting(key), FIRST.contains(key) ? "1" : "0").equals("0"); }
    static Set<String> chosen(Properties app) {
        Set<String> s = new HashSet<>();
        for (String[] g : GROUPS) for (String k : g) if (on(app, k)) s.add(k);
        return s;
    }
    static int count() { int n = 0; for (String[] g : GROUPS) n += g.length; return n; }
}
