package dev.capsulearena.test;

/** The standalone harness has no add-on scenarios. The batch runner rejects unknown case IDs. */
final class AddonCases {
    static int rejectedSounds() {return 0;}
    static void cleanup() {}
    static void forget(net.minecraft.server.level.ServerPlayer player) {}
    static boolean held() {return false;}
    static String failure() {return null;}
    static void clearKeys() {}
    static void reset(String scenario) {}
    static boolean handles(String scenario) {return false;}
    static Integer tick(String scenario) {throw new IllegalArgumentException(scenario);}
    static boolean tag(String scenario) {return false;}
    static void artifacts(String scenario, com.google.gson.JsonArray artifacts) {}
}
