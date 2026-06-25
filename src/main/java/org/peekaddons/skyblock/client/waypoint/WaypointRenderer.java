package org.peekaddons.skyblock.client.waypoint;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;
import org.peekaddons.skyblock.client.dungeon.DungeonState;

/**
 * Draws the F7 boss-room waypoints in the world.
 *
 * <p>MC 26.x has no Fabric world-render event and renders the world fully retained-mode, so instead of
 * a {@code LevelRenderer} mixin we use the vanilla <b>gizmo</b> system (the same path debug shapes take):
 * gizmos emitted into {@link Minecraft#collectPerTickGizmos()} during a client tick are drawn by
 * {@code LevelRenderer} every frame until the next tick, with no debug flag gating them. So this engine
 * is just a tick listener — each tick it asks {@link F7Waypoints} for the active set and emits a box, an
 * optional beam, and a distance-labeled billboard for each, all {@code alwaysOnTop} so they show through
 * walls. Gizmos are drained per tick, so re-emitting every tick keeps them live without accumulating.
 */
public final class WaypointRenderer {

    /** Box outline thickness, in the gizmo system's stroke units. */
    private static final float STROKE_WIDTH = 2.0f;
    /** Tracer line thickness. */
    private static final float TRACER_WIDTH = 1.5f;
    /** Fill opacity relative to the waypoint's color alpha. */
    private static final float FILL_ALPHA = 0.20f;
    /** Beam opacity relative to the waypoint's color alpha. */
    private static final float BEAM_ALPHA = 0.10f;
    /** How tall the beacon-style beam rises above the box, in blocks. */
    private static final double BEAM_HEIGHT = 24.0;

    /** Fade-in / stay / fade-out (in ticks) for callout titles — a brief ~3s pop-up. */
    private static final int CALLOUT_FADE_IN = 5;
    private static final int CALLOUT_STAY = 50;
    private static final int CALLOUT_FADE_OUT = 10;

    private final DungeonState dungeon;

    /** The phase a callout was last armed for; a change re-arms (clears {@link #firedCallouts}). */
    private DungeonPhase calloutPhase = null;
    /** Texts of callouts already shown this phase, so each fires once. */
    private final Set<String> firedCallouts = new HashSet<>();

    /** The Storm-phase state machine (Tank); reset each time we (re)enter the Storm phase. */
    private final StormSequence storm = new StormSequence();
    private boolean stormRunning = false;

    public WaypointRenderer(DungeonState dungeon) {
        this.dungeon = dungeon;
    }

    /** Registers the per-tick emission hook. Call once from the client initializer. */
    public void register() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft client) {
        if (!PeekConfig.get().modEnabled || client.player == null || client.level == null) {
            return;
        }
        // Only the floor this mod targets, and only inside the boss fight.
        if (!dungeon.inSeventhFloorBoss()) {
            calloutPhase = null;   // left the fight — re-arm callouts on re-entry
            firedCallouts.clear();
            stormRunning = false;  // re-arm the Storm sequence on re-entry
            return;
        }

        DungeonClass localClass = dungeon.localClass();
        ClassConfig classConfig = PeekConfig.get().forClass(localClass);
        if (!classConfig.enabled) {
            return;
        }

        DungeonPhase phase = dungeon.phase();
        // Per-boss visibility toggle (dashboard). Off = this boss's waypoints + callouts are hidden,
        // but the phase machine and timers keep running, so the next boss's guidance still triggers.
        if (!classConfig.phaseVisible(phase)) {
            return;
        }

        long millisInPhase = dungeon.millisInPhase();
        fireCallouts(client, phase, localClass, millisInPhase);

        // Storm (Tank) is a guided state machine, not a static route — delegate to StormSequence.
        List<Waypoint> waypoints;
        if (phase == DungeonPhase.BOSS_STORM && localClass == DungeonClass.TANK) {
            if (!stormRunning) {
                storm.reset();
                stormRunning = true;
            }
            waypoints = storm.update(client, millisInPhase, ARGB.opaque(classConfig.color.argb()));
        } else {
            stormRunning = false;
            waypoints = F7Waypoints.forPhase(phase, localClass, classConfig, millisInPhase);
        }
        if (waypoints.isEmpty()) {
            return;
        }

        // Eye position so the tracer appears to start from the crosshair and distances read from the head.
        Vec3 eye = client.player.getEyePosition();
        // Route our gizmos into the per-tick collector; drained and drawn by LevelRenderer each frame.
        try (var collecting = client.collectPerTickGizmos()) {
            for (Waypoint waypoint : waypoints) {
                emit(waypoint, eye);
            }
        }
    }

    /** Shows each phase callout once, as a title, when its time arrives. */
    private void fireCallouts(Minecraft client, DungeonPhase phase, DungeonClass localClass, long millisInPhase) {
        if (phase != calloutPhase) {
            calloutPhase = phase;
            firedCallouts.clear();
        }
        int elapsedSec = (int) (millisInPhase / 1000L);
        for (F7Waypoints.Callout callout : F7Waypoints.calloutsFor(phase, localClass)) {
            if (elapsedSec >= callout.atSec() && firedCallouts.add(callout.text())) {
                client.gui.setTimes(CALLOUT_FADE_IN, CALLOUT_STAY, CALLOUT_FADE_OUT);
                client.gui.setTitle(Component.literal(callout.text()));
            }
        }
    }

    private static void emit(Waypoint waypoint, Vec3 eye) {
        int color = waypoint.color();
        int stroke = ARGB.opaque(color);
        int fill = ARGB.multiplyAlpha(color, FILL_ALPHA);

        // Tracer: a line from the eye (≈ crosshair) to the waypoint, so it's easy to find off-screen.
        Gizmos.line(eye, waypoint.center(), stroke, TRACER_WIDTH).setAlwaysOnTop();

        Gizmos.cuboid(waypoint.box(), GizmoStyle.strokeAndFill(stroke, STROKE_WIDTH, fill)).setAlwaysOnTop();

        if (waypoint.beam()) {
            AABB box = waypoint.box();
            AABB beam = new AABB(
                    box.minX + 0.35, box.minY, box.minZ + 0.35,
                    box.maxX - 0.35, box.minY + BEAM_HEIGHT, box.maxZ - 0.35);
            Gizmos.cuboid(beam, GizmoStyle.fill(ARGB.multiplyAlpha(color, BEAM_ALPHA))).setAlwaysOnTop();
        }

        int distance = (int) Math.round(eye.distanceTo(waypoint.center()));
        String text = waypoint.label() + "  " + distance + "m";
        Vec3 labelPos = waypoint.center().add(0.0, waypoint.box().getYsize() / 2.0 + 0.6, 0.0);
        Gizmos.billboardText(text, labelPos, TextGizmo.Style.forColorAndCentered(stroke)).setAlwaysOnTop();
    }
}
