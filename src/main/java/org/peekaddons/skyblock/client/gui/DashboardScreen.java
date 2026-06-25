package org.peekaddons.skyblock.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.gui.render.NVGPIPRenderer;
import org.peekaddons.skyblock.client.gui.render.NVGRenderer;

/**
 * The peekaddons dashboard, drawn with NanoVG (MC 26.x removed immediate-mode GuiGraphics).
 *
 * <p>Two-level navigation: the left <b>sidebar</b> selects a {@link Category}; the center panel's
 * own <b>topbar</b> selects a sub-category. For {@link Category#CLASSES} the sub-categories are the
 * five classes, and the body renders that class's settings.
 *
 * <p>All layout/hit-testing is in GUI-scaled coordinates; the NanoVG canvas is scaled by the GUI
 * scale so those same coordinates map 1:1 to what's drawn (and to the mouse position).
 */
public final class DashboardScreen extends Screen {

    private enum Category {
        CLASSES("Classes"), GENERAL("General"), WAYPOINTS("Waypoints"),
        TERMINALS("Terminals"), ABOUT("About");
        final String label;
        Category(String label) { this.label = label; }
    }

    private static final DungeonClass[] CLASS_TABS = {
            DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER,
            DungeonClass.MAGE, DungeonClass.TANK,
    };

    private static final int PANEL_W = 380;
    private static final int PANEL_H = 286;
    private static final int TITLE_H = 20;
    private static final int SIDEBAR_W = 104;
    private static final int TOPBAR_H = 24;
    private static final int ROW_H = 26;
    private static final float FONT = 9f;

    private Category category = Category.CLASSES;
    private DungeonClass classTab = DungeonClass.ARCHER;

    private int left;
    private int top;

