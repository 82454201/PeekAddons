package org.peekaddons.skyblock.client.gui.hud;

import java.util.List;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.joml.Matrix3x2fStack;

import org.peekaddons.skyblock.client.config.HudConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;

/**
 * The mod's HUD layer: a single Fabric {@link HudElement} that draws every {@link HudWidget} at its
 * configured position. Text is rendered with Minecraft's own {@link Font} (so it follows the active
 * resource pack — the default font when none is installed), not the dashboard's NanoVG font.
 *
 * <p>Widget positions are stored normalized in {@link HudConfig} and edited with {@code /pa hud}
 * ({@link org.peekaddons.skyblock.client.gui.HudEditorScreen}); this class owns the shared geometry so
 * the live HUD and the editor place widgets identically.
 */
public final class Hud implements HudElement {

    private static final Identifier ID = Identifier.parse("skyblock:hud");

    /** All editable HUD widgets. Add new widgets here and they appear in {@code /pa hud} automatically. */
    private static final List<HudWidget> WIDGETS = List.of(new EarlyEnter2Widget(), new GuideWidget());

    public static List<HudWidget> widgets() {
        return WIDGETS;
    }

    /** Registers the HUD layer on top of the vanilla HUD. Call once from the client initializer. */
    public static void register() {
        HudElementRegistry.addLast(ID, new Hud());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (!PeekConfig.get().modEnabled) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        for (HudWidget widget : WIDGETS) {
            Component text = widget.liveComponent();
            if (text == null) {
                continue;
            }
            HudConfig.Pos pos = position(widget);
            int cx = Math.round(pos.x * graphics.guiWidth());
            int cy = Math.round(pos.y * graphics.guiHeight());
            drawCentered(graphics, font, text, cx, cy, pos.scale, widget.color());
        }
    }

    /** The stored position/scale of a widget, seeding its default the first time. */
    public static HudConfig.Pos position(HudWidget widget) {
        return PeekConfig.get().hud.positionOr(widget.id(), widget.defaultX(), widget.defaultY());
    }

    /** A widget's center X in pixels for the given screen width, from its normalized config position. */
    public static int centerX(HudWidget widget, int screenWidth) {
        return Math.round(position(widget).x * screenWidth);
    }

    /** A widget's center Y in pixels for the given screen height, from its normalized config position. */
    public static int centerY(HudWidget widget, int screenHeight) {
        return Math.round(position(widget).y * screenHeight);
    }

    /** Plain-text convenience for {@link #drawCentered(GuiGraphicsExtractor, Font, Component, int, int, float, int)}. */
    public static void drawCentered(GuiGraphicsExtractor graphics, Font font, String text,
                                    int cx, int cy, float scale, int color) {
        drawCentered(graphics, font, Component.literal(text), cx, cy, scale, color);
    }

    /**
     * Draws text centered on (cx, cy) with Minecraft's font (resource-pack aware) and a drop shadow,
     * scaled by {@code scale} about the center via the pose matrix.
     */
    public static void drawCentered(GuiGraphicsExtractor graphics, Font font, Component text,
                                    int cx, int cy, float scale, int color) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(scale);
        graphics.text(font, text, -font.width(text) / 2, -font.lineHeight / 2, color, true);
        pose.popMatrix();
    }
}
