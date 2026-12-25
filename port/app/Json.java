package dev.ctrnf.testapp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A strict JSON reader for files that come from outside the app (mod packages): objects keep their order, a name given
 *  twice or anything after the end is an error. Values: Map, List, String, Long, Double, Boolean, null. Android's
 *  org.json accepts much more than JSON, and does not run in the tests on a computer. */
final class Json {
    private final String s; private int at;
    private Json(String s) { this.s = s; }

    static Object read(String s) throws IOException {
        Json j = new Json(s);
        Object v = j.value(0);
        j.space();
        if (j.at != s.length()) throw j.bad();
        return v;
    }
    private IOException bad() { return new IOException("mod.json is not valid JSON (character " + at + ")"); }
    private void space() { while (at < s.length() && " \t\r\n".indexOf(s.charAt(at)) >= 0) ++at; }
    private char next() throws IOException { if (at >= s.length()) throw bad(); return s.charAt(at++); }
    private char peek() throws IOException { space(); if (at >= s.length()) throw bad(); return s.charAt(at); }

    private Object value(int depth) throws IOException {
        if (depth > 32) throw bad();
        char c = peek();
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>();
            ++at;
            if (peek() == '}') { ++at; return m; }
            for (;;) {
                if (peek() != '"') throw bad();
                String k = string();
                if (peek() != ':') throw bad();
                ++at;
                if (m.containsKey(k)) throw bad();
                m.put(k, value(depth + 1));
                c = peek(); ++at;
                if (c == '}') return m;
                if (c != ',') throw bad();
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<>();
            ++at;
            if (peek() == ']') { ++at; return l; }
            for (;;) {
                l.add(value(depth + 1));
                c = peek(); ++at;
                if (c == ']') return l;
                if (c != ',') throw bad();
            }
        }
        if (c == '"') return string();
        for (Object[] w : new Object[][] {{"true", true}, {"false", false}, {"null", null}}) if (s.startsWith((String) w[0], at)) { at += ((String) w[0]).length(); return w[1]; }
        int from = at;
        while (at < s.length() && "+-0123456789.eE".indexOf(s.charAt(at)) >= 0) ++at;
        String n = s.substring(from, at);
        if (n.matches("-?(0|[1-9]\\d{0,17})")) return Long.parseLong(n);
        if (n.matches("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?")) return Double.parseDouble(n);
        throw bad();
    }
    private String string() throws IOException {
        StringBuilder b = new StringBuilder();
        ++at;
        for (;;) {
            char c = next();
            if (c == '"') return b.toString();
            if (c < 0x20) throw bad();
            if (c != '\\') { b.append(c); continue; }
            c = next();
            int i = "\"\\/bfnrt".indexOf(c);
            if (i >= 0) { b.append("\"\\/\b\f\n\r\t".charAt(i)); continue; }
            if (c != 'u' || at + 4 > s.length() || !s.substring(at, at + 4).matches("[0-9a-fA-F]{4}")) throw bad();
            b.append((char) Integer.parseInt(s.substring(at, at + 4), 16));
            at += 4;
        }
    }
}
