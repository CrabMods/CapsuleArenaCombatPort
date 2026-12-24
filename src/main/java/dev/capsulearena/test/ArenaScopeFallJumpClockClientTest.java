package dev.capsulearena.test;

import dev.capsulearena.content.ContentIdentity;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import dev.capsulearena.CapsuleArena;
import dev.capsulearena.client.renderer.UnitMeshRenderer;
import dev.capsulearena.combat.AttackState;
import dev.capsulearena.entity.UnitEntity;
import dev.capsulearena.movement.SourceJumpCurve;
import dev.capsulearena.network.BareMetalCombatFixturePayload;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * A scope ended in a fall returns to the air state with the last jump's clock. SnipingInit
 * 0x698B90 sets Attack +0xAE0 without terrain or object contact; while it is set the air
 * state's init 0x6D68A0 leaves the clock (+0xB8) where the last air state left it. The scope's
 * exit 0x68CEE0 queues that air state itself when there is no terrain (+0xBC) or object
 * (+0xD8C) contact. Space is then the second jump, which restarts the clock (0x6D6490). A jump
 * released early leaves the clock low; the unit walks off a high platform, scopes, leaves the
 * scope and presses Space. Real slot, scope, Space and forward input; the platform is a test
 * fixture.
 */
public final class ArenaScopeFallJumpClockClientTest {
    public static final String SCENARIO = "runtime_input_scope_fall_jump_clock";
    private static final String UNIT = "10002";
    /** 10002 slot 2: scoped weapon 42010. */
    private static final int SCOPE_SLOT = 2;
    private static final int SCOPE_WEAPON = 42010;
    /** Space held until the clock reaches this leaves it well inside the curve, whatever the start action took. */
    private static final int HOLD_FRAMES = 9;
    private static final double PLATFORM_RISE = 40.0;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static int stage, ticks, generation, failures, framesAtLanding, framesAfterSecondJump;
    private static double startY, platformY;
    private static boolean done, pillarPlaced, clockKeptOnGround, scopeEntered, scopeLeft, secondJumpRestarted;
    private static Path output;
    private static final List<JsonObject> TRACE = new java.util.ArrayList<>(), ARTIFACTS = new java.util.ArrayList<>();

    private ArenaScopeFallJumpClockClientTest() { }

    public static void resetForBatch() {
        cleanup();
        stage = ticks = generation = failures = framesAtLanding = framesAfterSecondJump = 0;
        startY = platformY = 0;
        done = pillarPlaced = clockKeptOnGround = scopeEntered = scopeLeft = secondJumpRestarted = false;
        TRACE.clear();
        ARTIFACTS.clear();
        output = root().resolve(("run/" + ContentIdentity.researchPrefix() + "tests/scope-fall-jump-clock-") + UUID.randomUUID());
    }

