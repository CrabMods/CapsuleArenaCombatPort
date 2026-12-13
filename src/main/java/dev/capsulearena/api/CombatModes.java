package dev.capsulearena.api;

import dev.capsulearena.battle.SourceBattleMatchController;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import java.util.function.Predicate;

/** Process-wide factories only. A factory must keep its round state on the owning server. */
public final class CombatModes {
    @FunctionalInterface public interface Factory {
        SourceBattleMatchController create(ServerLevel level, int seconds, int participants);
    }
    private record Registration(Factory factory, Predicate<ServerPlayer> occupied) {}
    private static volatile Map<ResourceLocation,Registration> registrations = Map.of();
    private CombatModes() {}
    public static synchronized void register(ResourceLocation id, Factory factory, Predicate<ServerPlayer> occupied) {
        Objects.requireNonNull(id);
        var next = new LinkedHashMap<>(registrations);
        if (next.putIfAbsent(id, new Registration(Objects.requireNonNull(factory), Objects.requireNonNull(occupied))) != null)
            throw new IllegalStateException("Duplicate combat mode " + id);
        registrations = Collections.unmodifiableMap(next);
    }
    public static Set<ResourceLocation> ids() { return registrations.keySet(); }
    public static boolean occupied(ServerPlayer player) {
        for (var r : registrations.values()) if (r.occupied.test(player)) return true;
        return false;
    }
    /** Returns a fresh preparing scene. The caller owns close(), including on a failed join/start. */
    public static SourceBattleMatchController create(ResourceLocation id, ServerLevel level, int seconds, int participants) {
        var r = registrations.get(id);
        if (r == null) throw new IllegalArgumentException("Unavailable combat mode " + id);
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Combat mode requires the server thread");
        return Objects.requireNonNull(r.factory.create(level,seconds,participants));
    }
}
