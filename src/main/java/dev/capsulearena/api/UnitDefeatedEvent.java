package dev.capsulearena.api;

import dev.capsulearena.battle.SourceBattleMatchController;
import dev.capsulearena.entity.UnitEntity;
import net.neoforged.bus.api.Event;

/**
 * Posted on the server when a unit's hit destroys another unit of a running match, in every combat mode.
 * Unit damage does not pass through Minecraft's living death event. A defeat without an attacker, such as
 * a fall into the void, posts nothing.
 */
public final class UnitDefeatedEvent extends Event {
    private final SourceBattleMatchController match;
    private final UnitEntity victim, attacker;
    public UnitDefeatedEvent(SourceBattleMatchController match, UnitEntity victim, UnitEntity attacker) {
        this.match = match; this.victim = victim; this.attacker = attacker;
    }
    public SourceBattleMatchController match() { return match; }
    public UnitEntity victim() { return victim; }
    public UnitEntity attacker() { return attacker; }
}
