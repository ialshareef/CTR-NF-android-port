package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** The pieces the Wi-Fi room server (LanServer) is made of: the game's typed fields, its frame protection, and the
 *  proofs. Plain Java, tested on a computer. */
final class LanWire {
    static final SecureRandom RANDOM = new SecureRandom();
    private LanWire() { }

    /** The game's typed fields: a tag byte before each value, all little-endian. */
    static final class Out {
        private final ByteArrayOutputStream b = new ByteArrayOutputStream();
        Out u8(int v) { b.write(3); b.write(v); return this; }
        Out u32(long v) { b.write(8); raw(le32(v)); return this; }
        Out u64(long v) { b.write(10); raw(le64(v)); return this; }
        Out text(String v) { b.write(16); raw(v.getBytes(StandardCharsets.UTF_8)); b.write(0); return this; }
        Out blob(byte[] v) { b.write(19); u32(v.length); return raw(v); }
        Out raw(byte[] v) { b.write(v, 0, v.length); return this; }
        byte[] bytes() { return b.toByteArray(); }
    }
    /** Reads them back; anything else than what is asked for is an IllegalArgumentException. */
    static final class In {
        private final byte[] d; private int at;
        In(byte[] d) { this.d = d; }
        private void tag(int t) { if (at >= d.length || (d[at] & 0xff) != t) throw new IllegalArgumentException("field " + t + " expected at " + at); ++at; }
        private int room(int n) { if (n < 0 || n > d.length - at) throw new IllegalArgumentException("cut short at " + at); int p = at; at += n; return p; }
        int u8() { tag(3); return d[room(1)] & 0xff; }
        long u32() { tag(8); return ByteBuffer.wrap(d, room(4), 4).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xffffffffL; }
        long u64() { tag(10); return ByteBuffer.wrap(d, room(8), 8).order(ByteOrder.LITTLE_ENDIAN).getLong(); }
        boolean isU64() { return at < d.length && d[at] == 10; }
        String text() {
            tag(16);
            int from = at;
            while (at < d.length && d[at] != 0) ++at;
            if (at >= d.length) throw new IllegalArgumentException("text without an end");
            return new String(d, from, at++ - from, StandardCharsets.UTF_8);
        }
        byte[] blob() { tag(19); long n = u32(); if (n > 1 << 16) throw new IllegalArgumentException("blob too long"); int p = room((int) n); return Arrays.copyOfRange(d, p, p + (int) n); }
        byte[] rest() { byte[] r = Arrays.copyOfRange(d, at, d.length); at = d.length; return r; }
    }

