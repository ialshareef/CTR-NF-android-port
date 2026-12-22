package dev.ctrnf.testapp;

/** CTR Nitro-Fueled's 48 trophies (both editions share the list), generated from OCTR's src/ctr_trophies.h
 *  (GPL-2.0-or-later): id, grade, the name in the game (English), what to do (English, Arabic; the other languages from
 *  the language table). Which are unlocked is read from the runtime's
 *  trophies/<TITLE_ID>/unlocked.txt in the save folder; nothing here unlocks anything. */
final class Trophies {
    private static String[] row(String id, String grade, String name, String[] what) { return new String[] {id, grade, name, what[0], what[1]}; }
    static final String[][] LIST = {
        row("0", "P", "Woah!", L.pair("اجمع كل الجوائز الأخرى.", "Earn every other trophy.")),
        row("1", "B", "Off to a Good Start", L.pair("افز بأول سباق لك في المغامرة.", "Win your first Adventure race.")),
        row("2", "B", "Crazier than the Ripper", L.pair("اهزم Ripper Roo في المغامرة.", "Beat Ripper Roo in Adventure.")),
        row("3", "B", "Me Fast, You Slow", L.pair("اهزم Papu Papu في المغامرة.", "Beat Papu Papu in Adventure.")),
        row("4", "B", "Komodone", L.pair("اهزم Komodo Joe في المغامرة.", "Beat Komodo Joe in Adventure.")),
        row("5", "B", "Why don't you get a job?", L.pair("اهزم Pinstripe في المغامرة.", "Beat Pinstripe in Adventure.")),
        row("6", "S", "Interstellar Challenge", L.pair("اهزم Nitros Oxide للمرة الأولى.", "Beat Nitros Oxide for the first time.")),
        row("7", "G", "Galaxy's Fastest", L.pair("اهزم Nitros Oxide مرة ثانية مع إكمال المغامرة بنسبة 100%.", "Beat Nitros Oxide again with Adventure at 100%.")),
        row("8", "B", "Arena Explorer", L.pair("أكمل تحدي الكريستال في المغامرة.", "Complete a Crystal Challenge in Adventure.")),
        row("9", "B", "Spare Change", L.pair("افز بتحدي CTR في المغامرة.", "Win a CTR Challenge in Adventure.")),
        row("10", "B", "Sprinter", L.pair("افز بسباق الأثر في المغامرة.", "Win a Relic Race in Adventure.")),
        row("11", "B", "Booyah, Grandma!", L.pair("افز بكأس في المغامرة.", "Win a Cup in Adventure.")),
        row("12", "S", "Relic Collector", L.pair("احصل على أدنى أثر على الأقل في كل مضمار من المغامرة.", "Earn at least the lowest Relic on every Adventure track.")),
        row("13", "S", "Gem Collector", L.pair("افز بكؤوس الجواهر الخمس كلها.", "Win all five Gem Cups.")),
        row("14", "S", "Token Collector", L.pair("اجمع كل رموز CTR.", "Collect every CTR Token.")),
        row("15", "B", "Photo Finish", L.pair("أنهِ السباق متقدمًا على الثاني بأقل من 0.3 ثانية.", "Finish less than 0.3 s ahead of second place.")),
        row("16", "B", "BOOM!", L.pair("أصب خصمين بقنبلة بولينغ واحدة.", "Hit two opponents with one Bowling Bomb.")),
        row("17", "B", "Super Boost!", L.pair("نفّذ دفعة خارقة.", "Perform a Super Boost.")),
        row("18", "B", "Expert Dodger", L.pair("اهزم زعيمًا دون أن تصيبك أسلحته.", "Beat a boss without being hit by its Power-Ups.")),
        row("19", "B", "Drifter", L.pair("انجرف 15 مرة متتالية.", "Drift 15 times in a row.")),
        row("20", "S", "Master Drifter", L.pair("نفّذ خمس دفعات توربو ثلاثية متتالية.", "Chain five triple Turbo Boosts in a row.")),
        row("21", "B", "Burning Rubber!", L.pair("نفّذ 500 دفعة انجراف في المجموع.", "Perform 500 Drift Boosts in total.")),
        row("22", "S", "Yeeee HAW!", L.pair("أكمل المغامرة على المستوى الصعب.", "Complete Adventure on Hard.")),
        row("23", "B", "Hyper Speed", L.pair("افز بعد أن كنت الأخير في اللفة الأخيرة.", "Win after being last on the final lap.")),
        row("24", "B", "Rear-viewed", L.pair("صُدّ صاروخًا بقارورة وبصندوق وبقنبلة بولينغ.", "Block a missile with a Beaker, a Crate and a Bowling Bomb.")),
        row("25", "S", "The New Time-Master", L.pair("تفوّق على كل أزمنة N. Tropy في تحدي الزمن.", "Beat every N. Tropy Time Trial time.")),
        row("26", "G", "Gasmoxian Slug", L.pair("تفوّق على كل أزمنة Nitros Oxide في تحدي الزمن.", "Beat every Nitros Oxide Time Trial time.")),
        row("27", "B", "Natural", L.pair("افز بسباق دون استعمال أي سلاح.", "Win a race without using any Power-Ups.")),
        row("28", "S", "Nitrostalgia", L.pair("افز بالمركز الأول في كل مضامير CTR وCNK.", "Win first place on every CTR and CNK track.")),
        row("29", "B", "Can't Hide From Me", L.pair("أصب خصمًا بالصواريخ الثلاثة كلها من الصاروخ الثلاثي.", "Hit an opponent with all three missiles of a Triple Missile.")),
        row("30", "B", "Weapon Technician", L.pair("استعمل كل سلاح مرة واحدة.", "Use every Power-Up once.")),
        row("31", "B", "Dungeon Vaulter", L.pair("استعمل الطريق المختصر في Cortex Castle.", "Use the Cortex Castle shortcut.")),
        row("32", "B", "Arctic Hurdler", L.pair("استعمل الطريق المختصر في Polar Pass.", "Use the Polar Pass shortcut.")),
        row("33", "B", "Winter Time Off-Roading", L.pair("استعمل الطرق المختصرة الأربعة في Blizzard Bluff في سباق واحد.", "Use all four Blizzard Bluff shortcuts in one race.")),
        row("34", "B", "Pyramid Parkour", L.pair("استعمل الطريقين المختصرين في Papu's Pyramid في سباق واحد.", "Use both Papu's Pyramid shortcuts in one race.")),
        row("35", "B", "Puddle Hopper", L.pair("استعمل الطريق المختصر في Crash Cove.", "Use the Crash Cove shortcut.")),
        row("36", "B", "Half-Pipe Karting", L.pair("استعمل الطريق المختصر في Sewer Speedway.", "Use the Sewer Speedway shortcut.")),
        row("37", "B", "Let me in!", L.pair("استعمل الطريق المختصر في Tiger Temple.", "Use the Tiger Temple shortcut.")),
        row("38", "B", "Minekarting", L.pair("استعمل الطريق المختصر في Dragon Mines دون أن تُسحق.", "Use the Dragon Mines shortcut without being crushed.")),
        row("39", "B", "I know the way!", L.pair("احصل على جوائز الطرق المختصرة الثماني كلها.", "Earn all eight shortcut trophies.")),
        row("40", "B", "Juiced Up!", L.pair("استعمل كل سلاح معزّز مرة واحدة.", "Use every Juiced Up Power-Up once.")),
        row("41", "S", "Unstoppable", L.pair("حافظ على دفعتك لفة كاملة.", "Keep your boost active for a whole lap.")),
        row("42", "B", "The Dominator!", L.pair("افز بمباراة في كل طور من أطوار المعركة.", "Win a match in each Battle mode.")),
        row("43", "B", "Get off me!", L.pair("تخلّص من صندوق TNT.", "Escape a TNT crate.")),
        row("44", "B", "Alchemist", L.pair("أصب خصمًا مباشرة بقارورة ترميها.", "Hit an opponent directly with a thrown Beaker.")),
        row("45", "B", "That's How I Roll", L.pair("خصّص سيارتك.", "Customize your kart.")),
        row("46", "S", "Is everyone here?", L.pair("افتح كل شخصيات القائمة الأصلية.", "Unlock every character from the original roster.")),
        row("47", "B", "Oh, Shiny!", L.pair("أكمل كل تحديات الكريستال (CTR وCNK).", "Complete every Crystal Challenge (CTR and CNK).")),
    };
}
