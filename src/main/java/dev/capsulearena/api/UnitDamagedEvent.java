package dev.capsulearena.api;

import dev.capsulearena.battle.SourceBattleMatchController;
import dev.capsulearena.entity.UnitEntity;
import net.neoforged.bus.api.Event;

/**
 * Posted on the server when a unit's hit takes health from another unit of a running match, in every
 * combat mode. A destroying hit counts the health that was left, and this event comes before its
 * {@link UnitDefeatedEvent}.
 */
public final class UnitDamagedEvent extends Event {
    private final SourceBattleMatchController match;
    private final UnitEntity victim, attacker;
    private final float healthLost;
    public UnitDamagedEvent(SourceBattleMatchController match, UnitEntity victim, UnitEntity attacker, float healthLost) {
        this.match = match; this.victim = victim; this.attacker = attacker; this.healthLost = healthLost;
    }
    public SourceBattleMatchController match() { return match; }
    public UnitEntity victim() { return victim; }
    public UnitEntity attacker() { return attacker; }
    public float healthLost() { return healthLost; }
}
