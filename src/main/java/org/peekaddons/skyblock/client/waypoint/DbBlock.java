package org.peekaddons.skyblock.client.waypoint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * A single block to mine with the Dungeon Breaker, drawn as a plain in-world highlight (a colored box
 * outline + fill on the block). Deliberately simpler than a {@link Waypoint}: no beam, floating label,
 * path, or tracer chain — just the highlight. Rendered by {@link WaypointRenderer}; the fixed F7/M7 set
 * lives in {@link F7DbBlocks}.
 *
 * @param box   the block's 1×1×1 box.
 * @param color packed ARGB; the renderer derives its stroke/fill alphas from it.
 */
public record DbBlock(AABB box, int color) {

    /** A highlight on the single block at {@code pos}. */
    public static DbBlock at(BlockPos pos, int color) {
        return new DbBlock(new AABB(pos), color);
    }
}
