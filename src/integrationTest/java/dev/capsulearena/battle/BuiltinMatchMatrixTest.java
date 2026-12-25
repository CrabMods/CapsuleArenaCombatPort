package dev.capsulearena.battle;

import com.google.gson.JsonParser;
import dev.capsulearena.arena.battle.SourceRoomRoster;
import dev.capsulearena.arena.battle.SourceTimeMatchSession;
import dev.capsulearena.ai.SourceAiMatchSession;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuiltinMatchMatrixTest {
    private static void ok(boolean value) {assertTrue(value);}
    @Test void allPairsAndDistinctFourPilotPermutations() throws Exception {
        var data=new TreeMap<Integer,SourceBattleLifeRuntime.UnitCarrier>();
        try(var packs=Files.list(Path.of("builtin/default-packs"))) {
            for(var pack:packs.toList()){
                var table=pack.resolve("tables.ctable.json");
                if(!Files.isRegularFile(table))continue;
                for(var e:JsonParser.parseString(Files.readString(table)).getAsJsonObject().getAsJsonArray("rows")){
                    var r=e.getAsJsonObject();
                    if(!"room-adapter.json".equals(r.get("table").getAsString()))continue;
                    var d=r.getAsJsonObject("value");
                    data.put(r.get("key").getAsInt(),new SourceBattleLifeRuntime.UnitCarrier(
                            d.get("gradeByteRaw").getAsInt(), d.get("costWordRaw").getAsInt(),
                            d.get("starByteRaw").getAsInt(), d.get("baseHpRaw").getAsLong()));
                }
            }
        }
        assertEquals(20,data.size());
        var founders=Set.of(90001,90002,90003,90004);
        assertTrue(data.keySet().containsAll(founders));
    for(int mode:new int[]{1,11}){
     int passed=0;
     for(int first:data.keySet()) for(int second:data.keySet()){
       UUID host=UUID.randomUUID(),other=UUID.randomUUID(),auth=UUID.randomUUID();
       var room=new SourceRoomRoster(UUID.randomUUID(),host,mode,180,90001,1);
       ok(room.select(host,first,room.revision()));
       if(mode==1) {
         ok(!room.canStart()); ok(room.join(other,second,2,room.revision())); ok(!room.canStart()); ok(room.ready(other,true,room.revision()));
       }else ok(room.selectAiDifficulty(host,1,room.revision()));
       ok(!room.beginStart(other,room.revision())); ok(room.beginStart(host,room.revision()));
       SourceTeamStarMatchSession round= mode==1 ? new SourceTimeMatchSession(auth,mode,180,2):new SourceAiMatchSession(auth,180,2);
       ok(round.join(host,1,data.get(first)));ok(round.join(other,2,data.get(second)));
       ok(round.start(0)); ok(room.started(auth));ok(round.enemies(host,other)); ok(!round.enemies(host,host));
       ok(!round.death(other,other,1)); ok(round.death(auth,other,1));ok(!round.death(auth,other,1));
       ok(round.teamStars(1)==data.get(second).starByteRaw()); ok(round.teamStars(2)==0);
       var deadline=SourceBattleRespawnRuntime.resolve(data.get(second).respawnRoom(auth,mode),0,0);
       round.tick(deadline.minecraftDeadlineTick(0)); ok(round.admitRespawn(auth,other,1).hpRaw()==data.get(second).fullHpRaw());
       round.tick(round.deadlineTick()+20);ok(round.result().winningTeamRaw()==1);
       ok(room.results(auth));ok(room.replay(host,room.revision()));ok(room.phase()==SourceRoomRoster.Phase.LOBBY);
       round.close();room.close();passed++;
     }
     assertEquals(data.size()*data.size(),passed);
    }
    for(int mode:new int[]{1,11}){
     int passed=0;
     for(int first:founders) for(int second:founders) for(int third:founders) for(int fourth:founders){ if(new HashSet<>(List.of(first,second,third,fourth)).size()!=4)continue; UUID ally=UUID.randomUUID(),rival=UUID.randomUUID();
       UUID host=UUID.randomUUID(),other=UUID.randomUUID(),auth=UUID.randomUUID();
       var room=new SourceRoomRoster(UUID.randomUUID(),host,mode,180,90001,1);
       ok(room.select(host,first,room.revision()));
       ok(room.join(ally,third,1,room.revision())); ok(!room.canStart());ok(room.ready(ally,true,room.revision()));
       if(mode==1) {
         ok(!room.canStart()); ok(room.join(other,second,2,room.revision())); ok(!room.canStart()); ok(room.ready(other,true,room.revision()));ok(room.join(rival,fourth,2,room.revision())); ok(room.ready(rival,true,room.revision()));
       }else {ok(room.selectAiDifficulty(host,2,room.revision()));ok(!room.canStart());ok(room.ready(ally,true,room.revision()));}
       ok(!room.beginStart(other,room.revision())); ok(room.beginStart(host,room.revision()));
       SourceTeamStarMatchSession round= mode==1 ? new SourceTimeMatchSession(auth,mode,180,4):new SourceAiMatchSession(auth,180,4);
       ok(round.join(host,1,data.get(first)));ok(round.join(other,2,data.get(second)));
       ok(round.join(ally,1,data.get(third)));ok(round.join(rival,2,data.get(fourth)));ok(round.start(0));ok(!round.enemies(host,ally));ok(!round.enemies(other,rival));ok(round.enemies(ally,rival)); ok(room.started(auth));ok(round.enemies(host,other)); ok(!round.enemies(host,host));
       ok(!round.death(other,other,1)); ok(round.death(auth,other,1));ok(!round.death(auth,other,1));
       ok(round.teamStars(1)==data.get(second).starByteRaw()); ok(round.teamStars(2)==0);
       var deadline=SourceBattleRespawnRuntime.resolve(data.get(second).respawnRoom(auth,mode),0,0);
       round.tick(deadline.minecraftDeadlineTick(0)); ok(round.admitRespawn(auth,other,1).hpRaw()==data.get(second).fullHpRaw());
       round.tick(round.deadlineTick()+20);ok(round.result().winningTeamRaw()==1);
       ok(room.results(auth));ok(room.replay(host,room.revision()));ok(room.phase()==SourceRoomRoster.Phase.LOBBY);
       round.close();room.close();passed++;
     }
     assertEquals(24,passed);
    }
 }
}