    public DashboardScreen() {
        super(Component.literal("peekaddons"));
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- region helpers (GUI-scaled coords; shared by render + click) ------

    private Rect titleBar() { return new Rect(left, top, PANEL_W, TITLE_H); }
    private Rect closeButton() { return new Rect(left + PANEL_W - 18, top + (TITLE_H - 12) / 2, 12, 12); }
    private Rect sidebar() { return new Rect(left, top + TITLE_H, SIDEBAR_W, PANEL_H - TITLE_H); }
    private Rect panel() { return new Rect(left + SIDEBAR_W, top + TITLE_H, PANEL_W - SIDEBAR_W, PANEL_H - TITLE_H); }
    private Rect panelTopbar() { Rect p = panel(); return new Rect(p.x(), p.y(), p.w(), TOPBAR_H); }
    private Rect panelBody() { Rect p = panel(); return new Rect(p.x(), p.y() + TOPBAR_H, p.w(), p.h() - TOPBAR_H); }

    private Rect categoryRect(int i) {
        Rect s = sidebar();
        return new Rect(s.x() + 8, s.y() + 10 + i * 26, s.w() - 16, 22);
    }

    private Rect classTabRect(int i) {
        Rect t = panelTopbar();
        int tabW = t.w() / CLASS_TABS.length;
        return new Rect(t.x() + i * tabW, t.y(), tabW, t.h());
    }

    private Rect rowRect(int i) {
        Rect b = panelBody();
        return new Rect(b.x() + 14, b.y() + 14 + i * ROW_H, b.w() - 28, 20);
    }

    private Rect controlRect(int i) {
        Rect row = rowRect(i);
        // Cycle controls (color, terminal) are at rows 1 and 3; everything else is a toggle.
        boolean toggleRow = i != 1 && i != 3;
        int w = toggleRow ? 32 : 104;
        int h = toggleRow ? 16 : 18;
        return new Rect(row.right() - w, row.y() + (row.h() - h) / 2, w, h);
    }

    // --- rendering (NanoVG) -----------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        NVGPIPRenderer.draw(context, 0, 0, context.guiWidth(), context.guiHeight(), () -> {
            float gs = Minecraft.getInstance().getWindow().getGuiScale();
            NVGRenderer.push();
            NVGRenderer.scale(gs, gs);
            drawDashboard(mouseX, mouseY);
            NVGRenderer.pop();
        });
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
    }

    private void drawDashboard(int mouseX, int mouseY) {
        // Dim behind the window.
        NVGRenderer.rect(0, 0, this.width, this.height, Theme.SCREEN_DIM);

        NVGRenderer.rect(left, top, PANEL_W, PANEL_H, Theme.WINDOW_BG, 6);
        drawTitleBar(mouseX, mouseY);
        drawSidebar(mouseX, mouseY);

        Rect p = panel();
        NVGRenderer.rect(p.x(), p.y(), p.w(), p.h(), Theme.PANEL_BG, 5);
        drawTopbar(mouseX, mouseY);
        drawBody(mouseX, mouseY);
    }

    private void textMid(String s, float x, Rect within, int color) {
        NVGRenderer.text(s, x, within.y() + (within.h() - FONT) / 2f, FONT, color);
    }

    private void drawTitleBar(int mouseX, int mouseY) {
        Rect bar = titleBar();
        NVGRenderer.rect(bar.x(), bar.y(), bar.w(), bar.h(), Theme.TITLE_BAR_BG, 6);
        NVGRenderer.text("peekaddons", left + 10, top + 6, FONT, Theme.TEXT);
        float subX = left + 10 + NVGRenderer.textWidth("peekaddons ", FONT) + 6;
        NVGRenderer.text("F7 Dungeon Guide", subX, top + 6, FONT, Theme.TEXT_MUTED);

        Rect close = closeButton();
        boolean hover = close.contains(mouseX, mouseY);
        NVGRenderer.text("x", close.x() + 3, close.y() + 2, FONT + 1, hover ? Theme.CLOSE_HOVER : Theme.TEXT_MUTED);
    }

    private void drawSidebar(int mouseX, int mouseY) {
        Rect s = sidebar();
        NVGRenderer.rect(s.x(), s.y(), s.w(), s.h(), Theme.SIDEBAR_BG);
        NVGRenderer.rect(s.right() - 1, s.y(), 1, s.h(), Theme.DIVIDER);

        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            Rect r = categoryRect(i);
            boolean selected = categories[i] == category;
            if (selected) {
                NVGRenderer.rect(r.x(), r.y(), r.w(), r.h(), Theme.ACCENT_DIM, 4);
                NVGRenderer.rect(r.x(), r.y() + 3, 2, r.h() - 6, Theme.ACCENT);
            } else if (r.contains(mouseX, mouseY)) {
                NVGRenderer.rect(r.x(), r.y(), r.w(), r.h(), Theme.ROW_BG_HOVER, 4);
            }
            textMid(categories[i].label, r.x() + 10, r, selected ? Theme.TEXT : Theme.TEXT_MUTED);
        }
    }

    private void drawTopbar(int mouseX, int mouseY) {
        Rect t = panelTopbar();
        NVGRenderer.rect(t.x(), t.y(), t.w(), t.h(), Theme.TOPBAR_BG, 5);

        if (category != Category.CLASSES) {
            textMid(category.label, t.x() + 12, t, Theme.TEXT);
            return;
        }
        for (int i = 0; i < CLASS_TABS.length; i++) {
            Rect tab = classTabRect(i);
            boolean selected = CLASS_TABS[i] == classTab;
            String label = CLASS_TABS[i].displayName();
            float textX = tab.x() + (tab.w() - NVGRenderer.textWidth(label, FONT)) / 2f;
            textMid(label, textX, tab, selected ? Theme.TEXT : Theme.TEXT_MUTED);
            if (selected) {
                NVGRenderer.rect(textX, tab.bottom() - 3, NVGRenderer.textWidth(label, FONT), 1, Theme.ACCENT);
            }
        }
    }

    private void drawBody(int mouseX, int mouseY) {
        if (category != Category.CLASSES) {
            String msg = category.label + " — coming soon";
            Rect b = panelBody();
            float x = b.x() + (b.w() - NVGRenderer.textWidth(msg, FONT)) / 2f;
            NVGRenderer.text(msg, x, b.y() + b.h() / 2f - 4, FONT, Theme.TEXT_MUTED);
            return;
        }
        ClassConfig cfg = PeekConfig.get().forClass(classTab);
        toggleRow(mouseX, mouseY, 0, "Enable guide", cfg.enabled);
        cycleRow(mouseX, mouseY, 1, "Waypoint color", cfg.color.label(), cfg.color.argb());
        toggleRow(mouseX, mouseY, 2, "Show phase timer", cfg.showPhaseTimer);
        cycleRow(mouseX, mouseY, 3, "Terminal assignment", cfg.terminal.label(), 0);
        toggleRow(mouseX, mouseY, 4, "Maxor", cfg.showMaxor);
        toggleRow(mouseX, mouseY, 5, "Storm", cfg.showStorm);
        toggleRow(mouseX, mouseY, 6, "Goldor", cfg.showGoldor);
        toggleRow(mouseX, mouseY, 7, "Necron", cfg.showNecron);
    }

    private void toggleRow(int mouseX, int mouseY, int i, String label, boolean value) {
        Rect row = rowRect(i);
        if (row.contains(mouseX, mouseY)) {
            NVGRenderer.rect(row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, Theme.ROW_BG, 4);
        }
        textMid(label, row.x(), row, Theme.TEXT);

        Rect c = controlRect(i);
        NVGRenderer.rect(c.x(), c.y(), c.w(), c.h(), value ? Theme.ACCENT : Theme.TOGGLE_OFF, c.h() / 2f);
        float knob = c.h() - 4;
        float kx = value ? c.right() - knob - 2 : c.x() + 2;
        NVGRenderer.circle(kx + knob / 2f, c.y() + 2 + knob / 2f, knob / 2f, Theme.TOGGLE_KNOB);
    }

    private void cycleRow(int mouseX, int mouseY, int i, String label, String value, int swatch) {
        Rect row = rowRect(i);
        if (row.contains(mouseX, mouseY)) {
            NVGRenderer.rect(row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, Theme.ROW_BG, 4);
        }
        textMid(label, row.x(), row, Theme.TEXT);

        Rect c = controlRect(i);
        boolean hover = c.contains(mouseX, mouseY);
        NVGRenderer.rect(c.x(), c.y(), c.w(), c.h(), hover ? Theme.ROW_BG_HOVER : Theme.ROW_BG, 4);
        float textX = c.x() + 8;
        if (swatch != 0) {
            NVGRenderer.rect(c.x() + 6, c.y() + (c.h() - 8) / 2f, 8, 8, swatch, 2);
            textX = c.x() + 18;
        }
        textMid(value, textX, c, Theme.TEXT);
    }

    // --- input ------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();

        if (closeButton().contains(mx, my)) {
            onClose();
            return true;
        }
        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            if (categoryRect(i).contains(mx, my)) {
                category = categories[i];
                return true;
            }
        }
        if (category == Category.CLASSES) {
            for (int i = 0; i < CLASS_TABS.length; i++) {
                if (classTabRect(i).contains(mx, my)) {
                    classTab = CLASS_TABS[i];
                    return true;
                }
            }
            if (handleSettingClick(mx, my)) {
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean handleSettingClick(double mx, double my) {
        for (int i = 0; i <= 7; i++) {
            if (!rowRect(i).contains(mx, my) && !controlRect(i).contains(mx, my)) {
                continue;
            }
            ClassConfig cfg = PeekConfig.get().forClass(classTab);
            switch (i) {
                case 0 -> cfg.enabled = !cfg.enabled;
                case 1 -> cfg.color = cfg.color.next();
                case 2 -> cfg.showPhaseTimer = !cfg.showPhaseTimer;
                case 3 -> cfg.terminal = cfg.terminal.next();
                case 4 -> cfg.showMaxor = !cfg.showMaxor;
                case 5 -> cfg.showStorm = !cfg.showStorm;
                case 6 -> cfg.showGoldor = !cfg.showGoldor;
                case 7 -> cfg.showNecron = !cfg.showNecron;
                default -> { return false; }
            }
            PeekConfig.get().save();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        PeekConfig.get().save();
        super.onClose();
    }
}
