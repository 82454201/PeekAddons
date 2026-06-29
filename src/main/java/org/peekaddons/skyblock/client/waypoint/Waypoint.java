package org.peekaddons.skyblock.client.waypoint;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One in-world marker the {@link WaypointRenderer} draws: a colored box at {@link #box}, an optional
 * beacon-style beam rising from it, a floating {@link #label} (the renderer appends live distance), and
 * an optional {@link #path} — a list of points (2+) that the renderer draws as a flowing ribbon of
 * chevrons (">>>>") pointing along the route toward the destination (a path usually ends on the
 * waypoint's own block, so it reads as a route leading into the waypoint).
 *
 * <p>Immutable value type — waypoint sets are rebuilt from {@link F7Waypoints} every tick, so these are
 * cheap throwaway records, not retained state.
 *
 * @param color packed ARGB (see {@link org.peekaddons.skyblock.client.config.WaypointColor}); the
 *              renderer derives its own stroke/fill alphas from it.
 * @param path  points to route through (block centers), in order; empty for the common "no path" case.
 * @param icon    an optional sprite drawn at the waypoint's screen position by
 *                {@link org.peekaddons.skyblock.client.gui.hud.WaypointIconOverlay}; {@code null} for none.
 *                The gizmo engine cannot draw textures, so icons are blitted as a 2D HUD overlay instead.
 * @param trigger an optional {@link Trigger} that fires a guide message when the player is inside the
 *                waypoint box; {@code null} for none. Evaluated each tick by {@link WaypointRenderer}.
 */
public record Waypoint(String label, AABB box, int color, boolean beam, List<Vec3> path,
                       Icon icon, Trigger trigger) {

    /** A sprite drawn at a waypoint: its texture and the texture's native (square) pixel size. */
    public record Icon(Identifier texture, int size) {
    }

    /**
     * A containment trigger: while the player is inside the waypoint box, the {@link WaypointRenderer}
     * shows {@code message} once on the Guide HUD (re-arming when the player leaves the box). {@code
     * message} is a formatted {@link Component} so it can carry color/bold.
     *
     * @param global when {@code true} the trigger fires for the local player no matter which class's route
     *               the waypoint belongs to (e.g. a Mage's waypoint still triggers for a Tank standing in
     *               it); when {@code false} it only fires while the waypoint is part of the local class's
     *               own shown route.
     */
    public record Trigger(Component message, boolean global) {
    }

    /** A waypoint on a single block (1×1×1 box at {@code pos}) with a beam, the common dungeon case. */
    public static Waypoint block(String label, BlockPos pos, int color) {
        return block(label, pos, color, List.of());
    }

    /** A single-block waypoint that also draws an animated path through {@code path} (may be empty). */
    public static Waypoint block(String label, BlockPos pos, int color, List<BlockPos> path) {
        return block(label, pos, color, path, null, null);
    }

    /** A single-block waypoint with an optional path, {@code icon} sprite and proximity {@code trigger}. */
    public static Waypoint block(String label, BlockPos pos, int color, List<BlockPos> path,
                                 Icon icon, Trigger trigger) {
        return new Waypoint(label, new AABB(pos), color, true, centers(path), icon, trigger);
    }

    /** A waypoint over an arbitrary volume (e.g. a multi-block device), beam optional. */
    public static Waypoint area(String label, AABB box, int color, boolean beam) {
        return new Waypoint(label, box, color, beam, List.of(), null, null);
    }

    /** Whether this waypoint carries an {@link #icon} sprite to draw as a HUD overlay. */
    public boolean hasIcon() {
        return icon != null;
    }

    /** Center of the box — where the label floats and from where distance (and the path) is measured. */
    public Vec3 center() {
        return box.getCenter();
    }

    /** Converts path block positions to their centers; returns an empty list for an empty/null path. */
    private static List<Vec3> centers(List<BlockPos> path) {
        if (path == null || path.isEmpty()) {
            return List.of();
        }
        List<Vec3> out = new ArrayList<>(path.size());
        for (BlockPos pos : path) {
            out.add(Vec3.atCenterOf(pos));
        }
        return out;
    }
}
