package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A small strict JSON reader for what comes from outside (GitHub's release lists, a driver package's meta.json): objects as
 *  Map, arrays as List, numbers as Double. Plain Java, so that the tests on a computer read the same files with the same code
 *  (org.json exists on the phone only). Damaged text, or nesting deeper than 40, is an IllegalArgumentException. */
final class MiniJson {
    private final String s;
    private int at;
    private MiniJson(String s) { this.s = s; }

    static Object parse(String text) {
        MiniJson j = new MiniJson(text.startsWith("\uFEFF") ? text.substring(1) : text);
        Object v = j.value(0);
        j.space();
        if (j.at != j.s.length()) throw j.bad();
        return v;
    }
    @SuppressWarnings("unchecked") static Map<String, Object> object(Object v) { return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<>(); }
    @SuppressWarnings("unchecked") static List<Object> array(Object v) { return v instanceof List ? (List<Object>) v : new ArrayList<>(); }
    /** The text of a string or a number; "" for anything else. */
    static String text(Map<String, Object> o, String key) {
        Object v = o.get(key);
        return v instanceof String ? (String) v : v instanceof Double ? (((Double) v) % 1 == 0 && Math.abs((Double) v) < 1e15 ? String.valueOf(((Double) v).longValue()) : v.toString()) : "";
    }
    static long number(Map<String, Object> o, String key, long other) {
        try { return (long) Double.parseDouble(text(o, key).trim()); } catch (NumberFormatException e) { return other; }
    }

    private IllegalArgumentException bad() { return new IllegalArgumentException("JSON, at " + at); }
    private void space() { while (at < s.length() && " \t\r\n".indexOf(s.charAt(at)) >= 0) ++at; }
    private char next() { if (at >= s.length()) throw bad(); return s.charAt(at++); }
    private Object value(int depth) {
        if (depth > 40) throw bad();
        space();
        char c = next();
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>();
            space();
            if (at < s.length() && s.charAt(at) == '}') { ++at; return m; }
            for (;;) {
                space();
                if (next() != '"') throw bad();
                String k = string();
                space();
                if (next() != ':') throw bad();
                m.put(k, value(depth + 1));
                space();
                char e = next();
                if (e == '}') return m;
                if (e != ',') throw bad();
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<>();
            space();
            if (at < s.length() && s.charAt(at) == ']') { ++at; return l; }
            for (;;) {
                l.add(value(depth + 1));
                space();
                char e = next();
                if (e == ']') return l;
                if (e != ',') throw bad();
            }
        }
        if (c == '"') return string();
        int from = --at;
        while (at < s.length() && ",]} \t\r\n".indexOf(s.charAt(at)) < 0) ++at;
        String w = s.substring(from, at);
        if (w.equals("true")) return Boolean.TRUE;
        if (w.equals("false")) return Boolean.FALSE;
        if (w.equals("null")) return null;
        if (!w.matches("-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?")) throw bad();
        return Double.valueOf(w);
    }
    private String string() {
        StringBuilder b = new StringBuilder();
        for (;;) {
            char c = next();
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            c = next();
            int i = "\"\\/bfnrt".indexOf(c);
            if (i >= 0) b.append("\"\\/\b\f\n\r\t".charAt(i));
            else if (c == 'u' && at + 4 <= s.length()) {
                try { b.append((char) Integer.parseInt(s.substring(at, at + 4), 16)); } catch (NumberFormatException e) { throw bad(); }
                at += 4;
            } else throw bad();
        }
    }
}
