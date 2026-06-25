package org.peekaddons.skyblock.client.waypoint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One in-world marker the {@link WaypointRenderer} draws: a colored box at {@link #box}, an optional
 * beacon-style beam rising from it, and a floating {@link #label} (the renderer appends live distance).
 *
 * <p>Immutable value type — waypoint sets are rebuilt from {@link F7Waypoints} every tick, so these are
 * cheap throwaway records, not retained state.
 *
 * @param color packed ARGB (see {@link org.peekaddons.skyblock.client.config.WaypointColor}); the
 *              renderer derives its own stroke/fill alphas from it.
 */
public record Waypoint(String label, AABB box, int color, boolean beam) {

    /** A waypoint on a single block (1×1×1 box at {@code pos}) with a beam, the common dungeon case. */
    public static Waypoint block(String label, BlockPos pos, int color) {
        return new Waypoint(label, new AABB(pos), color, true);
    }

    /** A waypoint over an arbitrary volume (e.g. a multi-block device), beam optional. */
    public static Waypoint area(String label, AABB box, int color, boolean beam) {
        return new Waypoint(label, box, color, beam);
    }

    /** Center of the box — where the label floats and from where distance is measured. */
    public Vec3 center() {
        return box.getCenter();
    }
}
