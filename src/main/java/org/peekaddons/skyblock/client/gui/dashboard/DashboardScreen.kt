package org.peekaddons.skyblock.client.gui.dashboard

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import org.peekaddons.skyblock.client.callout.Callouts
import org.peekaddons.skyblock.client.config.ClassConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonMechanic
import org.peekaddons.skyblock.client.gui.render.NVGPIPRenderer
import org.peekaddons.skyblock.client.gui.render.NVGRenderer
import java.util.EnumSet
import java.util.Locale

/**
 * The peekaddons dashboard, drawn with NanoVG (MC 26.x removed immediate-mode GuiGraphics). Two-level
 * navigation: the left sidebar selects a [Category]; the center panel's own topbar selects a sub-category.
 * For [Category.CLASSES] the sub-categories are the five classes, and the body renders that class's settings.
 * All layout/hit-testing is in GUI-scaled coordinates; the NanoVG canvas is scaled by the GUI scale so those
 * coordinates map 1:1 to what's drawn (and to the mouse position).
 */
class DashboardScreen : Screen(Component.literal("peekaddons")) {

    private enum class Category(val label: String) {
        CLASSES("Classes"), CALLOUTS("Callouts"), SETTINGS("Settings"), ABOUT("About")
    }

    // --- class-panel item model -------------------------------------------

    private sealed interface Item
    private class HeaderItem(val label: String) : Item
    private class ToggleItem(val label: String, val get: () -> Boolean, val action: () -> Unit) : Item
    private class CycleItem(val label: String, val value: () -> String, val swatch: () -> Int, val action: () -> Unit) : Item
    private class Placed(val item: Item, val rect: Rect)

    /** One draggable Settings slider, bound to a config float via [getter]/[setter]. */
    private class SettingSlider(
        val label: String, val min: Float, val max: Float,
        val getter: () -> Float, val setter: (Float) -> Unit, val fmt: (Float) -> String,
    )

    private var category = Category.CLASSES
    private var classTab = DungeonClass.ARCHER

    /** Index of the Settings slider currently being dragged, or -1. */
    private var draggingSlider = -1

    /** Spot label of the callout whose text field is being edited, or `null`; [editBuffer] holds the live text. */
    private var editingCallout: String? = null
    private var editBuffer = ""

    private var left = 0
    private var top = 0

    override fun init() {
        left = (width - PANEL_W) / 2
        top = (height - PANEL_H) / 2
    }

    override fun isPauseScreen(): Boolean = false

    // --- region helpers (GUI-scaled coords; shared by render + click) ------

    private fun titleBar() = Rect(left, top, PANEL_W, TITLE_H)
    private fun closeButton() = Rect(left + PANEL_W - 18, top + (TITLE_H - 12) / 2, 12, 12)
    private fun sidebar() = Rect(left, top + TITLE_H, SIDEBAR_W, PANEL_H - TITLE_H)
    private fun panel() = Rect(left + SIDEBAR_W, top + TITLE_H, PANEL_W - SIDEBAR_W, PANEL_H - TITLE_H)
    private fun panelTopbar(): Rect { val p = panel(); return Rect(p.x, p.y, p.w, TOPBAR_H) }
    private fun panelBody(): Rect { val p = panel(); return Rect(p.x, p.y + TOPBAR_H, p.w, p.h - TOPBAR_H) }

    private fun categoryRect(i: Int): Rect { val s = sidebar(); return Rect(s.x + 8, s.y + 10 + i * 26, s.w - 16, 22) }

    private fun classTabRect(i: Int): Rect {
        val t = panelTopbar()
        val tabW = t.w / CLASS_TABS.size
        return Rect(t.x + i * tabW, t.y, tabW, t.h)
    }

    private fun rowRect(i: Int): Rect { val b = panelBody(); return Rect(b.x + 14, b.y + 14 + i * ROW_H, b.w - 28, 20) }

    /** Right-aligned rect for a toggle switch within `row`. */
    private fun toggleControlRect(row: Rect): Rect {
        val w = 32
        val h = 16
        return Rect(row.right - w, row.y + (row.h - h) / 2, w, h)
    }

    /** Right-aligned rect for a (wider) cycle/slider control within `row`. */
    private fun cycleControlRect(row: Rect): Rect {
        val w = 104
        val h = 18
        return Rect(row.right - w, row.y + (row.h - h) / 2, w, h)
    }

