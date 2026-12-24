package dev.capsulearena.test;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.capsulearena.CapsuleArena;
import dev.capsulearena.client.renderer.UnitMeshRenderer;
import dev.capsulearena.combat.AttackState;
import dev.capsulearena.content.ContentIdentity;
import dev.capsulearena.entity.UnitEntity;
import dev.capsulearena.network.BareMetalCombatFixturePayload;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A scope begun in a short hop fires right after the landing. The landing's action (0x6D6AC0)
 * takes the model slot of the scope's preparation (0x698B90), and Sniping (0x6B8810) reads the
 * replaced action's receipt as ready. Real slot, Space, scope and attack input.
 */
public final class ArenaScopeLandingClientTest {
    public static final String SCENARIO = "runtime_input_scope_landing";
    private static final String UNIT = "10002";
    /** A hop this high leaves time for the scope to begin in the air. */
    private static final double HOP_RISE = 0.6;
    private static double startY;
    private static final int SCOPE_SLOT = 2;
    /** Landing to shot as the client sees it: the landing's update, the ready update and the server round trip. */
    private static final int LANDING_TO_SHOT_TICKS = 8;
    private static int stage, ticks, generation, failures, landingToShot, scopeToLanding;
    private static boolean done;
    private static final JsonArray TRACE = new JsonArray();
    private static final List<JsonObject> ARTIFACTS = new ArrayList<>();

    private ArenaScopeLandingClientTest() { }

    public static void resetForBatch() {
        cleanup();
        stage = ticks = generation = failures = 0;
        landingToShot = scopeToLanding = -1;
        done = false;
        while (!TRACE.isEmpty()) TRACE.remove(TRACE.size() - 1);
        ARTIFACTS.clear();
    }

    public static List<JsonObject> artifacts() { return List.copyOf(ARTIFACTS); }

    public static Integer tick() {
        if (done) return failures;
        try {
            if (++ticks > 240) throw new IllegalStateException("timeout stage=" + stage);
            if (stage == 0) {
                var request = new BareMetalCombatFixturePayload(UNIT, "visual_melee_no_target");
                generation = request.generation();
                PacketDistributor.sendToServer(request);
                next(1);
                return null;
            }
            var player = Minecraft.getInstance().player;
            if (player == null || !(player.getVehicle() instanceof UnitEntity owner)
                    || owner.getTestFixtureGeneration() != generation || !owner.hasAppliedUnitDefinition()) return null;
            var state = owner.getSyncedAttackFsmState();
            if (stage >= 3) sample(owner, state);
            switch (stage) {
                case 1 -> {
                    if (ticks < 16 || !owner.onGround() || UnitMeshRenderer.lastActionDraw(owner) == null) return null;
                    ArenaKeyboardFixture.tapSlot(SCOPE_SLOT);
                    next(2);
                }
                case 2 -> {
                    if (ticks < 8 || owner.getWeaponSlot() != SCOPE_SLOT || state != AttackState.IDLE) return null;
                    startY = owner.getY();
                    jump(true);
                    next(3);
                }
                case 3 -> {
                    if (owner.getY() < startY + HOP_RISE) return null;
                    jump(false);
                    next(4);
                }
                case 4 -> {
                    ArenaKeyboardFixture.tapScope();
                    next(5);
                }
                case 5 -> {
                    if (state != AttackState.SNIPING) return null;
                    if (owner.onGround()) throw new IllegalStateException("the unit landed before the scope began");
                    next(6);
                }
                case 6 -> {
                    if (!owner.onGround()) return null;
                    scopeToLanding = ticks;
                    ArenaRuntimeTests.pressPrimaryAttack(SCOPE_SLOT);
                    next(7);
                }
                case 7 -> {
                    if (state != AttackState.SNIPER_ATTACK) return null;
                    landingToShot = ticks;
                    capture();
                    if (landingToShot > LANDING_TO_SHOT_TICKS)
                        throw new IllegalStateException("the shot waited " + landingToShot + " ticks after the landing");
                    return finish();
                }
                default -> throw new IllegalStateException("stage " + stage);
            }
            return null;
        } catch (Exception error) {
            failures++;
            CapsuleArena.LOGGER.error("[Arena scope landing] FAIL {}", error.toString());
            return finish();
        }
    }

    private static void sample(UnitEntity owner, AttackState state) {
        var row = new JsonObject();
        row.addProperty("stage", stage);
        row.addProperty("stageTick", ticks);
        row.addProperty("y", owner.getY());
        row.addProperty("grounded", owner.onGround());
        row.addProperty("attackState", state.name());
        TRACE.add(row);
    }

    private static void capture() throws Exception {
        var minecraft = Minecraft.getInstance();
        var path = directory(minecraft.gameDirectory.toPath()).resolve("scope-landing-" + UUID.randomUUID() + ".png");
        try (var image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) { image.writeToFile(path); }
        ARTIFACTS.add(artifact(path));
    }

    private static Integer finish() {
        done = true;
        cleanup();
        try {
            var receipt = new JsonObject();
            receipt.addProperty("scenario", SCENARIO);
            receipt.addProperty("passed", failures == 0);
            receipt.addProperty("scopeToLandingTicks", scopeToLanding);
            receipt.addProperty("landingToShotTicks", landingToShot);
            receipt.add("trace", TRACE.deepCopy());
            var path = directory(Path.of(System.getProperty(ArenaScenarioTests.PROJECT_ROOT_PROP, ".")).resolve("run"))
                    .resolve("scope-landing-" + UUID.randomUUID() + ".json");
            Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(receipt) + "\n");
            ARTIFACTS.add(artifact(path));
        } catch (Exception error) {
            failures++;
            CapsuleArena.LOGGER.error("[Arena scope landing] receipt failed", error);
        }
        CapsuleArena.LOGGER.info("[Arena scope landing] passed={} scopeToLanding={} landingToShot={}",
                failures == 0, scopeToLanding, landingToShot);
        return failures;
    }

    public static void cleanup() {
        if (Minecraft.getInstance().player != null) jump(false);
        ArenaKeyboardFixture.scope(false);
        ArenaRuntimeTests.releasePrimaryAttack();
    }

    private static void jump(boolean down) {
        ArenaKeyboardFixture.key(Minecraft.getInstance().options.keyJump.getKey().getValue(),
                down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE);
    }

    private static void next(int value) { stage = value; ticks = 0; }

    private static Path directory(Path game) throws Exception {
        return Files.createDirectories(game.toAbsolutePath().normalize().resolve(ContentIdentity.researchPrefix() + "tests"));
    }

    private static JsonObject artifact(Path path) throws Exception {
        var row = new JsonObject();
        row.addProperty("path", path.toString());
        row.addProperty("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));
        return row;
    }
}
