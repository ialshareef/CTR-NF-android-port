"""host_overrides.json for a private test server: the PC version's own list, and every other server name that stands in
the game or in the loader, so that no name at all leads elsewhere."""
import json, sys
def table(host, port=8080):
    out = {}
    for stage in ('prod', 'cert', 'dev'):
        for n in ('lavender-ps4-auth3.%s', '%s.umbrella', '%s.uno', 'objectstore.%s', 'pipes-%s-glutton.public.aws'):
            out[n % stage + '.demonware.net'] = f'http://{host}:{port}'
        out[f'lavender-ps4-lobby.{stage}.demonware.net'] = host
    for r in ('us', 'eu', 'jp', 'au'):
        out[f'stun.{r}.demonware.net'] = host
    for n in ('friends.dev.demonware.net', 'gunsmith.dev.demonware.net', 'vvnetlab01.vvisions.com', 'ignition.vvisions.com', 'nowhere.com', 'havok.com', 'skylanders.com', 'image.api.playstation.com'):
        out[n] = f'http://{host}:{port}'
    return out
if __name__ == '__main__':
    print(json.dumps(table(sys.argv[1]), indent=2))
