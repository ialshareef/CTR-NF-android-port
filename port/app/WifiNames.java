package dev.ctrnf.testapp;

/** Every server name that stands in the game or in the loader leads to the room's host, so that no name at all leads
 *  outside (the loader's host_overrides.json; the same table as tests/overrides.py). Plain Java. */
final class WifiNames {
    private WifiNames() { }
    static String table(String host, int port) {
        String web = "http://" + host + ":" + port;
        StringBuilder b = new StringBuilder("{");
        for (String s : new String[] {"prod", "cert", "dev"}) {
            for (String n : new String[] {"lavender-ps4-auth3.%s", "%s.umbrella", "%s.uno", "objectstore.%s", "pipes-%s-glutton.public.aws"}) add(b, n.replace("%s", s) + ".demonware.net", web);
            add(b, "lavender-ps4-lobby." + s + ".demonware.net", host);
        }
        for (String r : new String[] {"us", "eu", "jp", "au"}) add(b, "stun." + r + ".demonware.net", host);
        for (String n : new String[] {"friends.dev.demonware.net", "gunsmith.dev.demonware.net", "vvnetlab01.vvisions.com", "ignition.vvisions.com", "nowhere.com", "havok.com",
            "skylanders.com", "image.api.playstation.com"}) add(b, n, web);
        return b.append("\n}\n").toString();
    }
    private static void add(StringBuilder b, String name, String to) { b.append(b.length() > 1 ? ",\n  \"" : "\n  \"").append(name).append("\": \"").append(to).append('"'); }
}
