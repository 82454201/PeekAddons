package org.peekaddons.skyblock.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.config.HudConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.gui.hud.Hud;
import org.peekaddons.skyblock.client.gui.hud.HudWidget;

/**
 * The {@code /pa hud} editor: dims the screen and shows every {@link HudWidget} (using its sample text)
 * inside a draggable box so positions can be set with the mouse. Positions are stored normalized in
 * {@link HudConfig} and saved on release / close. Widgets are drawn with Minecraft's font, exactly as
 * they appear on the live HUD, so what you place is what you get.
 */
public final class HudEditorScreen extends Screen {

    private static final int PAD = 3;
    private static final int DIM = 0x90000000;
    private static final int BOX_BG = 0x66000000;
    private static final int BORDER = 0xFF4F9DF7;
    private static final int BORDER_HOVER = 0xFFFFD23F;
    private static final int TAG_BG = 0xCC000000;

    private static final float SCALE_STEP = 0.1f;
    private static final float MIN_SCALE = 0.5f;
    private static final float MAX_SCALE = 4.0f;

    private HudWidget dragging;
    private int dragOffsetX;
    private int dragOffsetY;

    public HudEditorScreen() {
        super(Component.literal("HUD Editor"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(graphics, mouseX, mouseY, deltaTicks);

        graphics.fill(0, 0, this.width, this.height, DIM);
        Font font = font();
        graphics.centeredText(font,
                Component.literal("HUD Editor — drag to move, scroll to resize, Esc to save & close"),
                this.width / 2, 6, 0xFFFFFFFF);

        for (HudWidget widget : Hud.widgets()) {
            int[] b = bounds(widget, font);
            boolean hover = widget == dragging || contains(b, mouseX, mouseY);
            int cx = Hud.centerX(widget, this.width);
            int cy = Hud.centerY(widget, this.height);
            graphics.fill(b[0], b[1], b[2], b[3], BOX_BG);
            border(graphics, b[0], b[1], b[2], b[3], hover ? BORDER_HOVER : BORDER);
            Hud.drawCentered(graphics, font, widget.sampleText(), cx, cy, Hud.position(widget).scale,
                    widget.color());

            // Name tag above the box, so the user can tell the widgets apart.
            String name = widget.name();
            int halfTag = font.width(name) / 2 + 3;
            int tagBottom = b[1] - 2;
            int tagTop = tagBottom - (font.lineHeight + 2);
            graphics.fill(cx - halfTag, tagTop, cx + halfTag, tagBottom, TAG_BG);
            graphics.centeredText(font, Component.literal(name), cx, tagTop + 2,
                    hover ? BORDER_HOVER : 0xFFFFFFFF);
        }
    }

    /** Screen-space box {x0,y0,x1,y1} around a widget's scaled sample text plus padding. */
    private int[] bounds(HudWidget widget, Font font) {
        float scale = Hud.position(widget).scale;
        int cx = Hud.centerX(widget, this.width);
        int cy = Hud.centerY(widget, this.height);
        int halfW = Math.round(font.width(widget.sampleText()) * scale / 2f) + PAD;
        int halfH = Math.round(font.lineHeight * scale / 2f) + PAD;
        return new int[]{cx - halfW, cy - halfH, cx + halfW, cy + halfH};
    }

    private static boolean contains(int[] box, int x, int y) {
        return x >= box[0] && x <= box[2] && y >= box[1] && y <= box[3];
    }

    private static void border(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0, y0, x1, y0 + 1, color);
        g.fill(x0, y1 - 1, x1, y1, color);
        g.fill(x0, y0, x0 + 1, y1, color);
        g.fill(x1 - 1, y0, x1, y1, color);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = (int) event.x();
        int my = (int) event.y();
        Font font = font();
        for (HudWidget widget : Hud.widgets()) {
            if (contains(bounds(widget, font), mx, my)) {
                dragging = widget;
                dragOffsetX = mx - Hud.centerX(widget, this.width);
                dragOffsetY = my - Hud.centerY(widget, this.height);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            Font font = font();
            for (HudWidget widget : Hud.widgets()) {
                if (contains(bounds(widget, font), (int) mouseX, (int) mouseY)) {
                    HudConfig.Pos pos = Hud.position(widget);
                    pos.scale = clampScale(pos.scale + (scrollY > 0 ? SCALE_STEP : -SCALE_STEP));
                    PeekConfig.get().save();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static float clampScale(float scale) {
        float rounded = Math.round(scale * 10f) / 10f;
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, rounded));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging != null) {
            int cx = clamp((int) event.x() - dragOffsetX, 0, this.width);
            int cy = clamp((int) event.y() - dragOffsetY, 0, this.height);
            HudConfig.Pos pos = PeekConfig.get().hud
                    .positionOr(dragging.id(), dragging.defaultX(), dragging.defaultY());
            pos.x = this.width == 0 ? 0f : (float) cx / this.width;
            pos.y = this.height == 0 ? 0f : (float) cy / this.height;
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) {
            dragging = null;
            PeekConfig.get().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private static int clamp(int value, int lo, int hi) {
        return Math.max(lo, Math.min(hi, value));
    }

    @Override
    public void onClose() {
        PeekConfig.get().save();
        super.onClose();
    }
}
