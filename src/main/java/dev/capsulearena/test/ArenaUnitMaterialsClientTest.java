package dev.capsulearena.test;

import dev.capsulearena.content.ContentIdentity;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import dev.capsulearena.CapsuleArena;
import dev.capsulearena.client.ArenaTextureManager;
import dev.capsulearena.client.model.ArenaModelManager;
import dev.capsulearena.client.model.BakedArenaModel;
import dev.capsulearena.data.UnitDefinition;
import dev.capsulearena.data.UnitRegistry;
import dev.capsulearena.entity.UnitEntity;
import dev.capsulearena.network.BareMetalCombatFixturePayload;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Units coloured by their materials alone never show the packaged placeholder, and a material
 * whose texture leaf has an inner extension draws with that texture. Units are chosen from the
 * loaded content by those two properties; a content set without either has nothing to check. */
public final class ArenaUnitMaterialsClientTest {
    public static final String SCENARIO="runtime_render_unit_materials";
    /** Optional comma-separated unit ids to check instead of the automatic choice. */
    public static final String UNITS_PROP="capsulearena.tests.materialUnits";
    private static final int UNITS_PER_KIND=6;
    private static final List<JsonObject> artifacts=new ArrayList<>();
    private static JsonArray frames=new JsonArray();
    private static List<String> units;
    private static int unit,stage,ticks,failures,ownerId=-1,generation;
    private static boolean finished;
    private ArenaUnitMaterialsClientTest(){}

    public static void resetForBatch(){
        artifacts.clear();frames=new JsonArray();units=null;unit=stage=ticks=failures=generation=0;ownerId=-1;finished=false;
    }
    public static List<JsonObject> artifacts(){return List.copyOf(artifacts);}

    /** A fixed front camera; no input, focus or window interaction. */
    public static dev.capsulearena.client.camera.ArenaCameraController.View cameraView(){
        var mc=Minecraft.getInstance();
        if(finished||stage<2||!(mc.player!=null&&mc.player.getVehicle() instanceof UnitEntity g&&g.getId()==ownerId))return null;
        Vec3 focus=g.getBoundingBox().getCenter(),position=focus.add(0,.3,4);
        Vec3 d=focus.subtract(position).normalize();
        return new dev.capsulearena.client.camera.ArenaCameraController.View(position,180,
                (float)-Math.toDegrees(Math.asin(d.y)),d);
    }

    public static Integer tick(){
        if(finished)return failures;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null)return null;
        if(units==null){units=select();if(units.isEmpty())return finish();}
        String id=units.get(unit);
        if(++ticks>300)return fail("timeout unit="+id+" stage="+stage);
        var g=mc.player.getVehicle() instanceof UnitEntity mounted?mounted:null;
        try{
            if(stage==0){
                var request=new BareMetalCombatFixturePayload(id,"visual_boost_no_target");
                generation=request.generation();PacketDistributor.sendToServer(request);stage=1;ticks=0;
            }else if(stage==1&&g!=null&&g.getUnitId().equals(id)&&g.getTestFixtureGeneration()==generation
                    &&g.hasAppliedUnitDefinition()&&g.onGround()&&ticks>=10){
                ownerId=g.getId();g.setYRot(0);stage=2;ticks=0;
            }else if(stage==2&&ticks>=25){
                capture(mc,id);
                try{check(id);}catch(IllegalStateException error){
                    failures++;CapsuleArena.LOGGER.error("[Arena unit materials] FAIL {} {}",id,error.getMessage());
                }
                stage=0;ticks=0;if(++unit==units.size())return finish();
            }
        }catch(Exception error){return fail(id+" "+error);}
        return null;
    }

    private static List<String> select(){
        String named=System.getProperty(UNITS_PROP,"");
        if(!named.isBlank())return List.of(named.split(","));
        var untextured=new ArrayList<String>();var extended=new ArrayList<String>();
        for(String id:new TreeSet<>(UnitRegistry.getUnitIds())){
            var definition=UnitRegistry.getUnit(id);if(definition==null)continue;
            if(definition.getTextureIds().length==0){if(untextured.size()<UNITS_PER_KIND)untextured.add(id);}
            else if(extended.size()<UNITS_PER_KIND&&Arrays.stream(definition.getTextureIds()).anyMatch(name->name.contains(".")))extended.add(id);
        }
        untextured.addAll(extended);return untextured;
    }
    private static void check(String id){
        UnitDefinition definition=UnitRegistry.getUnit(id);
        BakedArenaModel model=ArenaModelManager.getModel(definition.getModelLocation());
        if(model==null)throw new IllegalStateException("no model");
        if(definition.getTextureIds().length==0&&ArenaTextureManager.isAdmittedFromCache(definition.getTextureLocation()))
            throw new IllegalStateException("the placeholder texture was drawn");
        int extended=0,named=0;
        for(var bone:model.getMeshBones())if(bone.meshGroups!=null)for(var group:bone.meshGroups){
            if(group.textureId==null||!group.textureId.contains("."))continue;
            named++;
            if(group.resolveExistingGroupTexture()!=null)extended++;
        }
        if(named!=0&&extended==0)throw new IllegalStateException("no material draws its own texture");
        var row=new JsonObject();row.addProperty("unit",id);row.addProperty("ownTextures",definition.getTextureIds().length);
        row.addProperty("extendedNameGroups",extended);frames.add(row);
    }
    private static void capture(Minecraft mc,String id)throws Exception{
        Path path=mc.gameDirectory.toPath().resolve(ContentIdentity.researchPrefix()+"tests/unit-materials-"+id+"-"+UUID.randomUUID()+".png").toAbsolutePath().normalize();
        Files.createDirectories(path.getParent());
        try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(path);}
        artifacts.add(artifact(path));
    }
    private static JsonObject artifact(Path path)throws Exception{
        var row=new JsonObject();row.addProperty("path",path.toString());
        row.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));return row;
    }
    private static Integer fail(String reason){failures++;CapsuleArena.LOGGER.error("[Arena unit materials] FAIL {}",reason);return finish();}
    private static Integer finish(){
        finished=true;
        try{
            var receipt=new JsonObject();receipt.addProperty("scenario",SCENARIO);receipt.addProperty("failures",failures);
            receipt.addProperty("passed",failures==0);receipt.add("units",frames);
            Path path=Path.of(System.getProperty(ArenaScenarioTests.PROJECT_ROOT_PROP,".")).resolve("run/"+ContentIdentity.researchPrefix()+"tests/unit-materials-"+UUID.randomUUID()+".json").toAbsolutePath().normalize();
            Files.createDirectories(path.getParent());Files.writeString(path,new GsonBuilder().setPrettyPrinting().create().toJson(receipt));artifacts.add(artifact(path));
        }catch(Exception error){failures++;CapsuleArena.LOGGER.error("unit materials receipt failed",error);}
        if(failures==0)CapsuleArena.LOGGER.info("[Arena unit materials] PASS units={}",frames.size());
        return failures;
    }
}
