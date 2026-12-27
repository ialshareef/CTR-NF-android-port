"""pc_key.py LINK KEY.pem : for a computer that is to join a phone's room. LINK is what "Copy the code" gives in the app. Joins for a
moment under another name to get the host's key, checks it against the code, writes it, leaves. The PC version then asks to
join with its own key, and the host says yes on the phone. Prints the host's address. (build: WifiSession.BUILD)"""
import base64, hashlib, hmac, http.client, json, os, sys
def b(n, d): return bytes([n]) + (bytes([len(d)]) if len(d) < 128 else bytes([0x82, len(d) >> 8, len(d) & 255])) + d
def main(link, out, edition='CUSA13795', build='wifi-1'):
    raw = base64.urlsafe_b64decode(link.strip().removeprefix('CTRNF1:') + '==')
    if len(raw) != 38: sys.exit('not a room code')
    host, port, code, mark = '.'.join(map(str, raw[:4])), raw[4] << 8 | raw[5], raw[6:22], raw[22:]
    if not (raw[0] == 10 or raw[0] == 192 and raw[1] == 168 or raw[0] == 172 and 16 <= raw[1] < 32): sys.exit('not a private address')
    proof = lambda key, *lines: hmac.new(key, '\n'.join(lines).encode(), hashlib.sha256).hexdigest()
    def ask(key, path, body='', name=''):
        nonce = os.urandom(16).hex(); c = http.client.HTTPConnection(host, port, timeout=5)
        c.request('POST', path, body.encode(), {'X-Wifi-Proof': nonce + ' ' + proof(key, 'POST', path, nonce, body), **({'X-Wifi-Name': name} if name else {})})
        r = c.getresponse(); text = r.read().decode()
        if r.status != 200: sys.exit('refused: ' + text)
        if r.getheader('X-Wifi-Proof') != nonce + ' ' + proof(key, 'reply', nonce, text): sys.exit('the answer is not the host\'s')
        return json.loads(text), nonce
    a, nonce = ask(code, '/wifi/join', json.dumps({'name': 'pc_key', 'edition': edition, 'build': build}))
    ask(proof(code, 'player', nonce, a['name']).encode(), '/wifi/leave', name=a['name'])
    m = bytes.fromhex(a['modulus'])
    if hashlib.sha256(m).digest()[:16] != mark: sys.exit('the key is not the one of the code')
    rsa = b(0x30, b(2, b'\0' + m) + b(2, b'\1\0\1'))
    der = b(0x30, bytes.fromhex('300d06092a864886f70d0101010500') + b(3, b'\0' + rsa))
    open(out, 'w').write('-----BEGIN PUBLIC KEY-----\n' + '\n'.join(base64.b64encode(der).decode()[i:i + 64] for i in range(0, 400, 64)).strip() + '\n-----END PUBLIC KEY-----\n')
    print(host, port)
if __name__ == '__main__': main(*sys.argv[1:])
