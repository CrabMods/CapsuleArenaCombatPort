package dev.capsulearena.battle;
import dev.capsulearena.entity.UnitEntity;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;


/** Grounded navigation and collision probes shared by map transports and autonomous pilots. */
public final class TerrainTraversal {
    private TerrainTraversal() {}
    public static final double DIRECT_SWEEP_LIMIT = 4;
    /** Probe from an authored landing without moving the live actor or its navigation cursor. */
    public static double supportedDistance(UnitEntity actor, Vec3 from, Vec3 goal) {
        if (safeStep(actor, from, goal, DIRECT_SWEEP_LIMIT, true, true)) return from.distanceTo(goal);
        var level = actor.level();
        var start = BlockPos.containing(from);
        var target = BlockPos.containing(goal);
        if (!level.hasChunkAt(start) || !level.hasChunkAt(target)
                || !level.getWorldBorder().isWithinBounds(target)) return Double.POSITIVE_INFINITY;
        float range = (float) actor.getAttributeValue(Attributes.FOLLOW_RANGE);
        if (from.distanceTo(goal) > range) return Double.POSITIVE_INFINITY;
        int radius = (int)(range + 8);
        var region = new PathNavigationRegion(level, start.offset(-radius, -radius, -radius),
                start.offset(radius, radius, radius));
        var evaluator = new WalkNodeEvaluator() {
            @Override public Node getStart() { return getStartNode(start); }
        };
        var path = new PathFinder(evaluator, (int)(range * 16))
                .findPath(region, actor, Set.of(target), range, 0, 1);
        if (path == null || !path.canReach()) return Double.POSITIVE_INFINITY;
        Vec3 previous = from;
        double distance = 0;
        for (int index = 0; index < path.getNodeCount(); index++) {
            Vec3 next = path.getEntityPosAtNode(actor, index);
            var position = BlockPos.containing(next);
            if (!level.hasChunkAt(position) || !level.getWorldBorder().isWithinBounds(position)
                    || actor.blocksSourceMapHazard(previous, next)) return Double.POSITIVE_INFINITY;
            distance += previous.distanceTo(next);
            previous = next;
        }
        return actor.blocksSourceMapHazard(previous, goal)
                ? Double.POSITIVE_INFINITY : distance + previous.distanceTo(goal);
    }

    public static boolean safeStep(UnitEntity actor, Vec3 from, Vec3 destination, double maximumSpan,
                                    boolean loadedTerrainOnly, boolean requireSupport) {
        Vec3 delta = destination.subtract(from);
        double length = delta.horizontalDistance();
        if (length > maximumSpan || Math.abs(delta.y) > .6 || actor.blocksSourceMapHazard(from, destination))
            return false;
        int steps = Math.max(1, (int)Math.ceil(length * 2));
        var level = actor.level();
        var startBox = actor.getBoundingBox().move(from.subtract(actor.position()));
        for (int i = 1; i <= steps; i++) {
            var box = startBox.move(delta.scale((double)i / steps));
            if (loadedTerrainOnly && !level.hasChunksAt(BlockPos.containing(box.minX,box.minY-1.1,box.minZ),
                    BlockPos.containing(box.maxX,box.maxY,box.maxZ))) return false;
            if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(actor, box)
                    || requireSupport && level.noCollision(actor, box.move(0, -1.1, 0))) return false;
            var feet = BlockPos.containing(box.getCenter().x, box.minY - .1, box.getCenter().z);
            if (!level.getFluidState(feet).isEmpty()) return false;
        }
        return true;
    }
}
