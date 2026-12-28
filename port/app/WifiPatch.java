package dev.ctrnf.testapp;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** What one start of the game for a Wi-Fi room changes in its memory (a BBPATCH2 file; the game's own files stay as they
 *  are): the key that the login's signature is checked with becomes the host's, and the game does not ask the router to
 *  open ports. And when a computer's lobby goes to one of the tracks that only OCTR's PC version has, the game leaves that
 *  lobby by its own way instead of crashing on a track it does not know. All only where the code around is the known code
 *  of the USA or the European 1.21. */
final class WifiPatch {
    private WifiPatch() { }
    private static final long BASE = 0x400000L, KEY_USA = 0x1becfa1L, KEY_EUROPE = 0x1becf61L, PORTS = 0x195ac4L;
    private static final String BEFORE_KEY = "30 82 01 0a 02 82 01 01 00 ", KEY = "c0 a2 0b 1f 6c b8 1b 12";
    /** In the handler of "load this track": a call whose answer it does not use, and free bytes between two functions, both
     *  the same in the two editions. The call goes there: test r15,r15 (the track); jne +6; pop rax; jmp 0xa233bc (the
     *  handler's own "leave the lobby"); ret. */
    private static final long TRACK = 0xa22ff4L, FREE = 0xa22bd1L;
    private static final String TRACK_CALL = "e8 d8 fb ff ff", TRACK_KNOWN = "4d 85 ff 75 06 58 e9 e0 07 00 00 c3";

    static byte[] make(BootMaker.Elf elf, String title, byte[] modulus) throws IOException {
        if (modulus.length != 256 || (modulus[0] & 0x80) == 0) throw new IOException("not a key of 2048 bits");
        long at = GameInfo.USA.equals(title) ? KEY_USA : GameInfo.EUROPE.equals(title) ? KEY_EUROPE : -1;
        if (at < 0) throw new IOException("not a known edition");
        StringBuilder rest = new StringBuilder(BEFORE_KEY + KEY);
        for (int i = 8; i < 256; ++i) rest.append(" ??");
        List<GamePatches.Line> lines = Arrays.asList(
            new GamePatches.Line(BASE + at, modulus.clone(), rest.toString(), 9),
            new GamePatches.Line(BASE + PORTS, new byte[] {1}, "41 c6 87 e8 00 00 00 00", 7),
            new GamePatches.Line(BASE + TRACK, GamePatches.hex(TRACK_CALL), "e8 a7 bf f2 ff 48 8b 3d 18 0c 0c 02", 0),
            new GamePatches.Line(BASE + FREE, GamePatches.hex(TRACK_KNOWN), "90 90 90 90 90 90 90 90 90 90 90 90 90 90 90 55 48 89 e5", 0));
        for (GamePatches.Line l : lines) if (GamePatches.locate(elf, l) != l.address) throw new IOException("the game's code is not where it was"); // never at a place found by searching
        return GamePatches.compile(elf, lines);
    }
    /** Two patch files as one (the loader takes one): the picture's resolution and the room's. */
    static byte[] merge(byte[] a, byte[] b) throws IOException {
        java.nio.ByteBuffer x = java.nio.ByteBuffer.wrap(a).order(java.nio.ByteOrder.LITTLE_ENDIAN), y = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        if (a.length < 24 || b.length < 24 || !Arrays.equals(Arrays.copyOf(a, 16), Arrays.copyOf(b, 16))) throw new IOException("two patch files of different kinds");
        for (int i = 24; i < a.length; i += 16 + (int) x.getLong(i + 8)) for (int k = 24; k < b.length; k += 16 + (int) y.getLong(k + 8))
            if (x.getLong(i) < y.getLong(k) + y.getLong(k + 8) && y.getLong(k) < x.getLong(i) + x.getLong(i + 8)) throw new IOException("two changes of the same bytes");
        byte[] out = Arrays.copyOf(a, a.length + b.length - 24);
        System.arraycopy(b, 24, out, a.length, b.length - 24);
        java.nio.ByteBuffer.wrap(out).order(java.nio.ByteOrder.LITTLE_ENDIAN).putLong(16, x.getLong(16) + y.getLong(16));
        return out;
    }
}