    static byte[] le32(long v) { return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) v).array(); }
    static byte[] le64(long v) { return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array(); }
    static byte[] join(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : parts) o.write(p, 0, p.length);
        return o.toByteArray();
    }
    static byte[] random(int n) { byte[] b = new byte[n]; RANDOM.nextBytes(b); return b; }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    static byte[] unhex(String s) {
        if (s.length() % 2 != 0 || !s.matches("[0-9a-fA-F]*")) throw new IllegalArgumentException("not hex");
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; ++i) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    static byte[] hash(String how, byte[]... d) {
        try { MessageDigest m = MessageDigest.getInstance(how); for (byte[] x : d) m.update(x); return m.digest(); }
        catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static byte[] mac(String how, byte[] key, byte[]... d) {
        try { Mac m = Mac.getInstance(how); m.init(new SecretKeySpec(key, how)); for (byte[] x : d) m.update(x); return m.doFinal(); }
        catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    static byte[] sha1mac(byte[] key, byte[]... d) { return mac("HmacSHA1", key, d); }
    static byte[] sha256mac(byte[] key, byte[]... d) { return mac("HmacSHA256", key, d); }
    static String proof(byte[] key, String... lines) { return hex(sha256mac(key, String.join("\n", lines).getBytes(StandardCharsets.UTF_8))); }
    static boolean same(String a, String b) { return a != null && b != null && MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8)); }

    /** n bytes from a secret: HMAC-SHA1 over the last block, a label and a counter from 1. */
    static byte[] expand(byte[] secret, String label, int n) {
        byte[] out = new byte[0], last = out, name = label.getBytes(StandardCharsets.US_ASCII);
        for (int i = 1; out.length < n; ++i) out = join(out, last = sha1mac(secret, last, name, new byte[] {(byte) i}));
        return Arrays.copyOf(out, n);
    }
    static byte[] aes(boolean encrypt, byte[] key, byte[] iv, byte[] d) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/CBC/NoPadding");
        c.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        return c.doFinal(d);
    }

    /** The keys of one lobby connection, both sides from the ticket's session key and everything said so far. */
    static final class Keys {
        final byte[] challenge, clientMac, serverMac, clientKey, serverKey;
        Keys(byte[] sessionKey, byte[] transcript) {
            byte[] secret = sha1mac(hash("SHA-1", transcript), sessionKey), k = expand(secret, "BDDATA", 72);
            challenge = expand(secret, "CLIENTCHAL", 16);
            clientMac = Arrays.copyOf(k, 20); serverMac = Arrays.copyOfRange(k, 20, 40);
            clientKey = Arrays.copyOfRange(k, 40, 56); serverKey = Arrays.copyOfRange(k, 56, 72);
        }
    }
    /** One protected frame, its length first: kind is the byte before the payload. */
    static byte[] seal(byte[] mac, byte[] key, long number, int kind, byte[] payload) throws GeneralSecurityException {
        byte[] plain = join(le32(payload.length), new byte[] {(byte) kind}, payload);
        plain = Arrays.copyOf(plain, (plain.length + 15) / 16 * 16);
        byte[] iv = random(16), body = join(new byte[] {(byte) 0xab, (byte) 0x85}, le32(number), iv, aes(true, key, iv, plain));
        byte[] whole = join(le32(body.length + 8), body);
        return join(whole, Arrays.copyOf(sha1mac(mac, whole), 8));
    }
    /** {kind} + payload of a frame that came (without its length), or an exception: wrong length, number or check. */
    static byte[] open(byte[] mac, byte[] key, long number, byte[] frame) throws GeneralSecurityException {
        int text = frame.length - 30;
        if (text < 16 || text % 16 != 0 || (frame[0] & 0xff) != 0xab || (frame[1] & 0xff) != 0x85) throw new GeneralSecurityException("not a data frame");
        byte[] body = Arrays.copyOf(frame, frame.length - 8), check = Arrays.copyOfRange(frame, frame.length - 8, frame.length);
        if (!MessageDigest.isEqual(check, Arrays.copyOf(sha1mac(mac, le32(frame.length), body), 8))) throw new GeneralSecurityException("wrong check");
        if (ByteBuffer.wrap(frame, 2, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() != (int) number) throw new GeneralSecurityException("a frame out of order");
        byte[] plain = aes(false, key, Arrays.copyOfRange(frame, 6, 22), Arrays.copyOfRange(frame, 22, 22 + text));
        int n = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (n < 0 || n > plain.length - 5) throw new GeneralSecurityException("wrong length inside");
        return Arrays.copyOfRange(plain, 4, 5 + n);
    }

    static KeyPair newKey() throws GeneralSecurityException { KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048); return g.generateKeyPair(); }
    /** The key's 256-byte modulus: what the game keeps of the server's key (WifiPatch). */
    static byte[] modulus(KeyPair k) {
        byte[] m = ((RSAPublicKey) k.getPublic()).getModulus().toByteArray();
        return m.length == 257 ? Arrays.copyOfRange(m, 1, 257) : m;
    }
    static BigInteger exponent(KeyPair k) { return ((RSAPublicKey) k.getPublic()).getPublicExponent(); }
    /** RSA-PSS with SHA-256 and no salt. The algorithm is called RSASSA-PSS on a computer and SHA256withRSA/PSS on Android. */
    static byte[] sign(KeyPair k, byte[] d) throws GeneralSecurityException {
        Signature s;
        try { s = Signature.getInstance("SHA256withRSA/PSS"); } catch (GeneralSecurityException e) { s = Signature.getInstance("RSASSA-PSS"); }
        s.initSign(k.getPrivate()); // first: on Android it picks another signer, and what was set before is lost (a salt of 32 bytes, which the game refuses)
        s.setParameter(new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 0, 1));
        s.update(d);
        return s.sign();
    }

    /** The number a player's name stands for: the same as the loader's runtime_np_calculate_account_id. */
    static long account(String name) {
        byte[] low = name.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
        long h = 0xcbf29ce484222325L;
        for (byte c : low) h = (h ^ (c & 0xff)) * 0x100000001b3L;
        long mix = ByteBuffer.wrap(hash("SHA-256", low)).order(ByteOrder.LITTLE_ENDIAN).getLong() ^ h;
        return 1810000000L + Long.remainderUnsigned(mix, 80000000L);
    }
    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
        return b.append('"').toString();
    }
}