    public static Integer tick() {
        if (done) return failures;
        var mc = Minecraft.getInstance();
        try {
            if (++ticks > 400) throw new IllegalStateException("scope fall jump clock timeout stage=" + stage);
            if (stage == 0) {
                var request = new BareMetalCombatFixturePayload(UNIT, "visual_melee_no_target");
                generation = request.generation();
                PacketDistributor.sendToServer(request);
                next(1);
                return null;
            }
            var owner = current();
            if (owner == null || owner.getTestFixtureGeneration() != generation || !owner.hasAppliedUnitDefinition()) return null;
            if (stage >= 3) TRACE.add(sample(owner));
            if (stage == 1) {
                if (ticks < 16 || !owner.onGround() || UnitMeshRenderer.lastActionDraw(owner) == null) return null;
                startY = owner.getY();
                if (mc.player != null) mc.player.setYRot(0.0f);
                PacketDistributor.sendToServer(new BareMetalCombatFixturePayload(UNIT, "fall_pillar"));
                pillarPlaced = true;
                next(2);
                return null;
            }
            if (stage == 2) {
                if (!owner.onGround() || owner.getY() < startY + PLATFORM_RISE) {
                    if (ticks > 60) throw new IllegalStateException("the unit never reached the platform");
                    return null;
                }
                platformY = owner.getY();
                ArenaKeyboardFixture.tapSlot(SCOPE_SLOT);
                next(3);
                return null;
            }
            if (stage == 3) {
                if (ticks < 8 || owner.getWeaponSlot() != SCOPE_SLOT
                        || owner.getSyncedAttackFsmState() != AttackState.IDLE || !owner.onGround()) return null;
                var weapon = owner.getUnitDefinition().getCombatWeapon(SCOPE_SLOT);
                if (weapon == null || weapon.getSourceWeaponId() != SCOPE_WEAPON)
                    throw new IllegalStateException("10002 slot 2 is no longer weapon " + SCOPE_WEAPON);
                jump(true);
                next(4);
                return null;
            }
            if (stage == 4) {
                if (owner.getClientSourceJumpFrames() < HOLD_FRAMES) return null;
                jump(false);
                next(5);
                return null;
            }
            if (stage == 5) {
                // Back on the platform: Ground keeps the clock the released jump left.
                if (!owner.onGround() || owner.isClientSourceJumpActive()) {
                    if (ticks > 120) throw new IllegalStateException("the unit never landed on the platform");
                    return null;
                }
                if (Math.abs(owner.getY() - platformY) > 0.1)
                    throw new IllegalStateException("the jump left the platform: y " + platformY + " -> " + owner.getY());
                if (ticks < 10) return null;
                framesAtLanding = owner.getClientSourceJumpFrames();
                if (framesAtLanding < HOLD_FRAMES || framesAtLanding >= SourceJumpCurve.SOURCE_FRAME_COUNT)
                    throw new IllegalStateException("the clock after the landing cannot be told from a restart: "
                            + framesAtLanding);
                clockKeptOnGround = true;
                mc.options.keyUp.setDown(true);
                next(6);
                return null;
            }
            if (stage == 6) {
                if (owner.onGround() || owner.getY() > platformY - 1.0) {
                    if (ticks > 80) throw new IllegalStateException("the unit never walked off the platform");
                    return null;
                }
                // Falling in Ground, well clear of any terrain below.
                mc.options.keyUp.setDown(false);
                if (owner.isClientSourceJumpActive())
                    throw new IllegalStateException("the walk off the platform entered the air state");
                ArenaKeyboardFixture.tapScope();
                next(7);
                return null;
            }
            if (stage == 7) {
                if (owner.onGround()) throw new IllegalStateException("the unit landed before the scope began");
                if (owner.getSyncedAttackFsmState() != AttackState.SNIPING) {
                    if (ticks > 30) throw new IllegalStateException("the scope never began in the fall: "
                            + owner.getSyncedAttackFsmState());
                    return null;
                }
                scopeEntered = true;
                if (ticks < 4) return null;
                ArenaKeyboardFixture.tapScope();
                next(8);
                return null;
            }
            if (stage == 8) {
                if (owner.onGround()) throw new IllegalStateException("the unit landed before the scope ended");
                if (owner.getSyncedAttackFsmState() != AttackState.IDLE) {
                    if (ticks > 80) throw new IllegalStateException("the scope never ended: " + owner.getSyncedAttackFsmState());
                    return null;
                }
                // The exit's air state is queued in the same update; its init keeps the clock.
                if (!owner.isClientSourceJumpActive()) {
                    if (ticks > 80) throw new IllegalStateException("the scope's exit never entered the air state");
                    return null;
                }
                scopeLeft = true;
                if (owner.getClientSourceJumpFrames() != framesAtLanding)
                    throw new IllegalStateException("the scope or its air entry moved the clock: "
                            + framesAtLanding + " -> " + owner.getClientSourceJumpFrames());
                jump(true);
                next(9);
                return null;
            }
            if (stage == 9) {
                if (owner.onGround()) throw new IllegalStateException("the unit landed before the second jump could be judged");
                framesAfterSecondJump = owner.getClientSourceJumpFrames();
                if (framesAfterSecondJump >= framesAtLanding) {
                    if (ticks > 10) throw new IllegalStateException("Space started no second jump: clock " + framesAfterSecondJump);
                    return null;
                }
                secondJumpRestarted = true;
                jump(false);
                next(10);
                return null;
            }
            if (stage == 10) {
                if (!owner.onGround()) {
                    if (ticks > 300) throw new IllegalStateException("the unit never landed");
                    return null;
                }
                return finish();
            }
            return null;
        } catch (Throwable e) {
            failures++;
            CapsuleArena.LOGGER.error("[Arena scope fall jump clock] failed", e);
            return finish();
        }
    }

