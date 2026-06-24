package org.peekaddons.skyblock.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;

/**
 * The peekaddons dashboard.
 *
 * <p>Two-level navigation: the left <b>sidebar</b> selects a top-level {@link Category}; the
 * <b>panel's own topbar</b> (inside the center panel, beside the sidebar) selects a sub-category.
 * For {@link Category#CLASSES} the sub-categories are the five dungeon classes, and the panel body
 * renders the selected class's settings. Other categories are stubbed for now.
 */
public final class DashboardScreen extends Screen {

    private enum Category {
        CLASSES("Classes"),
        GENERAL("General"),
        WAYPOINTS("Waypoints"),
        TERMINALS("Terminals"),
        ABOUT("About");

        final String label;

        Category(String label) {
            this.label = label;
        }
    }

    /** The five class modules shown as tabs under the Classes category. */
    private static final DungeonClass[] CLASS_TABS = {
            DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER,
            DungeonClass.MAGE, DungeonClass.TANK,
    };

    // Geometry constants.
    private static final int PANEL_W = 380;
    private static final int PANEL_H = 232;
    private static final int TITLE_H = 20;
    private static final int SIDEBAR_W = 104;
    private static final int TOPBAR_H = 24;
    private static final int ROW_H = 26;

    private Category category = Category.CLASSES;
    private DungeonClass classTab = DungeonClass.ARCHER;

    // Computed in init().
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

    // --- region helpers (shared by render + click) -------------------------

    private Rect window() {
        return new Rect(left, top, PANEL_W, PANEL_H);
    }

    private Rect titleBar() {
        return new Rect(left, top, PANEL_W, TITLE_H);
    }

    private Rect closeButton() {
        return new Rect(left + PANEL_W - 18, top + (TITLE_H - 12) / 2, 12, 12);
    }

    private Rect sidebar() {
        return new Rect(left, top + TITLE_H, SIDEBAR_W, PANEL_H - TITLE_H);
    }

    private Rect panel() {
        return new Rect(left + SIDEBAR_W, top + TITLE_H, PANEL_W - SIDEBAR_W, PANEL_H - TITLE_H);
    }

    private Rect panelTopbar() {
        Rect p = panel();
        return new Rect(p.x(), p.y(), p.w(), TOPBAR_H);
    }

    private Rect panelBody() {
        Rect p = panel();
        return new Rect(p.x(), p.y() + TOPBAR_H, p.w(), p.h() - TOPBAR_H);
    }

    private Rect categoryRect(int index) {
        Rect s = sidebar();
        return new Rect(s.x() + 8, s.y() + 10 + index * 26, s.w() - 16, 22);
    }

    private Rect classTabRect(int index) {
        Rect t = panelTopbar();
        int tabW = t.w() / CLASS_TABS.length;
        return new Rect(t.x() + index * tabW, t.y(), tabW, t.h());
    }

    private Rect rowRect(int index) {
        Rect b = panelBody();
        return new Rect(b.x() + 14, b.y() + 14 + index * ROW_H, b.w() - 28, 20);
    }

    /** Clickable control area at the right of a settings row. */
    private Rect controlRect(int index) {
        Rect row = rowRect(index);
        boolean toggleRow = index == 0 || index == 2;
        int w = toggleRow ? 32 : 104;
        int h = toggleRow ? 16 : 18;
        int x = row.right() - w;
        int y = row.y() + (row.h() - h) / 2;
        return new Rect(x, y, w, h);
    }

    // --- rendering ---------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, Theme.SCREEN_DIM);

        GuiUtil.roundedRect(g, window(), 6, Theme.WINDOW_BG);
        renderTitleBar(g, mouseX, mouseY);
        renderSidebar(g, mouseX, mouseY);

