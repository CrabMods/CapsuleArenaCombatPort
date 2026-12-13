package dev.capsulearena.test;
import com.google.gson.JsonArray;
import net.minecraft.server.level.ServerPlayer;
final class AddonCases {
    static int rejectedSounds() {return dev.capsulearena.arena.client.ArenaTagClient.rejectedSounds();}
    static void cleanup() {
        ArenaCombatParityClientTest.cleanup();
        ArenaRoomClientTest.cleanup();
        ArenaTagClientTest.cleanup();
        ArenaTagHudClientTest.cleanup();
        ArenaGridClientTest.cleanup();
        ArenaGridHudClientTest.cleanup();
        ArenaLeaderClientTest.cleanup();
        ArenaLeaderMarkerClientTest.cleanup();
        ArenaUnitHealthClientTest.cleanup();
    }
    static void forget(ServerPlayer player) {
                dev.capsulearena.arena.battle.SourceRoomService.forget(player);
    }
    static boolean held() { return dev.capsulearena.arena.client.ArenaClient.TAG_KEY.isDown(); }
    static String failure() {
        if(dev.capsulearena.arena.client.ArenaTagClient.view()!=null || dev.capsulearena.arena.client.ArenaTagClient.modal())return "client retained a Tag view or modal key latch";
        return null;
    }
    static void clearKeys() {
        dev.capsulearena.arena.client.ArenaClient.TAG_KEY.setDown(false);
        dev.capsulearena.arena.client.ArenaTagClient.reset();
    }
    static void reset(String scenario) {
        if(ArenaCombatParityClientTest.handles(scenario))ArenaCombatParityClientTest.resetForBatch(scenario);
        if(scenario.equals(ArenaBuiltinUnitClientTest.SCENARIO))ArenaBuiltinUnitClientTest.resetForBatch();
        if (ArenaRoomClientTest.handles(scenario)) ArenaRoomClientTest.resetForBatch();
        if (scenario.equals(ArenaTagClientTest.SCENARIO)) ArenaTagClientTest.resetForBatch();
        if (scenario.equals(ArenaTagHudClientTest.SCENARIO)) ArenaTagHudClientTest.resetForBatch();
        if (scenario.equals(ArenaGridClientTest.SCENARIO)) ArenaGridClientTest.resetForBatch();
        if (scenario.equals(ArenaGridHudClientTest.SCENARIO)) ArenaGridHudClientTest.resetForBatch();
        if (scenario.equals(ArenaLeaderClientTest.SCENARIO)) ArenaLeaderClientTest.resetForBatch();
        if (scenario.equals(ArenaLeaderMarkerClientTest.SCENARIO)) ArenaLeaderMarkerClientTest.resetForBatch();
        if (scenario.equals(ArenaUnitHealthClientTest.SCENARIO)) ArenaUnitHealthClientTest.resetForBatch();
    }
    static boolean handles(String scenario) {
        if (ArenaCombatParityClientTest.handles(scenario)) return true;
        return switch(scenario) {
            case ArenaBuiltinUnitClientTest.SCENARIO -> true;
            case ArenaRoomClientTest.SCENARIO, ArenaRoomClientTest.LEADER_SCENARIO, ArenaRoomClientTest.GRID_SCENARIO, ArenaRoomClientTest.TAG_SCENARIO, ArenaRoomClientTest.PERSONAL_SCENARIO, ArenaRoomClientTest.AI_SCENARIO -> true;
            case ArenaTagClientTest.SCENARIO -> true;
            case ArenaTagHudClientTest.SCENARIO -> true;
            case ArenaGridClientTest.SCENARIO -> true;
            case ArenaGridHudClientTest.SCENARIO -> true;
            case ArenaLeaderClientTest.SCENARIO -> true;
            case ArenaLeaderMarkerClientTest.SCENARIO -> true;
            case ArenaUnitHealthClientTest.SCENARIO -> true;
            default -> false;
        };
    }
    static Integer tick(String scenario) {
        if(ArenaCombatParityClientTest.handles(scenario))return ArenaCombatParityClientTest.tick();
        return switch(scenario) {
            case ArenaBuiltinUnitClientTest.SCENARIO -> ArenaBuiltinUnitClientTest.tick();
            case ArenaRoomClientTest.SCENARIO, ArenaRoomClientTest.LEADER_SCENARIO, ArenaRoomClientTest.GRID_SCENARIO, ArenaRoomClientTest.TAG_SCENARIO, ArenaRoomClientTest.PERSONAL_SCENARIO, ArenaRoomClientTest.AI_SCENARIO -> ArenaRoomClientTest.tick();
            case ArenaTagClientTest.SCENARIO -> ArenaTagClientTest.tick();
            case ArenaTagHudClientTest.SCENARIO -> ArenaTagHudClientTest.tick();
            case ArenaGridClientTest.SCENARIO -> ArenaGridClientTest.tick();
            case ArenaGridHudClientTest.SCENARIO -> ArenaGridHudClientTest.tick();
            case ArenaLeaderClientTest.SCENARIO -> ArenaLeaderClientTest.tick();
            case ArenaLeaderMarkerClientTest.SCENARIO -> ArenaLeaderMarkerClientTest.tick();
            case ArenaUnitHealthClientTest.SCENARIO -> ArenaUnitHealthClientTest.tick();
            default -> throw new IllegalArgumentException(scenario);
        };
    }
    static boolean tag(String scenario) {return ArenaTagClientTest.SCENARIO.equals(scenario);}
    static void artifacts(String scenario, JsonArray artifacts) {
        if(scenario.equals(ArenaBuiltinUnitClientTest.SCENARIO))ArenaBuiltinUnitClientTest.artifacts().forEach(artifacts::add);
        if (ArenaRoomClientTest.handles(scenario)) ArenaRoomClientTest.artifacts(scenario).forEach(artifacts::add);
        if (scenario.equals(ArenaTagClientTest.SCENARIO)) ArenaTagClientTest.artifacts().forEach(artifacts::add);
        if (scenario.equals(ArenaTagHudClientTest.SCENARIO)) ArenaTagHudClientTest.artifacts().forEach(artifacts::add);
        if (scenario.equals(ArenaGridClientTest.SCENARIO)) ArenaGridClientTest.artifacts().forEach(artifacts::add);
        if (scenario.equals(ArenaGridHudClientTest.SCENARIO)) ArenaGridHudClientTest.artifacts().forEach(artifacts::add);
        if (scenario.equals(ArenaLeaderClientTest.SCENARIO)) ArenaLeaderClientTest.artifacts().forEach(artifacts::add);
        if (scenario.equals(ArenaLeaderMarkerClientTest.SCENARIO)) ArenaLeaderMarkerClientTest.artifacts().forEach(artifacts::add);
        if (scenario.equals(ArenaUnitHealthClientTest.SCENARIO)) ArenaUnitHealthClientTest.artifacts().forEach(artifacts::add);
    }
}