    private static JsonObject sample(UnitEntity owner) {
        var row = new JsonObject();
        row.addProperty("stage", stage);
        row.addProperty("stageTick", ticks);
        row.addProperty("y", owner.getY());
        row.addProperty("grounded", owner.onGround());
        row.addProperty("space", Minecraft.getInstance().options.keyJump.isDown());
        row.addProperty("attackState", owner.getSyncedAttackFsmState().name());
        row.addProperty("sourceStep", owner.getClientSourceVerticalStep());
        row.addProperty("sourceFrames", owner.getClientSourceJumpFrames());
        row.addProperty("sourceActive", owner.isClientSourceJumpActive());
        return row;
    }

    private static Integer finish() {
        done = true;
        cleanup();
        try {
            Files.createDirectories(output);
            var receipt = new JsonObject();
            receipt.addProperty("scenario", SCENARIO);
            receipt.addProperty("sessionId", System.getenv("MINECRAFT_MOD_TEST_SESSION_ID"));
            receipt.addProperty("passed", failures == 0);
            receipt.addProperty("framesAtLanding", framesAtLanding);
            receipt.addProperty("framesAfterSecondJump", framesAfterSecondJump);
            receipt.addProperty("clockKeptOnGround", clockKeptOnGround);
            receipt.addProperty("scopeEntered", scopeEntered);
            receipt.addProperty("scopeLeft", scopeLeft);
            receipt.addProperty("secondJumpRestarted", secondJumpRestarted);
            receipt.add("trace", GSON.toJsonTree(TRACE));
            receipt.addProperty("scope", "physical slot/scope/Space/forward input on 10002: a scope begun and ended in a "
                    + "fall from a fixture platform, then the second jump; not the guard start or the funnel, "
                    + "terrain 0x1500, or the 10-unit band where terrain contact outlasts the ground");
            var path = output.resolve("receipt.json");
            Files.writeString(path, GSON.toJson(receipt) + "\n");
            var artifact = new JsonObject();
            artifact.addProperty("path", root().relativize(path).toString().replace('\\', '/'));
            artifact.addProperty("sha256", hash(Files.readAllBytes(path)));
            artifact.addProperty("kind", "scope-fall-jump-clock-trace");
            ARTIFACTS.add(artifact);
            CapsuleArena.LOGGER.info("[Arena scope fall jump clock] passed={} framesAtLanding={} framesAfterSecondJump={}",
                    failures == 0, framesAtLanding, framesAfterSecondJump);
        } catch (Throwable e) {
            failures++;
            CapsuleArena.LOGGER.error("scope fall jump clock evidence failed", e);
        }
        return failures;
    }

    public static void cleanup() {
        var mc = Minecraft.getInstance();
        if (mc.player != null) jump(false);
        mc.options.keyUp.setDown(false);
        ArenaKeyboardFixture.scope(false);
        if (pillarPlaced && mc.getConnection() != null) {
            PacketDistributor.sendToServer(new BareMetalCombatFixturePayload(UNIT, "fall_pillar_clear"));
            pillarPlaced = false;
        }
    }

    public static List<JsonObject> artifacts() { return List.copyOf(ARTIFACTS); }

    private static void jump(boolean down) {
        ArenaKeyboardFixture.key(Minecraft.getInstance().options.keyJump.getKey().getValue(),
                down ? org.lwjgl.glfw.GLFW.GLFW_PRESS : org.lwjgl.glfw.GLFW.GLFW_RELEASE);
    }

    private static void next(int value) { stage = value; ticks = 0; }

    private static UnitEntity current() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof UnitEntity unit ? unit : null;
    }

    private static Path root() {
        return Path.of(System.getProperty(ArenaScenarioTests.PROJECT_ROOT_PROP, ".")).toAbsolutePath().normalize();
    }

    private static String hash(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