        GuiUtil.roundedRect(g, panel(), 5, Theme.PANEL_BG);
        renderTopbar(g, mouseX, mouseY);
        renderBody(g, mouseX, mouseY);
    }

    private void renderTitleBar(GuiGraphics g, int mouseX, int mouseY) {
        GuiUtil.roundedRect(g, titleBar(), 6, Theme.TITLE_BAR_BG);
        g.drawString(this.font, "peekaddons", left + 10, top + (TITLE_H - 8) / 2, Theme.TEXT);
        String sub = "F7 Dungeon Guide";
        g.drawString(this.font, sub, left + 10 + this.font.width("peekaddons ") + 6,
                top + (TITLE_H - 8) / 2, Theme.TEXT_MUTED);

        Rect close = closeButton();
        boolean hover = close.contains(mouseX, mouseY);
        g.drawString(this.font, "x", close.x() + 3, close.y() + 2,
                hover ? Theme.CLOSE_HOVER : Theme.TEXT_MUTED);
    }

    private void renderSidebar(GuiGraphics g, int mouseX, int mouseY) {
        GuiUtil.roundedRect(g, sidebar(), 0, Theme.SIDEBAR_BG);
        // Divider between sidebar and panel.
        Rect s = sidebar();
        g.fill(s.right() - 1, s.y(), s.right(), s.bottom(), Theme.DIVIDER);

        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            Rect r = categoryRect(i);
            boolean selected = categories[i] == category;
            boolean hover = r.contains(mouseX, mouseY);
            if (selected) {
                GuiUtil.roundedRect(g, r, 4, Theme.ACCENT_DIM);
                // Accent marker on the left edge.
                g.fill(r.x(), r.y() + 3, r.x() + 2, r.bottom() - 3, Theme.ACCENT);
            } else if (hover) {
                GuiUtil.roundedRect(g, r, 4, Theme.ROW_BG_HOVER);
            }
            int textColor = selected ? Theme.TEXT : Theme.TEXT_MUTED;
            g.drawString(this.font, categories[i].label, r.x() + 10,
                    r.y() + (r.h() - 8) / 2, textColor);
        }
    }

    private void renderTopbar(GuiGraphics g, int mouseX, int mouseY) {
        GuiUtil.roundedRect(g, panelTopbar(), 5, Theme.TOPBAR_BG);

        if (category != Category.CLASSES) {
            g.drawString(this.font, category.label, panelTopbar().x() + 12,
                    panelTopbar().y() + (TOPBAR_H - 8) / 2, Theme.TEXT);
            return;
        }

        for (int i = 0; i < CLASS_TABS.length; i++) {
            Rect tab = classTabRect(i);
            boolean selected = CLASS_TABS[i] == classTab;
            boolean hover = tab.contains(mouseX, mouseY);
            String label = CLASS_TABS[i].displayName();
            int textColor = selected ? Theme.TEXT : (hover ? Theme.TEXT : Theme.TEXT_MUTED);
            int textX = tab.x() + (tab.w() - this.font.width(label)) / 2;
            g.drawString(this.font, label, textX, tab.y() + (tab.h() - 8) / 2, textColor);
            if (selected) {
                int underlineW = this.font.width(label);
                g.fill(textX, tab.bottom() - 3, textX + underlineW, tab.bottom() - 2, Theme.ACCENT);
            }
        }
    }

    private void renderBody(GuiGraphics g, int mouseX, int mouseY) {
        if (category != Category.CLASSES) {
            String msg = category.label + " — coming soon";
            Rect b = panelBody();
            int x = b.x() + (b.w() - this.font.width(msg)) / 2;
            int y = b.y() + b.h() / 2 - 4;
            g.drawString(this.font, msg, x, y, Theme.TEXT_MUTED);
            return;
        }

        ClassConfig cfg = PeekConfig.get().forClass(classTab);
        renderToggleRow(g, mouseX, mouseY, 0, "Enable guide", cfg.enabled);
        renderCycleRow(g, mouseX, mouseY, 1, "Waypoint color", cfg.color.label(), cfg.color.argb());
        renderToggleRow(g, mouseX, mouseY, 2, "Show phase timer", cfg.showPhaseTimer);
        renderCycleRow(g, mouseX, mouseY, 3, "Terminal assignment", cfg.terminal.label(), 0);
    }

    private void renderToggleRow(GuiGraphics g, int mouseX, int mouseY, int index,
                                 String label, boolean value) {
        Rect row = rowRect(index);
        if (row.contains(mouseX, mouseY)) {
            GuiUtil.roundedRect(g, row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, 4,
                    Theme.ROW_BG);
        }
        g.drawString(this.font, label, row.x(), row.y() + (row.h() - 8) / 2, Theme.TEXT);
        GuiUtil.toggle(g, controlRect(index), value);
    }

    private void renderCycleRow(GuiGraphics g, int mouseX, int mouseY, int index,
                                String label, String value, int swatchColor) {
        Rect row = rowRect(index);
        if (row.contains(mouseX, mouseY)) {
            GuiUtil.roundedRect(g, row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, 4,
                    Theme.ROW_BG);
        }
        g.drawString(this.font, label, row.x(), row.y() + (row.h() - 8) / 2, Theme.TEXT);

        Rect control = controlRect(index);
        boolean hover = control.contains(mouseX, mouseY);
        GuiUtil.roundedRect(g, control, 4, hover ? Theme.ROW_BG_HOVER : Theme.ROW_BG);
        int textX = control.x() + 8;
        if (swatchColor != 0) {
            GuiUtil.swatch(g, control.x() + 6, control.y() + (control.h() - 8) / 2, 8, swatchColor);
            textX = control.x() + 18;
        }
        g.drawString(this.font, value, textX, control.y() + (control.h() - 8) / 2, Theme.TEXT);
    }

    // --- input -------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closeButton().contains(mouseX, mouseY)) {
            onClose();
            return true;
        }

        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            if (categoryRect(i).contains(mouseX, mouseY)) {
                category = categories[i];
                return true;
            }
        }

        if (category == Category.CLASSES) {
            for (int i = 0; i < CLASS_TABS.length; i++) {
                if (classTabRect(i).contains(mouseX, mouseY)) {
                    classTab = CLASS_TABS[i];
                    return true;
                }
            }
            if (handleSettingClick(mouseX, mouseY)) {
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleSettingClick(double mouseX, double mouseY) {
        for (int i = 0; i <= 3; i++) {
            if (!rowRect(i).contains(mouseX, mouseY) && !controlRect(i).contains(mouseX, mouseY)) {
                continue;
            }
            ClassConfig cfg = PeekConfig.get().forClass(classTab);
            switch (i) {
                case 0 -> cfg.enabled = !cfg.enabled;
                case 1 -> cfg.color = cfg.color.next();
                case 2 -> cfg.showPhaseTimer = !cfg.showPhaseTimer;
                case 3 -> cfg.terminal = cfg.terminal.next();
                default -> {
                    return false;
                }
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
