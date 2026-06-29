package org.peekaddons.skyblock.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.PartyConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.config.WaypointColor;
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
        CLASSES("Classes"), PARTY("Party"), SETTINGS("Settings"), ABOUT("About");
        final String label;
        Category(String label) { this.label = label; }
    }

    /** Width reserved at the right of a slider control for its value text. */
    private static final int SLIDER_VAL_W = 30;
    /** Height of a section header in the class panel. */
    private static final int HEADER_H = 16;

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
    /** Index of the Settings slider currently being dragged, or -1. */
    private int draggingSlider = -1;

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

    /** Right-aligned rect for a toggle switch within {@code row}. */
    private static Rect toggleControlRect(Rect row) {
        int w = 32;
        int h = 16;
        return new Rect(row.right() - w, row.y() + (row.h() - h) / 2, w, h);
    }

    /** Right-aligned rect for a (wider) cycle/slider control within {@code row}. */
    private static Rect cycleControlRect(Rect row) {
        int w = 104;
        int h = 18;
        return new Rect(row.right() - w, row.y() + (row.h() - h) / 2, w, h);
    }

    private Rect cycleControlRect(int i) {
        return cycleControlRect(rowRect(i));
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
        NVGRenderer.text("PeekAddons", left + 10, top + 6, FONT, Theme.TEXT);
        float subX = left + 10 + NVGRenderer.textWidth("PeekAddons ", FONT) + 6;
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
        if (category == Category.PARTY) {
            // How the party split shared work; a class's route adapts to it (see F7Waypoints.forPhase).
            PartyConfig party = PeekConfig.get().party;
            toggleRow(mouseX, mouseY, 0, "Green -> Yellow", party.greenToYellow);
            toggleRow(mouseX, mouseY, 1, "Purple -> Yellow", party.purpleToYellow);
            return;
        }
        if (category == Category.SETTINGS) {
            List<SettingSlider> sliders = settingsSliders();
            for (int i = 0; i < sliders.size(); i++) {
                sliderRow(mouseX, mouseY, i, sliders.get(i));
            }
            // The Dungeon Breaker block highlight color, cycled like the per-class waypoint color.
            WaypointColor db = PeekConfig.get().dbBlockColor;
            drawCycle(mouseX, mouseY, rowRect(sliders.size()), "DB block color", db.label(), db.argb());
            return;
        }
        if (category != Category.CLASSES) {
            String msg = category.label + " — coming soon";
            Rect b = panelBody();
            float x = b.x() + (b.w() - NVGRenderer.textWidth(msg, FONT)) / 2f;
            NVGRenderer.text(msg, x, b.y() + b.h() / 2f - 4, FONT, Theme.TEXT_MUTED);
            return;
        }
        for (Placed p : layoutClass()) {
            switch (p.item()) {
                case HeaderItem h -> drawHeader(p.rect(), h.label());
                case ToggleItem t -> drawToggle(mouseX, mouseY, p.rect(), t.label(), t.get().getAsBoolean());
                case CycleItem c -> drawCycle(mouseX, mouseY, p.rect(), c.label(), c.value().get(),
                        c.swatch().getAsInt());
            }
        }
    }

    // --- class panel items: grouped sections (headers + toggles + the color cycle) ----------

    /** A row in the class panel: a section header, a toggle, or a cycle control. */
    private sealed interface Item permits HeaderItem, ToggleItem, CycleItem {
    }

    private record HeaderItem(String label) implements Item {
    }

    private record ToggleItem(String label, BooleanSupplier get, Runnable action) implements Item {
    }

    private record CycleItem(String label, Supplier<String> value, IntSupplier swatch, Runnable action)
            implements Item {
    }

    /** A laid-out class-panel item with its on-screen rect. */
    private record Placed(Item item, Rect rect) {
    }

    /** The class panel's rows for the current class, grouped into sections. */
    private List<Item> classItems() {
        ClassConfig cfg = PeekConfig.get().forClass(classTab);
        List<Item> items = new ArrayList<>();
        items.add(new ToggleItem("Enable text guide", () -> cfg.enabled, () -> cfg.enabled = !cfg.enabled));
        items.add(new HeaderItem("Show waypoints"));
        items.add(new ToggleItem("Maxor", () -> cfg.showMaxor, () -> cfg.showMaxor = !cfg.showMaxor));
        items.add(new ToggleItem("Storm", () -> cfg.showStorm, () -> cfg.showStorm = !cfg.showStorm));
        items.add(new ToggleItem("Goldor", () -> cfg.showGoldor, () -> cfg.showGoldor = !cfg.showGoldor));
        items.add(new ToggleItem("Necron", () -> cfg.showNecron, () -> cfg.showNecron = !cfg.showNecron));
        items.add(new CycleItem("Waypoint color", () -> cfg.color.label(), () -> cfg.color.argb(),
                () -> cfg.color = cfg.color.next()));
        // Assignments shown only on the relevant class. i4/SSC are party-wide (one player each); Early
        // Enter 2 is per-class so Archer and Mage toggle it independently.
        List<Item> assign = new ArrayList<>();
        PartyConfig party = PeekConfig.get().party;
        switch (classTab) {
            case BERSERK -> assign.add(new ToggleItem("Handles i4",
                    () -> party.berserkerI4, () -> party.berserkerI4 = !party.berserkerI4));
            case ARCHER -> {
                assign.add(new ToggleItem("Simon Says Camp (SSC)",
                        () -> party.ssc, () -> party.ssc = !party.ssc));
                assign.add(new ToggleItem("Early Enter 2",
                        () -> cfg.earlyEnter2, () -> cfg.earlyEnter2 = !cfg.earlyEnter2));
            }
            case MAGE -> assign.add(new ToggleItem("Early Enter 2",
                    () -> cfg.earlyEnter2, () -> cfg.earlyEnter2 = !cfg.earlyEnter2));
            default -> {
            }
        }
        if (!assign.isEmpty()) {
            items.add(new HeaderItem("Assignment"));
            items.addAll(assign);
        }
        return items;
    }

    /** Lays out {@link #classItems()} top-to-bottom — headers compact, controls a row tall. */
    private List<Placed> layoutClass() {
        Rect b = panelBody();
        int x = b.x() + 14;
        int w = b.w() - 28;
        int y = b.y() + 10;
        List<Placed> placed = new ArrayList<>();
        for (Item item : classItems()) {
            if (item instanceof HeaderItem) {
                placed.add(new Placed(item, new Rect(x, y, w, HEADER_H)));
                y += HEADER_H;
            } else {
                placed.add(new Placed(item, new Rect(x, y + 2, w, 20)));
                y += 24;
            }
        }
        return placed;
    }


    private void toggleRow(int mouseX, int mouseY, int i, String label, boolean value) {
        drawToggle(mouseX, mouseY, rowRect(i), label, value);
    }

    private void drawToggle(int mouseX, int mouseY, Rect row, String label, boolean value) {
        if (row.contains(mouseX, mouseY)) {
            NVGRenderer.rect(row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, Theme.ROW_BG, 4);
        }
        textMid(label, row.x(), row, Theme.TEXT);

        Rect c = toggleControlRect(row);
        NVGRenderer.rect(c.x(), c.y(), c.w(), c.h(), value ? Theme.ACCENT : Theme.TOGGLE_OFF, c.h() / 2f);
        float knob = c.h() - 4;
        float kx = value ? c.right() - knob - 2 : c.x() + 2;
        NVGRenderer.circle(kx + knob / 2f, c.y() + 2 + knob / 2f, knob / 2f, Theme.TOGGLE_KNOB);
    }

    private void drawCycle(int mouseX, int mouseY, Rect row, String label, String value, int swatch) {
        if (row.contains(mouseX, mouseY)) {
            NVGRenderer.rect(row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, Theme.ROW_BG, 4);
        }
        textMid(label, row.x(), row, Theme.TEXT);

        Rect c = cycleControlRect(row);
        boolean hover = c.contains(mouseX, mouseY);
        NVGRenderer.rect(c.x(), c.y(), c.w(), c.h(), hover ? Theme.ROW_BG_HOVER : Theme.ROW_BG, 4);
        float textX = c.x() + 8;
        if (swatch != 0) {
            NVGRenderer.rect(c.x() + 6, c.y() + (c.h() - 8) / 2f, 8, 8, swatch, 2);
            textX = c.x() + 18;
        }
        textMid(value, textX, c, Theme.TEXT);
    }

    /** A section header: a muted label with a divider line trailing to the right edge. */
    private void drawHeader(Rect row, String label) {
        NVGRenderer.text(label, row.x(), row.y() + (row.h() - FONT) / 2f, FONT, Theme.TEXT_MUTED);
        float lineX = row.x() + NVGRenderer.textWidth(label, FONT) + 6;
        NVGRenderer.rect(lineX, row.y() + row.h() / 2f, row.right() - lineX, 1, Theme.DIVIDER);
    }

    /** One draggable Settings slider, bound to a config float via {@code getter}/{@code setter}. */
    private record SettingSlider(String label, float min, float max,
                                 Supplier<Float> getter, Consumer<Float> setter, Function<Float, String> fmt) {
    }

    /** The Settings sliders, in display order, all controlling the path arrows. */
    private static List<SettingSlider> settingsSliders() {
        PeekConfig c = PeekConfig.get();
        return List.of(
                new SettingSlider("Arrow speed", 0f, 6.0f, () -> c.arrowSpeed, v -> c.arrowSpeed = v,
                        v -> String.format(Locale.ROOT, "%.1f/s", v)),
                new SettingSlider("Arrow size", 0.25f, 1.5f, () -> c.arrowSize, v -> c.arrowSize = v,
                        v -> String.format(Locale.ROOT, "%.2f", v)),
                new SettingSlider("Visibility", 0f, 1.0f, () -> c.arrowAlpha, v -> c.arrowAlpha = v,
                        v -> Math.round(v * 100) + "%"),
                new SettingSlider("Thickness", 1.0f, 20.0f, () -> c.arrowThickness, v -> c.arrowThickness = v,
                        v -> String.format(Locale.ROOT, "%.1f", v)),
                new SettingSlider("Arrow spacing", 1.0f, 8.0f, () -> c.arrowSpacing, v -> c.arrowSpacing = v,
                        v -> String.format(Locale.ROOT, "%.1f", v)));
    }

    private void sliderRow(int mouseX, int mouseY, int i, SettingSlider slider) {
        Rect row = rowRect(i);
        if (row.contains(mouseX, mouseY)) {
            NVGRenderer.rect(row.x() - 6, row.y() - 3, row.w() + 12, row.h() + 6, Theme.ROW_BG, 4);
        }
        textMid(slider.label(), row.x(), row, Theme.TEXT);

        Rect c = cycleControlRect(i);
        float trackX = c.x();
        float trackW = c.w() - SLIDER_VAL_W;
        float trackY = c.y() + c.h() / 2f;
        float value = slider.getter().get();
        float frac = clamp01((value - slider.min()) / (slider.max() - slider.min()));
        NVGRenderer.rect(trackX, trackY - 1.5f, trackW, 3, Theme.TOGGLE_OFF, 1.5f);
        NVGRenderer.rect(trackX, trackY - 1.5f, trackW * frac, 3, Theme.ACCENT, 1.5f);
        NVGRenderer.circle(trackX + trackW * frac, trackY, 4, Theme.TOGGLE_KNOB);
        textMid(slider.fmt().apply(value), trackX + trackW + 6, c, Theme.TEXT);
    }

    /** The Settings slider whose track row is under the cursor, or -1. */
    private int sliderAt(double mx, double my) {
        List<SettingSlider> sliders = settingsSliders();
        for (int i = 0; i < sliders.size(); i++) {
            Rect c = cycleControlRect(i);
            Rect row = rowRect(i);
            if (mx >= c.x() && mx <= c.right() && my >= row.y() - 3 && my <= row.bottom() + 3) {
                return i;
            }
        }
        return -1;
    }

    /** Sets slider {@code i}'s bound value from the cursor x, snapped to a clean step. */
    private void setSliderFromMouse(int i, double mx) {
        SettingSlider slider = settingsSliders().get(i);
        Rect c = cycleControlRect(i);
        float trackW = c.w() - SLIDER_VAL_W;
        float frac = clamp01((float) ((mx - c.x()) / trackW));
        float value = slider.min() + frac * (slider.max() - slider.min());
        // Finer steps for the smaller-range sliders (visibility 0..1, arrow size ≤1.5).
        float step = slider.max() <= 1.0f ? 0.01f : (slider.max() <= 2.0f ? 0.05f : 0.1f);
        value = Math.round(value / step) * step;
        slider.setter().accept(value);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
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
        } else if (category == Category.PARTY && handlePartyClick(mx, my)) {
            return true;
        } else if (category == Category.SETTINGS) {
            int i = sliderAt(mx, my);
            if (i >= 0) {
                draggingSlider = i;
                setSliderFromMouse(i, mx);
                return true;
            }
            // Click the DB block color row to cycle to the next color.
            if (rowRect(settingsSliders().size()).contains(mx, my)) {
                PeekConfig cfg = PeekConfig.get();
                cfg.dbBlockColor = cfg.dbBlockColor.next();
                cfg.save();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingSlider >= 0) {
            setSliderFromMouse(draggingSlider, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider >= 0) {
            draggingSlider = -1;
            PeekConfig.get().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private boolean handleSettingClick(double mx, double my) {
        for (Placed p : layoutClass()) {
            if (!p.rect().contains(mx, my)) {
                continue;
            }
            if (p.item() instanceof ToggleItem t) {
                t.action().run();
            } else if (p.item() instanceof CycleItem c) {
                c.action().run();
            } else {
                return false;   // header — not interactive
            }
            PeekConfig.get().save();
            return true;
        }
        return false;
    }

    private boolean handlePartyClick(double mx, double my) {
        PartyConfig party = PeekConfig.get().party;
        if (rowRect(0).contains(mx, my)) {
            // Mutually exclusive pair: enabling one disables the other.
            party.greenToYellow = true;
            party.purpleToYellow = false;
        } else if (rowRect(1).contains(mx, my)) {
            party.purpleToYellow = true;
            party.greenToYellow = false;
        } else {
            return false;
        }
        PeekConfig.get().save();
        return true;
    }

    @Override
    public void onClose() {
        PeekConfig.get().save();
        super.onClose();
    }
}