    private fun cycleControlRect(i: Int): Rect = cycleControlRect(rowRect(i))

    // --- NanoVG call wrappers (absorb Int→Float; Kotlin has no implicit widening) ---

    private fun nrect(x: Number, y: Number, w: Number, h: Number, argb: Int) =
        NVGRenderer.rect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), argb)

    private fun nrect(x: Number, y: Number, w: Number, h: Number, argb: Int, radius: Number) =
        NVGRenderer.rect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), argb, radius.toFloat())

    private fun ntext(s: String, x: Number, y: Number, size: Float, argb: Int) =
        NVGRenderer.text(s, x.toFloat(), y.toFloat(), size, argb)

    private fun ncircle(x: Number, y: Number, radius: Number, argb: Int) =
        NVGRenderer.circle(x.toFloat(), y.toFloat(), radius.toFloat(), argb)

    // --- rendering (NanoVG) -----------------------------------------------

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        NVGPIPRenderer.draw(context, 0, 0, context.guiWidth(), context.guiHeight()) {
            val gs = Minecraft.getInstance().window.guiScale.toFloat()
            NVGRenderer.push()
            NVGRenderer.scale(gs, gs)
            drawDashboard(mouseX, mouseY)
            NVGRenderer.pop()
        }
        super.extractRenderState(context, mouseX, mouseY, deltaTicks)
    }

    private fun drawDashboard(mouseX: Int, mouseY: Int) {
        nrect(0, 0, width, height, Theme.SCREEN_DIM)
        nrect(left, top, PANEL_W, PANEL_H, Theme.WINDOW_BG, 6)
        drawTitleBar(mouseX, mouseY)
        drawSidebar(mouseX, mouseY)

        val p = panel()
        nrect(p.x, p.y, p.w, p.h, Theme.PANEL_BG, 5)
        drawTopbar(mouseX, mouseY)
        drawBody(mouseX, mouseY)
    }

    private fun textMid(s: String, x: Number, within: Rect, color: Int) {
        ntext(s, x, within.y + (within.h - FONT) / 2f, FONT, color)
    }

    private fun drawTitleBar(mouseX: Int, mouseY: Int) {
        val bar = titleBar()
        nrect(bar.x, bar.y, bar.w, bar.h, Theme.TITLE_BAR_BG, 6)
        ntext("PeekAddons", left + 10, top + 6, FONT, Theme.TEXT)
        val subX = left + 10 + NVGRenderer.textWidth("PeekAddons ", FONT) + 6
        ntext("F7 Dungeon Guide", subX, top + 6, FONT, Theme.TEXT_MUTED)

        val close = closeButton()
        val hover = close.contains(mouseX, mouseY)
        ntext("x", close.x + 3, close.y + 2, FONT + 1, if (hover) Theme.CLOSE_HOVER else Theme.TEXT_MUTED)
    }

    private fun drawSidebar(mouseX: Int, mouseY: Int) {
        val s = sidebar()
        nrect(s.x, s.y, s.w, s.h, Theme.SIDEBAR_BG)
        nrect(s.right - 1, s.y, 1, s.h, Theme.DIVIDER)

        val categories = Category.entries
        for (i in categories.indices) {
            val r = categoryRect(i)
            val selected = categories[i] == category
            if (selected) {
                nrect(r.x, r.y, r.w, r.h, Theme.ACCENT_DIM, 4)
                nrect(r.x, r.y + 3, 2, r.h - 6, Theme.ACCENT)
            } else if (r.contains(mouseX, mouseY)) {
                nrect(r.x, r.y, r.w, r.h, Theme.ROW_BG_HOVER, 4)
            }
            textMid(categories[i].label, r.x + 10, r, if (selected) Theme.TEXT else Theme.TEXT_MUTED)
        }
    }

    private fun drawTopbar(mouseX: Int, mouseY: Int) {
        val t = panelTopbar()
        nrect(t.x, t.y, t.w, t.h, Theme.TOPBAR_BG, 5)

        if (category != Category.CLASSES) {
            textMid(category.label, t.x + 12, t, Theme.TEXT)
            return
        }
        for (i in CLASS_TABS.indices) {
            val tab = classTabRect(i)
            val selected = CLASS_TABS[i] == classTab
            val label = CLASS_TABS[i].displayName()
            val textX = tab.x + (tab.w - NVGRenderer.textWidth(label, FONT)) / 2f
            textMid(label, textX, tab, if (selected) Theme.TEXT else Theme.TEXT_MUTED)
            if (selected) {
                nrect(textX, tab.bottom - 3, NVGRenderer.textWidth(label, FONT), 1, Theme.ACCENT)
            }
        }
    }

    private fun drawBody(mouseX: Int, mouseY: Int) {
        if (category == Category.CALLOUTS) {
            val cc = PeekConfig.get().callouts
            toggleRow(mouseX, mouseY, 0, "Enable party callouts", cc.enabled)
            val entries = Callouts.entries()
            if (entries.isEmpty()) {
                textMid("No callouts configured (add \"callout\" to a spot's trigger)",
                    rowRect(1).x, rowRect(1), Theme.TEXT_MUTED)
                return
            }
            for (i in entries.indices) {
                calloutRow(mouseX, mouseY, i + 1, entries[i], !cc.disabled.contains(entries[i].label))
            }
            return
        }
        if (category == Category.SETTINGS) {
            val sliders = settingsSliders()
            for (i in sliders.indices) sliderRow(mouseX, mouseY, i, sliders[i])
            // The Dungeon Breaker block highlight color, cycled like the per-class waypoint color.
            val db = PeekConfig.get().dbBlockColor
            drawCycle(mouseX, mouseY, rowRect(sliders.size), "DB block color", db.label(), db.argb())
            return
        }
        if (category != Category.CLASSES) {
            val msg = category.label + " — coming soon"
            val b = panelBody()
            val x = b.x + (b.w - NVGRenderer.textWidth(msg, FONT)) / 2f
            ntext(msg, x, b.y + b.h / 2f - 4, FONT, Theme.TEXT_MUTED)
            return
        }
        for (p in layoutClass()) {
            when (val item = p.item) {
                is HeaderItem -> drawHeader(p.rect, item.label)
                is ToggleItem -> drawToggle(mouseX, mouseY, p.rect, item.label, item.get())
                is CycleItem -> drawCycle(mouseX, mouseY, p.rect, item.label, item.value(), item.swatch())
            }
        }
    }

    /** The class panel's rows for the current class, grouped into sections. */
    private fun classItems(): List<Item> {
        val cfg = PeekConfig.get().forClass(classTab)
        val items = ArrayList<Item>()
        items.add(ToggleItem("Enable text guide", { cfg.enabled }, { cfg.enabled = !cfg.enabled }))
        items.add(HeaderItem("Show waypoints"))
        items.add(ToggleItem("Maxor", { cfg.showMaxor }, { cfg.showMaxor = !cfg.showMaxor }))
        items.add(ToggleItem("Storm", { cfg.showStorm }, { cfg.showStorm = !cfg.showStorm }))
        items.add(ToggleItem("Goldor", { cfg.showGoldor }, { cfg.showGoldor = !cfg.showGoldor }))
        items.add(ToggleItem("Necron", { cfg.showNecron }, { cfg.showNecron = !cfg.showNecron }))
        items.add(CycleItem("Waypoint color", { cfg.color.label() }, { cfg.color.argb() }, { cfg.color = cfg.color.next() }))

        // Per-class boss-room mechanics: each class gets a switch for every mechanic its own JSON uses
        // (any element nested under a "mechanics" group). De-duped in enum order for a stable list.
        val assign = ArrayList<Item>()
        val used = EnumSet.noneOf(DungeonMechanic::class.java)
        for (token in JSONData.mechanicTokens(classTab)) {
            DungeonMechanic.fromKey(token)?.let { used.add(it) }
        }
        for (mechanic in used) {
            assign.add(ToggleItem(mechanic.displayName(),
                { cfg.mechanicEnabled(mechanic) },
                { cfg.setMechanicEnabled(mechanic, !cfg.mechanicEnabled(mechanic)) }))
        }
        if (assign.isNotEmpty()) {
            items.add(HeaderItem("Assignment"))
            items.addAll(assign)
        }
        return items
    }

    /** Lays out [classItems] top-to-bottom — headers compact, controls a row tall. */
    private fun layoutClass(): List<Placed> {
        val b = panelBody()
        val x = b.x + 14
        val w = b.w - 28
        var y = b.y + 10
        val placed = ArrayList<Placed>()
        for (item in classItems()) {
            if (item is HeaderItem) {
                placed.add(Placed(item, Rect(x, y, w, HEADER_H)))
                y += HEADER_H
            } else {
                placed.add(Placed(item, Rect(x, y + 2, w, 20)))
                y += 24
            }
        }
        return placed
    }

    private fun toggleRow(mouseX: Int, mouseY: Int, i: Int, label: String, value: Boolean) {
        drawToggle(mouseX, mouseY, rowRect(i), label, value)
    }

    /** Right-aligned toggle aside, an editable "/pc <text>" field in the middle, the spot label on the left. */
    private fun calloutRow(mouseX: Int, mouseY: Int, i: Int, entry: Callouts.Entry, on: Boolean) {
        val row = rowRect(i)
        if (row.contains(mouseX, mouseY)) nrect(row.x - 6, row.y - 3, row.w + 12, row.h + 6, Theme.ROW_BG, 4)
        textMid(entry.label, row.x, row, Theme.TEXT)

        // Editable text field: shows the live buffer while focused, else the stored text.
        val field = calloutFieldRect(row)
        val editing = entry.label == editingCallout
        val hover = field.contains(mouseX, mouseY)
        nrect(field.x, field.y, field.w, field.h, if (editing || hover) Theme.ROW_BG_HOVER else Theme.ROW_BG, 4)
        val value = if (editing) editBuffer else (entry.text ?: "")
        textMid("/pc", field.x + 6, field, Theme.TEXT_MUTED)
        val textX = field.x + 6 + NVGRenderer.textWidth("/pc ", FONT)
        textMid(value, textX, field, if (editing) Theme.TEXT else Theme.TEXT_MUTED)
        if (editing) {
            val caretX = textX + NVGRenderer.textWidth(value, FONT) + 1
            nrect(caretX, field.y + 5, 1, field.h - 10, Theme.TEXT)
        }

        val c = toggleControlRect(row)
        nrect(c.x, c.y, c.w, c.h, if (on) Theme.ACCENT else Theme.TOGGLE_OFF, c.h / 2f)
        val knob = c.h - 4
        val kx = if (on) c.right - knob - 2 else c.x + 2
        ncircle(kx + knob / 2f, c.y + 2 + knob / 2f, knob / 2f, Theme.TOGGLE_KNOB)
    }

    /** The editable text-field rect within a callout `row`: between the label column and the toggle. */
    private fun calloutFieldRect(row: Rect): Rect {
        val toggle = toggleControlRect(row)
        val x = row.x + CALLOUT_LABEL_W
        val w = maxOf(24, toggle.x - 10 - x)
        return Rect(x, row.y, w, row.h)
    }

    private fun drawToggle(mouseX: Int, mouseY: Int, row: Rect, label: String, value: Boolean) {
        if (row.contains(mouseX, mouseY)) nrect(row.x - 6, row.y - 3, row.w + 12, row.h + 6, Theme.ROW_BG, 4)
        textMid(label, row.x, row, Theme.TEXT)

        val c = toggleControlRect(row)
        nrect(c.x, c.y, c.w, c.h, if (value) Theme.ACCENT else Theme.TOGGLE_OFF, c.h / 2f)
        val knob = c.h - 4
        val kx = if (value) c.right - knob - 2 else c.x + 2
        ncircle(kx + knob / 2f, c.y + 2 + knob / 2f, knob / 2f, Theme.TOGGLE_KNOB)
    }

    private fun drawCycle(mouseX: Int, mouseY: Int, row: Rect, label: String, value: String, swatch: Int) {
        if (row.contains(mouseX, mouseY)) nrect(row.x - 6, row.y - 3, row.w + 12, row.h + 6, Theme.ROW_BG, 4)
        textMid(label, row.x, row, Theme.TEXT)

        val c = cycleControlRect(row)
        val hover = c.contains(mouseX, mouseY)
        nrect(c.x, c.y, c.w, c.h, if (hover) Theme.ROW_BG_HOVER else Theme.ROW_BG, 4)
        var textX = (c.x + 8).toFloat()
        if (swatch != 0) {
            nrect(c.x + 6, c.y + (c.h - 8) / 2f, 8, 8, swatch, 2)
            textX = (c.x + 18).toFloat()
        }
        textMid(value, textX, c, Theme.TEXT)
    }

    /** A section header: a muted label with a divider line trailing to the right edge. */
    private fun drawHeader(row: Rect, label: String) {
        ntext(label, row.x, row.y + (row.h - FONT) / 2f, FONT, Theme.TEXT_MUTED)
        val lineX = row.x + NVGRenderer.textWidth(label, FONT) + 6
        nrect(lineX, row.y + row.h / 2f, row.right - lineX, 1, Theme.DIVIDER)
    }

    /** The Settings sliders, in display order, all controlling the path arrows. */
    private fun settingsSliders(): List<SettingSlider> {
        val c = PeekConfig.get()
        return listOf(
            SettingSlider("Arrow speed", 0f, 6.0f, { c.arrowSpeed }, { v -> c.arrowSpeed = v },
                { v -> String.format(Locale.ROOT, "%.1f/s", v) }),
            SettingSlider("Arrow size", 0.25f, 1.5f, { c.arrowSize }, { v -> c.arrowSize = v },
                { v -> String.format(Locale.ROOT, "%.2f", v) }),
            SettingSlider("Visibility", 0f, 1.0f, { c.arrowAlpha }, { v -> c.arrowAlpha = v },
                { v -> "${Math.round(v * 100)}%" }),
            SettingSlider("Thickness", 1.0f, 20.0f, { c.arrowThickness }, { v -> c.arrowThickness = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }),
            SettingSlider("Arrow spacing", 1.0f, 8.0f, { c.arrowSpacing }, { v -> c.arrowSpacing = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }),
        )
    }

    private fun sliderRow(mouseX: Int, mouseY: Int, i: Int, slider: SettingSlider) {
        val row = rowRect(i)
        if (row.contains(mouseX, mouseY)) nrect(row.x - 6, row.y - 3, row.w + 12, row.h + 6, Theme.ROW_BG, 4)
        textMid(slider.label, row.x, row, Theme.TEXT)

        val c = cycleControlRect(i)
        val trackX = c.x.toFloat()
        val trackW = (c.w - SLIDER_VAL_W).toFloat()
        val trackY = c.y + c.h / 2f
        val value = slider.getter()
        val frac = clamp01((value - slider.min) / (slider.max - slider.min))
        nrect(trackX, trackY - 1.5f, trackW, 3, Theme.TOGGLE_OFF, 1.5f)
        nrect(trackX, trackY - 1.5f, trackW * frac, 3, Theme.ACCENT, 1.5f)
        ncircle(trackX + trackW * frac, trackY, 4, Theme.TOGGLE_KNOB)
        textMid(slider.fmt(value), trackX + trackW + 6, c, Theme.TEXT)
    }

    /** The Settings slider whose track row is under the cursor, or -1. */
    private fun sliderAt(mx: Double, my: Double): Int {
        val sliders = settingsSliders()
        for (i in sliders.indices) {
            val c = cycleControlRect(i)
            val row = rowRect(i)
            if (mx >= c.x && mx <= c.right && my >= row.y - 3 && my <= row.bottom + 3) return i
        }
        return -1
    }

    /** Sets slider `i`'s bound value from the cursor x, snapped to a clean step. */
    private fun setSliderFromMouse(i: Int, mx: Double) {
        val slider = settingsSliders()[i]
        val c = cycleControlRect(i)
        val trackW = (c.w - SLIDER_VAL_W).toFloat()
        val frac = clamp01(((mx - c.x) / trackW).toFloat())
        var value = slider.min + frac * (slider.max - slider.min)
        // Finer steps for the smaller-range sliders (visibility 0..1, arrow size ≤1.5).
        val step = if (slider.max <= 1.0f) 0.01f else if (slider.max <= 2.0f) 0.05f else 0.1f
        value = Math.round(value / step) * step
        slider.setter(value)
    }

    private fun clamp01(v: Float): Float = maxOf(0f, minOf(1f, v))

    // --- input ------------------------------------------------------------

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val mx = event.x()
        val my = event.y()

        if (closeButton().contains(mx, my)) {
            onClose()
            return true
        }
        val categories = Category.entries
        for (i in categories.indices) {
            if (categoryRect(i).contains(mx, my)) {
                commitEdit()
                category = categories[i]
                return true
            }
        }
        if (category == Category.CLASSES) {
            for (i in CLASS_TABS.indices) {
                if (classTabRect(i).contains(mx, my)) {
                    classTab = CLASS_TABS[i]
                    return true
                }
            }
            if (handleSettingClick(mx, my)) return true
        } else if (category == Category.CALLOUTS && handleCalloutsClick(mx, my)) {
            return true
        } else if (category == Category.SETTINGS) {
            val i = sliderAt(mx, my)
            if (i >= 0) {
                draggingSlider = i
                setSliderFromMouse(i, mx)
                return true
            }
            // Click the DB block color row to cycle to the next color.
            if (rowRect(settingsSliders().size).contains(mx, my)) {
                val cfg = PeekConfig.get()
                cfg.dbBlockColor = cfg.dbBlockColor.next()
                cfg.save()
                return true
            }
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        if (draggingSlider >= 0) {
            setSliderFromMouse(draggingSlider, event.x())
            return true
        }
        return super.mouseDragged(event, dragX, dragY)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (draggingSlider >= 0) {
            draggingSlider = -1
            PeekConfig.get().save()
            return true
        }
        return super.mouseReleased(event)
    }

    private fun handleSettingClick(mx: Double, my: Double): Boolean {
        for (p in layoutClass()) {
            if (!p.rect.contains(mx, my)) continue
            when (val item = p.item) {
                is ToggleItem -> item.action()
                is CycleItem -> item.action()
                else -> return false // header — not interactive
            }
            PeekConfig.get().save()
            return true
        }
        return false
    }

    private fun handleCalloutsClick(mx: Double, my: Double): Boolean {
        val cc = PeekConfig.get().callouts
        if (rowRect(0).contains(mx, my)) {
            commitEdit()
            cc.enabled = !cc.enabled // master toggle
            PeekConfig.get().save()
            return true
        }
        val entries = Callouts.entries()
        for (i in entries.indices) {
            val row = rowRect(i + 1)
            if (!row.contains(mx, my)) continue
            val e = entries[i]
            if (calloutFieldRect(row).contains(mx, my)) {
                if (e.label != editingCallout) {
                    commitEdit() // focus this field for editing
                    editingCallout = e.label
                    editBuffer = e.text ?: ""
                }
                return true
            }
            commitEdit()
            if (toggleControlRect(row).contains(mx, my)) {
                cc.toggle(e.label)
                PeekConfig.get().save()
            }
            return true
        }
        commitEdit() // clicked empty space in the panel — finish any edit
        return false
    }

    /** Saves the in-progress callout text edit (if any) to config and clears the focus. */
    private fun commitEdit() {
        val editing = editingCallout ?: return
        PeekConfig.get().callouts.setText(editing, editBuffer)
        PeekConfig.get().save()
        editingCallout = null
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (editingCallout != null) {
            val key = event.key()
            when {
                key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER -> commitEdit()
                key == GLFW.GLFW_KEY_ESCAPE -> editingCallout = null // cancel, discarding the buffer
                key == GLFW.GLFW_KEY_BACKSPACE && editBuffer.isNotEmpty() ->
                    editBuffer = editBuffer.substring(0, editBuffer.length - 1)
            }
            return true // swallow keys while editing so they don't close the screen or act as shortcuts
        }
        return super.keyPressed(event)
    }

    override fun charTyped(event: CharacterEvent): Boolean {
        if (editingCallout != null) {
            if (event.isAllowedChatCharacter) editBuffer += event.codepointAsString()
            return true
        }
        return super.charTyped(event)
    }

    override fun onClose() {
        commitEdit()
        PeekConfig.get().save()
        super.onClose()
    }

    companion object {
        /** Width reserved at the right of a slider control for its value text. */
        private const val SLIDER_VAL_W = 30

        /** Height of a section header in the class panel. */
        private const val HEADER_H = 16

        private val CLASS_TABS = arrayOf(
            DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER, DungeonClass.MAGE, DungeonClass.TANK,
        )

        private const val PANEL_W = 380
        private const val PANEL_H = 286
        private const val TITLE_H = 20
        private const val SIDEBAR_W = 104
        private const val TOPBAR_H = 24
        private const val ROW_H = 26
        private const val FONT = 9f

        /** Width of the label column in a Callouts row, before the editable text field. */
        private const val CALLOUT_LABEL_W = 110
    }
}
