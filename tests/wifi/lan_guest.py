"""One synthetic player (the Android loader's network code) beside a real game in the same Wi-Fi room: finds the game's room, asks to be
introduced and waits for its direct answer. Nothing further, no race.
usage: lan_guest.py <server ip> <libbbnet.so> <key.pem> <work dir> <name of the real player>"""
import os, sys
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'lan_test.py')).read().split('A, B = body(')[0])
G = body('mp_g' + os.urandom(3).hex(), 3125); host = G.n.runtime_np_calculate_account_id(sys.argv[5].encode())
G.udp(); G.to(bytes([20, 2, 0]), HOST, 3074); d, _, _ = G.frm(21); G.map = (socket.inet_ntoa(d[3:7]), struct.unpack('<H', d[7:9])[0])
err, r = G.task(138, 14, Buf().str('Delta').u64(host).b); i = r.find(b'\x13\x08\x43\0\0\0')
if check("finds the real game's room", err == 0 and i >= 0, f'{len(r)} bytes'):
    ca = r[i + 6:i + 73]; six = lambda m: socket.inet_aton(m[0]) + struct.pack('<H', m[1])
    cands = {(socket.inet_ntoa(ca[o:o + 4]), struct.unpack('<H', ca[o + 4:o + 6])[0]) for o in range(0, 61) if ca[o] == 172 and 16 <= ca[o + 1] < 32}
    print('addresses in it:', cands)
    for m in sorted(cands):
        ident = os.urandom(14); G.to(bytes([0x0A, 2, 0]) + ident + six(G.map) + six(m), HOST, 3074)
        d, ip, port = G.frm(0x0C, 4); check(f'the real game at {m[0]}:{m[1]} answers it directly', d and (ip, port) == m and d[3:17] == ident, f'{len(d)} bytes from {ip}:{port}')
bad = [n for n, ok in results if not ok]; print(f'{len(results) - len(bad)} of {len(results)} checks passed')
