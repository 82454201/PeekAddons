package org.peekaddons.skyblock.client.gui.hud;

import java.util.List;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import org.peekaddons.skyblock.client.config.PeekConfig;

/**
 * Draws world-anchored sprites and text (e.g. the lava pools' "double jump" sprite, the Dungeon Breaker
 * blocks' translucent Haste sprite, or the "CORE" label) as a 2D HUD overlay.
 *
 * <p>The in-world waypoints/blocks render through Minecraft's gizmo system, which can only draw geometry
 * and untextured/un-outlined text. So the {@code WaypointRenderer} publishes {@link IconMarker}s and
 * {@link TextMarker}s here every client tick via {@link #publish}, and this HUD layer projects each one's
 * world position to screen space ({@link Camera#getViewRotationProjectionMatrix}) and draws it there, so
 * it appears pinned to the marker even though it's drawn in the GUI.
 */
public final class WaypointIconOverlay implements HudElement {

    private static final Identifier ID = Identifier.parse("skyblock:waypoint_icons");

    // Logarithmic distance scaling for the on-screen size: a touch bigger point-blank, then shrinking
    // on a ln() curve so distant markers stay small but contained (clamped to a floor) instead of huge.
    /** Scale applied point-blank (distance 0) — the marker's native size, bumped up a little. */
    private static final double SCALE_AT_ORIGIN = 1.25;
    /** How fast the scale falls off with distance (multiplied by ln(1 + distance)). */
    private static final double SCALE_FALLOFF = 0.18;
    /** Lower bound on the scale, so far-away markers stay readable rather than vanishing. */
    private static final double SCALE_MIN = 0.55;

    /** Outline color drawn around text markers (opaque black). */
    private static final int TEXT_OUTLINE = 0xFF000000;

    /**
     * A sprite to draw at a world position: its texture, the texture's native (square) pixel size, and an
     * ARGB tint multiplied into it ({@code 0xFFFFFFFF} for the sprite as-is, a lower alpha for translucent).
     */
    public record IconMarker(Vec3 pos, Identifier texture, int size, int argb) {
    }

    /** Text to draw at a world position: the string, its ARGB color, and a base scale (before distance scaling). */
    public record TextMarker(Vec3 pos, String text, int argb, float scale) {
    }

    /** Markers to draw this frame; republished every client tick by the renderer. */
    private static volatile List<IconMarker> activeIcons = List.of();
    private static volatile List<TextMarker> activeTexts = List.of();

    /** Publishes this tick's markers (empty lists to draw nothing). */
    public static void publish(List<IconMarker> icons, List<TextMarker> texts) {
        activeIcons = icons;
        activeTexts = texts;
    }

    /** Clears the overlay — call when nothing is active so stale markers don't linger. */
    public static void clear() {
        activeIcons = List.of();
        activeTexts = List.of();
    }

    /** Registers the overlay on top of the vanilla HUD. Call once from the client initializer. */
    public static void register() {
        HudElementRegistry.addLast(ID, new WaypointIconOverlay());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (!PeekConfig.get().modEnabled) {
            return;
        }
        List<IconMarker> icons = activeIcons;
        List<TextMarker> texts = activeTexts;
        if (icons.isEmpty() && texts.isEmpty()) {
            return;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return;
        }
        Vec3 camPos = camera.position();
        // View-rotation × projection only (no translation), so we subtract the camera position first.
        Matrix4f viewProj = camera.getViewRotationProjectionMatrix(new Matrix4f());
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();

        for (IconMarker marker : icons) {
            float[] screen = project(marker.pos(), camPos, viewProj, width, height);
            if (screen == null) {
                continue;
            }
            // Draw bigger up close and smaller (but contained) far away, on a log curve. The texture size
            // stays native (for correct UVs); only the on-screen width/height scale.
            int texSize = marker.size();
            int size = Math.max(1, (int) Math.round(texSize * distanceScale(screen[2])));
            int x = Math.round(screen[0]) - size / 2;
            int y = Math.round(screen[1]) - size / 2;
            graphics.blit(RenderPipelines.GUI_TEXTURED, marker.texture(), x, y,
                    0.0f, 0.0f, size, size, texSize, texSize, marker.argb());
        }

        if (!texts.isEmpty()) {
            Font font = Minecraft.getInstance().font;
            for (TextMarker marker : texts) {
                float[] screen = project(marker.pos(), camPos, viewProj, width, height);
                if (screen == null) {
                    continue;
                }
                drawOutlinedText(graphics, font, marker.text(), screen[0], screen[1],
                        marker.scale() * (float) distanceScale(screen[2]), marker.argb());
            }
        }
    }

    /** World → screen: returns {screenX, screenY, distance}, or {@code null} if behind the camera. */
    private static float[] project(Vec3 pos, Vec3 camPos, Matrix4f viewProj, int width, int height) {
        Vector4f clip = new Vector4f(
                (float) (pos.x - camPos.x),
                (float) (pos.y - camPos.y),
                (float) (pos.z - camPos.z),
                1.0f);
        clip.mul(viewProj);
        if (clip.w <= 0.0f) {
            return null;   // behind the camera
        }
        // Perspective divide to NDC, then map to GUI-scaled pixels (y flips: NDC +1 is the top).
        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        float screenX = (ndcX * 0.5f + 0.5f) * width;
        float screenY = (0.5f - ndcY * 0.5f) * height;
        return new float[]{screenX, screenY, (float) camPos.distanceTo(pos)};
    }

    /** Draws {@code text} centered on (cx, cy), scaled about the center, with a 1px black outline. */
    private static void drawOutlinedText(GuiGraphicsExtractor graphics, Font font, String text,
                                         float cx, float cy, float scale, int color) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(scale);
        int tx = -font.width(text) / 2;
        int ty = -font.lineHeight / 2;
        // Outline: the text in black at the 8 surrounding offsets, then the colored text on top.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    graphics.text(font, text, tx + dx, ty + dy, TEXT_OUTLINE, false);
                }
            }
        }
        graphics.text(font, text, tx, ty, color, false);
        pose.popMatrix();
    }

    /** Logarithmic size multiplier for a marker {@code distance} blocks from the camera (see the constants). */
    private static double distanceScale(double distance) {
        double scale = SCALE_AT_ORIGIN - SCALE_FALLOFF * Math.log(1.0 + distance);
        return Math.max(SCALE_MIN, Math.min(SCALE_AT_ORIGIN, scale));
    }
}
