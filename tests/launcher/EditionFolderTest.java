package dev.ctrnf.testapp;

import java.util.Properties;

/** Edition folders (GameFolder): migration of a folder registered before edition folders, one folder per edition
 *  keyed by the verified TITLE_ID (never by the folder's name), which grants are still needed, switching the game
 *  played between editions, and the identity checks before a folder is kept. Settings only: no Android, no files.
 *  Run: tests/launcher/run.sh */
public class EditionFolderTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE;
    static final String TREE_OLD = "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FCTR-EU";
    static final String TREE_PORT = "content://com.android.externalstorage.documents/tree/primary%3Agame%2FCTR-Port";

    /** The settings of a phone set up before edition folders: the EU folder registered and played. */
    static Properties before() {
        Properties a = new Properties();
        a.setProperty("game_source", "folder");
        a.setProperty("folder_tree", TREE_OLD); a.setProperty("folder_doc", "primary:Download/CTR-EU");
        a.setProperty("folder_where", "Download/CTR-EU"); a.setProperty("folder_title", EU); a.setProperty("folder_version", "01.21");
        a.setProperty("folder_name", "Crash Team Racing Nitro-Fueled"); a.setProperty("folder_sha", "39d7"); a.setProperty("folder_sha_key", "1 2");
        a.setProperty("region", "auto"); a.setProperty("lang", "en");
        return a;
    }

    public static void main(String[] args) {
        // Migration: bookkeeping only; the active game and its fingerprint stay exactly as they were.
        Properties a = before();
        Properties was = (Properties) a.clone();
        check(GameFolder.migrate(a), "migrate: an old registration is kept as its edition's folder");
        GameFolder.Slot eu = GameFolder.slot(a, EU);
        check(eu != null && eu.tree.equals(TREE_OLD) && eu.doc.equals("primary:Download/CTR-EU") && eu.version.equals("01.21"), "migrate: the EU slot is the old folder");
        check(GameFolder.slot(a, US) == null, "migrate: no USA slot is invented");
        for (String k : was.stringPropertyNames()) check(was.getProperty(k).equals(a.getProperty(k)), "migrate: key unchanged: " + k);
        check(!GameFolder.migrate(a), "migrate: a second run changes nothing");

        // A folder registered under an unknown title gets no slot; an internal-copy setup (no folder) neither.
        Properties odd = before(); odd.setProperty("folder_title", "CUSA99999");
        check(!GameFolder.migrate(odd) && GameFolder.slot(odd, "CUSA99999") == null, "migrate: unknown titles get no slot");
        Properties internal = new Properties(); internal.setProperty("game_source", "internal"); internal.setProperty("game_dir", "game");
        check(!GameFolder.migrate(internal), "migrate: nothing to do without a registered folder");

        // Picking game/CTR-Port: both editions in one tree; the USA folder is named "EU" on purpose: the slot follows
        // the title given to remember() (the param.sfo's), not the path.
        String r1 = GameFolder.remember(a, US, TREE_PORT, "primary:game/CTR-Port/EU", "game/CTR-Port/EU", "01.21", "CTR");
        check(r1.isEmpty(), "remember: a first USA folder replaces nothing");
        check(GameFolder.slot(a, US).where.equals("game/CTR-Port/EU"), "remember: the slot is the title's, whatever the folder is called");
        String r2 = GameFolder.remember(a, EU, TREE_PORT, "primary:game/CTR-Port/EU2", "game/CTR-Port/EU2", "01.21", "CTR");
        check(r2.equals(TREE_OLD), "remember: a new EU folder reports the tree it replaced");
        check(GameFolder.remember(a, "CUSA99999", TREE_PORT, "x", "x", "01.21", "x").isEmpty() && GameFolder.slot(a, "CUSA99999") == null, "remember: unknown titles refused");

        // Grants: the old tree is still the active folder until the player switches, so it is still in use.
        check(GameFolder.inUse(a, TREE_OLD), "inUse: the active folder's tree is kept");
        check(GameFolder.inUse(a, TREE_PORT), "inUse: an edition folder's tree is kept");
        check(!GameFolder.inUse(a, "content://other"), "inUse: an unrelated tree is not");
        check(!GameFolder.inUse(a, ""), "inUse: empty");
        Properties imp = new Properties(); imp.setProperty("import_uri", "content://copying");
        check(GameFolder.inUse(imp, "content://copying"), "inUse: a copy in progress keeps its tree");

        // Switching the game played: the slot becomes folder_*, the fingerprint is dropped (computed again) for
        // another folder and kept for the same one; the other settings are untouched.
        GameFolder.activate(a, GameFolder.slot(a, US));
        check(a.getProperty("folder_title").equals(US) && a.getProperty("folder_tree").equals(TREE_PORT)
              && a.getProperty("folder_doc").equals("primary:game/CTR-Port/EU") && a.getProperty("game_source").equals("folder"), "activate: USA played");
        check(a.getProperty("folder_sha") == null && a.getProperty("folder_sha_key") == null, "activate: fingerprint dropped for another folder");
        check(a.getProperty("region").equals("auto") && a.getProperty("lang").equals("en"), "activate: other settings untouched");
        check(!GameFolder.inUse(a, TREE_OLD), "inUse: the replaced EU tree is free once nothing reads it");
        Properties same = before(); GameFolder.migrate(same);
        GameFolder.activate(same, GameFolder.slot(same, EU));
        check("39d7".equals(same.getProperty("folder_sha")), "activate: the same folder keeps its fingerprint");
        Properties fromInternal = new Properties(); fromInternal.setProperty("game_source", "internal");
        GameFolder.remember(fromInternal, EU, TREE_OLD, "d", "w", "01.21", "n");
        GameFolder.activate(fromInternal, GameFolder.slot(fromInternal, EU));
        check(fromInternal.getProperty("game_source").equals("folder"), "activate: from the internal copy to a folder");

        // Identity checks before a folder is kept.
        check(GameFolder.editionProblem(US, "01.21", GameInfo.USA_121_SHA) == null, "identity: USA 01.21 with the USA executable");
        check(GameFolder.editionProblem(EU, "01.21", GameInfo.EU_121_SHA) == null, "identity: Europe 01.21 with the EU executable");
        check(GameFolder.editionProblem(US, "01.21", "f".repeat(64)) == null, "identity: an unknown fingerprint is left to the start checks");
        check(GameFolder.editionProblem(US, "01.21", GameInfo.EU_121_SHA) != null, "identity: USA param.sfo with the EU executable refused");
        check(GameFolder.editionProblem(EU, "01.21", GameInfo.USA_121_SHA) != null, "identity: EU param.sfo with the USA executable refused");
        check(GameFolder.editionProblem(US, "01.00", GameInfo.USA_121_SHA) != null, "identity: another version refused");
        check(GameFolder.editionProblem("CUSA99999", "01.21", "") != null, "identity: another title refused");
        check(GameFolder.editionProblem("", "01.21", "") != null, "identity: no title refused");

        check(GameFolder.recommended(EU).equals("game/CTR-Port/EU") && GameFolder.recommended(US).equals("game/CTR-Port/US"), "recommended paths");

        System.out.println("EditionFolderTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
