package dev.capsulearena.api;

import dev.capsulearena.battle.*;
import dev.capsulearena.entity.UnitEntity;
import dev.capsulearena.movement.InputState;
import dev.capsulearena.combat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Optional pilot provider. Input goes through the same actor clocks and admission as players. */
public abstract class PracticeMatch extends SourceBattleMatchController {
    public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("capsulearena","practice");
    public static boolean available() { return CombatModes.ids().contains(ID); }
    public static PracticeMatch create(ServerLevel level,int seconds,int participants) {
        var result=CombatModes.create(ID,level,seconds,participants);
        if(result instanceof PracticeMatch practice)return practice;
        result.close();
        throw new IllegalStateException("Practice requires a pilot provider");
    }
    protected PracticeMatch(ServerLevel level, SourceBattleSession session) { super(level,session); }
    public abstract void configureDifficulty(int difficulty);
    public abstract int selectPracticeBotUnit(int requested, net.minecraft.util.RandomSource random);
    public abstract UnitEntity spawnPracticeBot(UUID pilot,int team,String unit,
            Map<String,SourceBattleLifeRuntime.UnitCarrier> forms,Vec3 anchor,float yaw);
    public abstract boolean ownsPracticeBot(UnitEntity actor);
    public abstract List<UnitEntity> practiceBots();
    public abstract PilotInput planFor(UnitEntity actor);
    public abstract InputState movement(PilotInput plan);
    public abstract void enablePracticeSpecials();
    public abstract void pausePracticeDecisions();
    public boolean usesScriptAi(){return false;}
    public Vec3 constrainScriptMotion(UnitEntity actor,Vec3 movement){return movement;}
    public void onAiOrdinaryAttackAccepted(UnitEntity actor){}
    public void onAiActionTransition(UnitEntity actor,AttackState previous,AttackState next){}
    public void onAiTrackingEntry(UnitEntity actor,WeaponSlot slot,long entry,UnitEntity target){}
    public void onAiTrackingExit(UnitEntity actor,AttackState next){}
    public AttackFSM.TrackingInput aiTrackingInput(UnitEntity actor,WeaponSlot slot,long entry,UnitEntity target,boolean conflict){
        return AttackFSM.TrackingInput.FOLLOW;
    }
    public Vec3 aiShotAim(UnitEntity actor,WeaponSlot slot,Vec3 muzzle){return null;}
    public Vec3 aiNpcAttackDirection(UnitEntity actor,WeaponSlot slot,Vec3 origin){return null;}
    public void onAiSpCommitted(UnitEntity actor){}
    public void onAiHealthDamage(UnitEntity victim,UnitEntity attacker,int rangeType){}
}
