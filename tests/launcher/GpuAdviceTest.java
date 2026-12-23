package dev.ctrnf.testapp;

/** Who gets the 720p suggestion of the Play page (GpuAdvice). Run: tests/launcher/run.sh */
public class GpuAdviceTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    public static void main(String[] args) {
        Object[][] names = {{"Adreno (TM) 750", 750}, {"Adreno (TM) 740", 740}, {"adreno 730", 730}, {"Adreno (TM) 660", 660}, {"Adreno (TM) 830", 830},
            {"FD750", 0}, {"Mali-G720", 0}, {"Mali-G715-Immortalis MC11", 0}, {"Xclipse 940", 0}, {"PowerVR D-Series 750", 0}, {"Adreno (TM) 7500", 0}, {"Adreno", 0}, {"", 0}, {null, 0}};
        for (Object[] n : names) {
            int got = GpuAdvice.adreno((String) n[0]);
            check(got == (Integer) n[1], n[0] + " is " + got);
            check(GpuAdvice.suggest((String) n[0], false, null, null) == (got / 100 == 7), n[0] + ": only an Adreno 7xx gets it");
            check(!GpuAdvice.suggest((String) n[0], true, null, null), n[0] + ": never over a choice already made");
            check(!GpuAdvice.suggest((String) n[0], false, "kept", null), n[0] + ": never twice");
            check(!GpuAdvice.suggest((String) n[0], false, null, "no files"), n[0] + ": never while 720p cannot be used");
        }
        System.out.println("GpuAdviceTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
