package dev.capsulearena.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.capsulearena.client.animation.*;
import dev.capsulearena.client.ArenaTextureManager;
import dev.capsulearena.client.model.ArenaModelManager;
import dev.capsulearena.client.model.BakedArenaModel;
import dev.capsulearena.client.render.*;
import dev.capsulearena.data.AnimationSlot;
import dev.capsulearena.data.UnitDefinition;
import dev.capsulearena.data.UnitRegistry;
import dev.capsulearena.vfx.SourceWeaponVisibility;
import java.util.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a unit in its idle animation without an entity, for screens. It uses the same model, materials
 * and first-weapon visibility as the unit in the world, but no effects, sounds or combat state.
 * Call it on the render thread.
 */
public final class UnitPreview {
    /** The idle pose's first frame, in blocks: how wide the unit reaches from its centre, and its lowest and highest point. */
    public record Bounds(float reach, float bottom, float top) {}

    private static final int KEPT = 16;
    private static final Map<String, UnitPreview> LOADED = new LinkedHashMap<>(KEPT, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, UnitPreview> eldest) { return size() > KEPT; }
    };

    private final BakedArenaModel model;
    private final AnimationClip clip;
    private final AnimationBinding binding;
    private final SkeletonPose pose;
    private final SourceModelMaterialState materials;
    private final SourceWeaponVisibility.Mask visibility;
    private final ResourceLocation texture;
    private final float scale;
    private final Bounds bounds;

    private UnitPreview(UnitDefinition definition, BakedArenaModel model, AnimationClip clip) {
        this.model = model; this.clip = clip;
        // Not the shared binding: a unit in the world with the same clip keeps its own pose in that one.
        binding = new AnimationBinding(clip, model);
        pose = new SkeletonPose(clip.getBoneCount());
        materials = new SourceModelMaterialState(model.getSourceMaterials());
        materials.synchronizeDraw(1, 1, 1, 1, 1, 1);
        visibility = model.weaponMask(definition, 0);
        texture = definition.getTextureIds().length == 0
                ? ArenaTextureManager.sourceUntexturedMaterialTexture() : definition.getTextureLocation();
        if (definition.getTextureIds().length != 0) ArenaTextureManager.ensureRegistered(texture);
        scale = definition.getScale();
        sample(0);
        bounds = measure();
    }

    /** Whether the unit is ready to draw without loading its model. */
    public static boolean loaded(String unitId) { return current(unitId) != null; }

    /** Loads the unit if needed. Null when its model or idle animation is missing. */
    public static Bounds bounds(String unitId) {
        var preview = get(unitId);
        return preview == null ? null : preview.bounds;
    }

    /**
     * Draws the unit standing on the pose's origin, facing positive Z, one unit per block.
     * @return false when its model or idle animation is missing
     */
    public static boolean draw(String unitId, float seconds, PoseStack poses, MultiBufferSource buffers, int light) {
        var preview = get(unitId);
        if (preview == null) return false;
        preview.sample(seconds * AnimationState.SOURCE_FPS);
        poses.pushPose();
        poses.scale(preview.scale, preview.scale, preview.scale);
        preview.submit(poses.last(), buffers, light);
        poses.popPose();
        return true;
    }

    private static UnitPreview current(String unitId) {
        var preview = LOADED.get(unitId);
        var definition = UnitRegistry.getUnit(unitId);
        if (preview == null || definition == null) return null;
        var idle = definition.getAnimationLocation(AnimationSlot.WAIT_01);
        // A resource reload replaces both objects.
        return idle != null && ArenaModelManager.getModel(definition.getModelLocation()) == preview.model
                && ArenaAnimationManager.getClip(idle) == preview.clip ? preview : null;
    }

    private static UnitPreview get(String unitId) {
        var preview = current(unitId);
        if (preview != null) return preview;
        LOADED.remove(unitId);
        var definition = UnitRegistry.getUnit(unitId);
        var idle = definition == null ? null : definition.getAnimationLocation(AnimationSlot.WAIT_01);
        if (idle == null) return null;
        var model = ArenaModelManager.getModel(definition.getModelLocation());
        var clip = ArenaAnimationManager.getClip(idle);
        if (model == null || clip == null) return null;
        preview = new UnitPreview(definition, model, clip);
        LOADED.put(unitId, preview);
        return preview;
    }

    private void sample(float frame) {
        int last = Math.max(1, clip.getDurationFrames());
        pose.computeFromClip(clip, frame % last);
        binding.applyToModel(pose);
    }

    private float[] transform(BakedArenaModel.BakedBone bone) {
        var world = binding.getCorrectedWorldTM(model.sourceIndex(bone));
        return world == null ? bone.restWorldTM : world;
    }

    private Bounds measure() {
        float reach = 0, bottom = Float.MAX_VALUE, top = -Float.MAX_VALUE;
        for (var bone : model.getMeshBones()) {
            if (bone.meshGroups == null || !visibility.nodeVisible(model.sourceIndex(bone))) continue;
            var t = transform(bone);
            for (var group : bone.meshGroups) for (int i = 0; i < group.positions.length; i += 3) {
                float px = group.positions[i], py = group.positions[i + 1], pz = group.positions[i + 2];
                float x = px * t[0] + py * t[4] + pz * t[8] + t[12], y = px * t[1] + py * t[5] + pz * t[9] + t[13];
                if (!Float.isFinite(x) || !Float.isFinite(y)) continue;
                reach = Math.max(reach, Math.abs(x)); bottom = Math.min(bottom, y); top = Math.max(top, y);
            }
        }
        return bottom > top ? new Bounds(0, 0, 0) : new Bounds(reach * scale, bottom * scale, top * scale);
    }

    private void submit(PoseStack.Pose at, MultiBufferSource buffers, int light) {
        for (var bone : model.getMeshBones()) {
            if (bone.meshGroups == null || !visibility.nodeVisible(model.sourceIndex(bone))) continue;
            var world = transform(bone);
            for (var group : bone.meshGroups) {
                if (group.faceCount == 0) continue;
                var material = group.materialIndex >= 0 && group.materialIndex < materials.size() ? materials.draw(group.materialIndex) : null;
                var shown = material == null ? null : SourceModelMaterialState.projectForMinecraftLighting(bone.nodePolicy.submit(material));
                boolean translucent = SourceModelMaterialAlpha.translucent(material == null ? group.sourceDiffuseAlpha : material.diffuse().a(), 1);
                var own = group.resolveExistingGroupTexture();
                if (own != null) ArenaTextureManager.ensureRegistered(own);
                var glow = shown == null ? SourceModelMaterialState.Colour.ZERO : shown.emissive();
                var type = ArenaRenderTypes.sourceModel(own == null ? texture : own, translucent, glow.r(), glow.g(), glow.b(), bone.nodePolicy);
                int color = shown == null ? group.color : shown.color();
                int lit = shown == null && group.emissive ? 0x00F000F0 : light;
                if (type.mode() == com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES)
                    ArenaVertexEmitter.emitTriangleGroup(buffers.getBuffer(type), at, group, world, color, 1, lit, OverlayTexture.NO_OVERLAY);
                else ArenaVertexEmitter.emitGroup(buffers.getBuffer(type), at, group, world, color, 1, lit, OverlayTexture.NO_OVERLAY);
            }
        }
    }
}
