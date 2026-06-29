package org.peekaddons.skyblock.client.waypoint;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

import org.peekaddons.skyblock.client.gui.hud.GuideWidget;

/**
 * The Storm-phase guided sequence (Tank) — a small state machine the generic phase routing can't
 * express. It mirrors Odin's per-phase timer (Storm-spawn → {@code millisInPhase}) and adds two
 * presence timers (stay on the pad), an on-screen countdown to the 32s "crush" mark, and title cues.
 *
 * <p>Timeline:
 * <ol>
 *   <li>CHARGE_PAD — 5×5 Purple Pad Center shown; stand on it 7s.</li>
 *   <li>COUNTDOWN — Purple Pad shown; action-bar countdown to the 32s mark; "start crushing storm in:
 *       3/2/1" title in the last 3s.</li>
 *   <li>CRUSH_PAD — at 32s the 5×5 reappears; stand on it 2s.</li>
 *   <li>STAIRS — "Move to stairs!" title, Purple Stairs shown, the pad hidden.</li>
 * </ol>
 *
 * <p>Assumptions (tunable): the presence timers <i>pause</i> (don't reset) when you step off the pad;
 * the countdown is shown on the action bar; "Purple" and "Yellow Pillar" are not part of this flow.
 */
public final class StormSequence {

    // --- positions (Tank; the pad is a fixed room location) ---
    /** 5×5 pad outline, centered on block (114,170,94) — x∈[112,116], z∈[92,96]. */
    private static final AABB PAD_CENTER_BOX = new AABB(112, 170, 92, 117, 171, 97);
    /** Generous volume for "standing on the pad" (a bit taller than the outline). */
    private static final AABB PAD_CENTER_ZONE = new AABB(112, 168, 92, 117, 173, 97);
    private static final AABB PURPLE_PAD = new AABB(new BlockPos(108, 170, 94));
    private static final AABB PURPLE_STAIRS = new AABB(new BlockPos(100, 168, 92));

    // --- timings ---
    private static final long CHARGE_MS = 7_000;     // stay on the pad to start
    private static final long CRUSH_HOLD_MS = 2_000; // stay on the pad after the 32s mark
    private static final int CRUSH_MARK_SEC = 32;    // the phase-time "crush" mark
    private static final int WARN_SEC = 3;           // "start crushing storm in:" window
    private static final long DELTA_CLAMP_MS = 250;  // ignore big gaps (pause/lag) in presence timing

    private enum Stage { CHARGE_PAD, COUNTDOWN, CRUSH_PAD, STAIRS }

    private Stage stage = Stage.CHARGE_PAD;
    private long chargeMs;
    private long crushHoldMs;
    private long lastUpdateMs;
    private int lastWarnShown = -1;

    /** Call when (re)entering the Storm phase. */
    public void reset() {
        stage = Stage.CHARGE_PAD;
        chargeMs = 0;
        crushHoldMs = 0;
        lastUpdateMs = System.currentTimeMillis();
        lastWarnShown = -1;
    }

    /**
     * Advances the sequence and returns the waypoint(s) to draw this tick; titles and the action-bar
     * countdown are pushed to the screen directly.
     *
     * @param phaseElapsedMs time since Storm spawned (the Odin-style phase timer)
     * @param color          the class's waypoint color (opaque ARGB)
     */
    public List<Waypoint> update(Minecraft client, long phaseElapsedMs, int color) {
        long now = System.currentTimeMillis();
        long delta = Math.min(now - lastUpdateMs, DELTA_CLAMP_MS);
        lastUpdateMs = now;

        boolean onPad = client.player != null && PAD_CENTER_ZONE.contains(client.player.position());
        int phaseSec = (int) (phaseElapsedMs / 1000L);

        switch (stage) {
            case CHARGE_PAD -> {
                if (onPad) {
                    chargeMs += delta;
                    if (chargeMs >= CHARGE_MS) {
                        stage = Stage.COUNTDOWN;
                    }
                }
                int left = (int) Math.ceil((CHARGE_MS - chargeMs) / 1000.0);
                return List.of(Waypoint.area("Stand on pad (" + Math.max(0, left) + "s)", PAD_CENTER_BOX, color, false));
            }
            case COUNTDOWN -> {
                int left = Math.max(0, CRUSH_MARK_SEC - phaseSec);
                client.gui.setOverlayMessage(Component.literal("Crush Storm in " + left + "s"), false);
                if (left <= WARN_SEC && left != lastWarnShown) {
                    lastWarnShown = left;
                    title("start crushing storm in: " + left);
                }
                if (phaseSec >= CRUSH_MARK_SEC) {
                    stage = Stage.CRUSH_PAD;
                    crushHoldMs = 0;
                }
                return List.of(Waypoint.area("Purple Pad", PURPLE_PAD, color, true));
            }
            case CRUSH_PAD -> {
                if (onPad) {
                    crushHoldMs += delta;
                    if (crushHoldMs >= CRUSH_HOLD_MS) {
                        stage = Stage.STAIRS;
                        title("Move to stairs!");
                    }
                }
                return List.of(Waypoint.area("Crush Storm!", PAD_CENTER_BOX, color, false));
            }
            case STAIRS -> {
                return List.of(Waypoint.area("Purple Stairs", PURPLE_STAIRS, color, true));
            }
        }
        return List.of();
    }

    /** The Storm sequence's fixed spots, all at once, for the {@code /pa dev} singleplayer preview. */
    public static List<Waypoint> previewWaypoints(int color) {
        return List.of(
                Waypoint.area("Tank Storm: Pad center", PAD_CENTER_BOX, color, false),
                Waypoint.area("Tank Storm: Purple Pad", PURPLE_PAD, color, true),
                Waypoint.area("Tank Storm: Purple Stairs", PURPLE_STAIRS, color, true));
    }

    private static void title(String text) {
        GuideWidget.show(text);
    }
}
