# Adding a combat mode / 接入第三方玩法

The base mod ID remains `capsulearena` for saves and registries. Declare a required NeoForge dependency on that ID and compile against the matching framework. A custom game can register and run with only that dependency. The optional room browser owns its own allowlist and packets.

框架的 Mod ID 仍为 `capsulearena`，保留存档和注册表兼容性。新玩法只需依赖框架。房间列表由 Arena 管理，第三方可以从自己的任务入口、道具或命令发起对局。注册不会自动把新模式塞进 Arena 的菜单。

## Example / 示例

This example reuses the existing timed team scoring session. The owner chooses the players and spawn points. Keep the controller until the game finishes.

```java
package example.events;

import dev.capsulearena.api.CombatModes;
import dev.capsulearena.battle.SourceBattleMatchController;
import dev.capsulearena.battle.SourceRoomUnitBanks;
import dev.capsulearena.battle.SourceTeamStarMatchSession;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.Mod;
import java.util.UUID;

@Mod("example_events")
public final class Events {
    static final ResourceLocation ID =
        ResourceLocation.fromNamespaceAndPath("example_events", "cup");

    static final class CupRules extends SourceTeamStarMatchSession {
        CupRules(int seconds, int players) {
            super(UUID.randomUUID(), 1, seconds, players);
        }
    }
    static final class Cup extends SourceBattleMatchController {
        Cup(ServerLevel level, int seconds, int players) {
            super(level, new CupRules(seconds, players));
        }
    }

    public Events() {
        CombatModes.register(ID, Cup::new, player ->
            player.getVehicle() instanceof dev.capsulearena.entity.UnitEntity mech
                && mech.combatMode() instanceof Cup);
    }

    static SourceBattleMatchController open(ServerPlayer left, ServerPlayer right,
                                             int a, int b, int seconds) {
        var world = left.serverLevel();
        if (world != right.serverLevel() || left == right ||
            left.isPassenger() || right.isPassenger() ||
            CombatModes.occupied(left) || CombatModes.occupied(right))
            throw new IllegalArgumentException("Invalid pilots");
        var cup = CombatModes.create(ID, world, seconds, 2);
        boolean started = false;
        try {
            mount(cup, left, 1, a);
            mount(cup, right, 2, b);
            if (!cup.start()) throw new IllegalStateException("Start rejected");
            started = true;
            return cup;
        } finally {
            if (!started) cup.close();
        }
    }

    private static void mount(SourceBattleMatchController cup, ServerPlayer pilot,
                              int team, int id) {
        var mech = cup.spawn(pilot.getUUID(), team, Integer.toString(id),
                SourceRoomUnitBanks.forms(id, 1), pilot.position(), pilot.getYRot());
        var world = pilot.serverLevel();
        if (mech == null || !world.getWorldBorder().isWithinBounds(mech.getBoundingBox())
                || !world.noCollision(mech, mech.getBoundingBox())
                || !pilot.startRiding(mech, true))
            throw new IllegalStateException("Mount rejected");
        mech.setNoAi(true);
    }
}
```

### Ownership

- Register once during mod construction. Use a unique namespace. A duplicate registration throws without replacing the first factory. The membership predicate must be read-only.
- Create a fresh controller on the server thread. Validate the requesting player, world, inventory or permissions, roster, unit IDs and spawn area before admitting them. For a lobby reserve seats before mounting and include them in the membership predicate.
- The framework drives the controller on the level clock. Implement `SourceBattleSession` for other rules. It owns participant identity, enemy checks, the deadline, scoring, defeat sequences, respawn admission and the result. Keep `authorityId()` unique for each scene. Never trust a client-supplied score, player ID or life count.
- Observe `session().phase()` and consume results on the server. Close the controller on exit, failed admission, logout, world change and completion. Remove your own lobby records and restore your players' positions. Close the controller instead of closing its session directly.
- For AI practice, test `PracticeMatch.available()` first. Use `PracticeMatch.create(level, seconds, totalSeats)`, then `configureDifficulty(0..2)`, spawn the pilots and call `spawnPracticeBot` before `start()`. Total seats includes bots. This provider currently drives its own practice session. It does not inject pilots into arbitrary third-party rule sets.
- Use `CombatInput.register` on the client for modal input only. Return true only for keys your active UI consumes. Register the mode's packets, screens and textures under its own mod ID. Keep client classes out of dedicated server startup.

### 生命周期

在服务器主线程创建对局并校验玩家身份、机体、位置和权限。框架负责推进战斗时钟，玩法通过 `SourceBattleSession` 决定敌我、计分、复活准入与胜负。预备阶段、正式开始、结果和关闭分开处理。处理完结果后调用控制器的 `close()`，清理本玩法的房间记录并送回玩家。离线、换维度与失败开局也要走清理流程。

AI 是可选的对练提供者。先检查 `PracticeMatch.available()`，把所有玩家和机器人都计入席位数量。当前版本可接入已有对练会话。任意第三方规则混编机器人、动态扩展官方房间列表需要另行约定接口。
