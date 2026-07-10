package org.peekaddons.skyblock.client.gui.dashboard

import org.lwjgl.glfw.GLFW
import org.peekaddons.skyblock.client.callout.Callouts
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.gui.render.NVGRenderer
import java.util.Locale

/**
 * The dashboard's host-independent core: item model, layout, NanoVG drawing, and input handling, all in
 * GUI-scaled coordinates. It touches no Minecraft classes, so it can run without the game booted —
 * [DashboardScreen] hosts it in-game (Minecraft events + the PIP pipeline), and the `dashboardPreview`
 * Gradle task hosts it in a bare GLFW window for design iteration.
 *
 * Every category's body goes through the same pipeline: build a list of [Item]s, lay them out into [Placed]
 * rows ([rebuild] — cached until navigation or an edit changes them, not rebuilt per frame), then draw AND
 * hit-test against that one model, so rendering and clicking can never disagree on geometry.
 *
 * `requestClose` is invoked when the user clicks the titlebar close button; the host decides what closing
 * means (the game pops the screen, the previewer exits) and must call [onClosed] when it does.
 */
class DashboardView(private val requestClose: () -> Unit) {

    private enum class Category(val label: String) {
        CLASSES("Classes"), CALLOUTS("Callouts"), SETTINGS("Settings"), ABOUT("About")
    }

    // --- item model (shared by draw + click across all categories) ---------

    private sealed interface Item
    private class HeaderItem(val label: String) : Item
    private class NoteItem(val label: String) : Item
    private class ToggleItem(val label: String, val get: () -> Boolean, val action: () -> Unit) : Item
    private class CycleItem(val label: String, val value: () -> String, val swatch: () -> Int, val action: () -> Unit) : Item
    private class SliderItem(
        val label: String, val min: Float, val max: Float,
        val get: () -> Float, val set: (Float) -> Unit, val fmt: (Float) -> String,
    ) : Item
    private class CalloutItem(val entry: Callouts.Entry) : Item
    private class Placed(val item: Item, val rect: Rect)

    private var category = Category.CLASSES
    private var classTab = DungeonClass.ARCHER

    /** The current panel's laid-out rows. Rebuilt on navigation and after edits, not per frame. */
    private var placed: List<Placed> = emptyList()

    /** The slider row currently being dragged, or `null`. */
    private var draggingSlider: Placed? = null

    /** Spot label of the callout whose text field is being edited, or `null`; [editBuffer] holds the live text. */
    private var editingCallout: String? = null
    private var editBuffer = ""

    private var width = 0
    private var height = 0
    private var left = 0
    private var top = 0

    /** Sets the GUI-scaled canvas size and recenters + re-lays-out the window. Call on host (re)size. */
    fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
        left = (width - Theme.PANEL_W) / 2
        top = (height - Theme.PANEL_H) / 2
        rebuild()
    }

    /** Re-lays-out at the current size — call after an external [Theme]/data reload. */
    fun refresh() = resize(width, height)

    // --- item model construction --------------------------------------------

    /** Recomputes the current category's items + layout (called on navigation and after edits). */
    private fun rebuild() {
        val items = when (category) {
            Category.CLASSES -> classItems()
            Category.CALLOUTS -> calloutItems()
            Category.SETTINGS -> settingsItems()
            Category.ABOUT -> emptyList()
        }
        placed = layout(items)
    }

    /** The class panel's rows for the current class, grouped into sections. */
    private fun classItems(): List<Item> {
        val cfg = PeekConfig.get().forClass(classTab)
        val items = ArrayList<Item>()
        items.add(ToggleItem("Enable text guide", { cfg.enabled }, { cfg.enabled = !cfg.enabled }))
        items.add(HeaderItem("Show waypoints"))
        for ((phase, label) in BOSS_TOGGLES) {
            items.add(ToggleItem(label,
                { cfg.phaseVisible(phase) },
                { cfg.setPhaseVisible(phase, !cfg.phaseVisible(phase)) }))
        }
        items.add(CycleItem("Waypoint color", { cfg.color.label() }, { cfg.color.argb() }, { cfg.color = cfg.color.next() }))

        // Per-class boss-room mechanics: each class gets a switch for every mechanic its own JSON uses
        // (any element nested under a "mechanics" group), in enum order for a stable list.
        val mechanics = RouteData.mechanics(classTab)
        if (mechanics.isNotEmpty()) {
            items.add(HeaderItem("Assignment"))
            for (mechanic in mechanics) {
                items.add(ToggleItem(mechanic.displayName(),
                    { cfg.mechanicEnabled(mechanic) },
                    { cfg.setMechanicEnabled(mechanic, !cfg.mechanicEnabled(mechanic)) }))
            }
        }
        return items
    }

    private fun calloutItems(): List<Item> {
        val cc = PeekConfig.get().callouts
        val items = ArrayList<Item>()
        items.add(ToggleItem("Enable party callouts", { cc.enabled }, { cc.enabled = !cc.enabled }))
        val entries = Callouts.entries()
        if (entries.isEmpty()) {
            items.add(NoteItem("No callouts configured (add \"partyChat\" to a spot's trigger)"))
        } else {
            for (entry in entries) items.add(CalloutItem(entry))
        }
        return items
    }

    /** The Settings rows: the path-arrow sliders plus the db-block color cycle. */
    private fun settingsItems(): List<Item> {
        val c = PeekConfig.get()
        return listOf(
            SliderItem("Arrow speed", 0f, 6.0f, { c.arrowSpeed }, { v -> c.arrowSpeed = v },
                { v -> String.format(Locale.ROOT, "%.1f/s", v) }),
            SliderItem("Arrow size", 0.25f, 1.5f, { c.arrowSize }, { v -> c.arrowSize = v },
                { v -> String.format(Locale.ROOT, "%.2f", v) }),
            SliderItem("Visibility", 0f, 1.0f, { c.arrowAlpha }, { v -> c.arrowAlpha = v },
                { v -> "${Math.round(v * 100)}%" }),
            SliderItem("Thickness", 1.0f, 20.0f, { c.arrowThickness }, { v -> c.arrowThickness = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }),
            SliderItem("Arrow spacing", 1.0f, 8.0f, { c.arrowSpacing }, { v -> c.arrowSpacing = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }),
            // The Dungeon Breaker block highlight color, cycled like the per-class waypoint color.
            CycleItem("DB block color", { c.dbBlockColor.label() }, { c.dbBlockColor.argb() },
                { c.dbBlockColor = c.dbBlockColor.next() }),
        )
    }

    /** Lays out items top-to-bottom — headers compact, controls a row tall, tree children inset. */
    private fun layout(items: List<Item>): List<Placed> {
        val b = panelBody()
        val x = b.x + 14
        val w = b.w - 28
        var y = b.y + 10
        val out = ArrayList<Placed>(items.size)
        for (item in items) {
            if (item is HeaderItem) {
                out.add(Placed(item, Rect(x, y, w, Theme.HEADER_H)))
                y += Theme.HEADER_H
            } else {
                val indent = if (isTreeChild(item)) Theme.TREE_INDENT else 0
                out.add(Placed(item, Rect(x + indent, y + 2, w - indent, 20)))
                y += Theme.ROW_STEP
            }
        }
        return out
    }

    /** Rows drawn as children of the row above them, inset with a tree guide (the per-spot callouts). */
    private fun isTreeChild(item: Item): Boolean = item is CalloutItem || item is NoteItem

    // --- region helpers (GUI-scaled coords; shared by render + click) ------

    private fun titleBar() = Rect(left, top, Theme.PANEL_W, Theme.TITLE_H)
    private fun closeButton() = Rect(left + Theme.PANEL_W - 18, top + (Theme.TITLE_H - 12) / 2, 12, 12)
    private fun sidebar() = Rect(left, top + Theme.TITLE_H, Theme.SIDEBAR_W, Theme.PANEL_H - Theme.TITLE_H)
    private fun panel() = Rect(left + Theme.SIDEBAR_W, top + Theme.TITLE_H, Theme.PANEL_W - Theme.SIDEBAR_W, Theme.PANEL_H - Theme.TITLE_H)
    private fun panelTopbar(): Rect { val p = panel(); return Rect(p.x, p.y, p.w, Theme.TOPBAR_H) }
    private fun panelBody(): Rect { val p = panel(); return Rect(p.x, p.y + Theme.TOPBAR_H, p.w, p.h - Theme.TOPBAR_H) }

    private fun categoryRect(i: Int): Rect { val s = sidebar(); return Rect(s.x + 8, s.y + 10 + i * 26, s.w - 16, 22) }

    private fun classTabRect(i: Int): Rect {
        val t = panelTopbar()
        val tabW = t.w / CLASS_TABS.size
        return Rect(t.x + i * tabW, t.y, tabW, t.h)
    }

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

    /** The editable text-field rect within a callout `row`: between the label column and the toggle. */
    private fun calloutFieldRect(row: Rect): Rect {
        val toggle = toggleControlRect(row)
        val x = row.x + Theme.CALLOUT_LABEL_W
        val w = maxOf(24, toggle.x - 10 - x)
        return Rect(x, row.y, w, row.h)
    }

    // --- NanoVG call wrappers (absorb Int→Float; Kotlin has no implicit widening) ---

    private fun nrect(x: Number, y: Number, w: Number, h: Number, argb: Int) =
        NVGRenderer.rect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), argb)

    private fun nrect(x: Number, y: Number, w: Number, h: Number, argb: Int, radius: Number) =
        NVGRenderer.rect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), argb, radius.toFloat())

    private fun ntext(s: String, x: Number, y: Number, size: Float, argb: Int) =
        NVGRenderer.text(s, x.toFloat(), y.toFloat(), size, argb)

    private fun ncircle(x: Number, y: Number, radius: Number, argb: Int) =
        NVGRenderer.circle(x.toFloat(), y.toFloat(), radius.toFloat(), argb)

    // --- rendering (NanoVG; call between beginFrame/endFrame, GUI-scaled) ---

    fun draw(mouseX: Int, mouseY: Int) {
        nrect(0, 0, width, height, Theme.SCREEN_DIM)
        nrect(left, top, Theme.PANEL_W, Theme.PANEL_H, Theme.WINDOW_BG, 6)
        drawTitleBar(mouseX, mouseY)
        drawSidebar(mouseX, mouseY)

        val p = panel()
        nrect(p.x, p.y, p.w, p.h, Theme.PANEL_BG, 5)
        drawTopbar(mouseX, mouseY)
        drawBody(mouseX, mouseY)
    }

    private fun textMid(s: String, x: Number, within: Rect, color: Int) {
        ntext(s, x, within.y + (within.h - Theme.FONT) / 2f, Theme.FONT, color)
    }

    private fun drawTitleBar(mouseX: Int, mouseY: Int) {
        val bar = titleBar()
        nrect(bar.x, bar.y, bar.w, bar.h, Theme.TITLE_BAR_BG, 6)
        ntext("PeekAddons", left + 10, top + 6, Theme.FONT, Theme.TEXT)
        val subX = left + 10 + NVGRenderer.textWidth("PeekAddons ", Theme.FONT) + 6
        ntext("F7 Dungeon Guide", subX, top + 6, Theme.FONT, Theme.TEXT_MUTED)

        val close = closeButton()
        val hover = close.contains(mouseX, mouseY)
        ntext("x", close.x + 3, close.y + 2, Theme.FONT + 1, if (hover) Theme.CLOSE_HOVER else Theme.TEXT_MUTED)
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
            val textX = tab.x + (tab.w - NVGRenderer.textWidth(label, Theme.FONT)) / 2f
            textMid(label, textX, tab, if (selected) Theme.TEXT else Theme.TEXT_MUTED)
            if (selected) {
                nrect(textX, tab.bottom - 3, NVGRenderer.textWidth(label, Theme.FONT), 1, Theme.ACCENT)
            }
        }
    }

    private fun drawBody(mouseX: Int, mouseY: Int) {
        if (category == Category.ABOUT) {
            val msg = category.label + " — coming soon"
            val b = panelBody()
            val x = b.x + (b.w - NVGRenderer.textWidth(msg, Theme.FONT)) / 2f
            ntext(msg, x, b.y + b.h / 2f - 4, Theme.FONT, Theme.TEXT_MUTED)
            return
        }
        if (category == Category.CLASSES) drawClassWatermark()
        drawTreeGuides() // under the rows, so hover/control fills paint over the line ends
        for (p in placed) {
            when (val item = p.item) {
                is HeaderItem -> drawHeader(p.rect, item.label)
                is NoteItem -> textMid(item.label, p.rect.x, p.rect, Theme.TEXT_MUTED)
                is ToggleItem -> drawToggle(mouseX, mouseY, p.rect, item.label, item.get())
                is CycleItem -> drawCycle(mouseX, mouseY, p.rect, item.label, item.value(), item.swatch())
                is SliderItem -> drawSlider(mouseX, mouseY, p.rect, item)
                is CalloutItem -> drawCallout(mouseX, mouseY, p.rect, item.entry)
            }
        }
    }

    /**
     * Draws the parent→children tree guides: for every run of tree-child rows, a vertical trunk drops from
     * the row above (the parent, e.g. "Enable party callouts") and a short branch reaches each child row,
     * ending in the gutter the children were inset by.
     */
    private fun drawTreeGuides() {
        var i = 0
        while (i < placed.size) {
            if (!isTreeChild(placed[i].item)) {
                i++
                continue
            }
            var end = i // exclusive end of this run of children
            while (end < placed.size && isTreeChild(placed[end].item)) end++
            if (i > 0) {
                val parent = placed[i - 1].rect
                val trunkX = parent.x + 4
                val lastMidY = placed[end - 1].rect.let { it.y + it.h / 2f }
                nrect(trunkX, parent.bottom + 1, 1, lastMidY - (parent.bottom + 1), Theme.TREE_LINE)
                for (k in i until end) {
                    val row = placed[k].rect
                    nrect(trunkX, row.y + row.h / 2f, row.x - 6 - trunkX, 1, Theme.TREE_LINE)
                }
            }
            i = end
        }
    }

    /** The current class's name, all caps, as faint background text in the panel body's bottom-right. */
    private fun drawClassWatermark() {
        val b = panelBody()
        val name = classTab.displayName().uppercase(Locale.ROOT)
        val size = Theme.WATERMARK_SIZE
        val w = NVGRenderer.textWidth(name, size)
        ntext(name, b.right - w - 8, b.bottom - size - 6, size, Theme.WATERMARK)
    }

    private fun drawRowHover(mouseX: Int, mouseY: Int, row: Rect) {
        if (row.contains(mouseX, mouseY)) nrect(row.x - 6, row.y - 3, row.w + 12, row.h + 6, Theme.ROW_BG, 4)
    }

    /** The shared pill-and-knob switch, drawn into `rect`. */
    private fun drawToggleControl(rect: Rect, on: Boolean) {
        nrect(rect.x, rect.y, rect.w, rect.h, if (on) Theme.ACCENT else Theme.TOGGLE_OFF, rect.h / 2f)
        val knob = rect.h - 4
        val kx = if (on) rect.right - knob - 2 else rect.x + 2
        ncircle(kx + knob / 2f, rect.y + 2 + knob / 2f, knob / 2f, Theme.TOGGLE_KNOB)
    }

    private fun drawToggle(mouseX: Int, mouseY: Int, row: Rect, label: String, value: Boolean) {
        drawRowHover(mouseX, mouseY, row)
        textMid(label, row.x, row, Theme.TEXT)
        drawToggleControl(toggleControlRect(row), value)
    }

    /** Right-aligned toggle aside, an editable "/pc <text>" field in the middle, the spot label on the left. */
    private fun drawCallout(mouseX: Int, mouseY: Int, row: Rect, entry: Callouts.Entry) {
        drawRowHover(mouseX, mouseY, row)
        textMid(entry.label, row.x, row, Theme.TEXT)

        // Editable text field: shows the live buffer while focused, else the stored text.
        val field = calloutFieldRect(row)
        val editing = entry.label == editingCallout
        val hover = field.contains(mouseX, mouseY)
        nrect(field.x, field.y, field.w, field.h, if (editing || hover) Theme.ROW_BG_HOVER else Theme.ROW_BG, 4)
        val value = if (editing) editBuffer else (entry.text ?: "")
        textMid("/pc", field.x + 6, field, Theme.TEXT_MUTED)
        val textX = field.x + 6 + NVGRenderer.textWidth("/pc ", Theme.FONT)
        textMid(value, textX, field, if (editing) Theme.TEXT else Theme.TEXT_MUTED)
        if (editing) {
            val caretX = textX + NVGRenderer.textWidth(value, Theme.FONT) + 1
            nrect(caretX, field.y + 5, 1, field.h - 10, Theme.TEXT)
        }

        val on = !PeekConfig.get().callouts.disabled.contains(entry.label)
        drawToggleControl(toggleControlRect(row), on)
    }

    private fun drawCycle(mouseX: Int, mouseY: Int, row: Rect, label: String, value: String, swatch: Int) {
        drawRowHover(mouseX, mouseY, row)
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

    private fun drawSlider(mouseX: Int, mouseY: Int, row: Rect, slider: SliderItem) {
        drawRowHover(mouseX, mouseY, row)
        textMid(slider.label, row.x, row, Theme.TEXT)

        val c = cycleControlRect(row)
        val trackX = c.x.toFloat()
        val trackW = (c.w - SLIDER_VAL_W).toFloat()
        val trackY = c.y + c.h / 2f
        val value = slider.get()
        val frac = clamp01((value - slider.min) / (slider.max - slider.min))
        nrect(trackX, trackY - 1.5f, trackW, 3, Theme.TOGGLE_OFF, 1.5f)
        nrect(trackX, trackY - 1.5f, trackW * frac, 3, Theme.ACCENT, 1.5f)
        ncircle(trackX + trackW * frac, trackY, 4, Theme.TOGGLE_KNOB)
        textMid(slider.fmt(value), trackX + trackW + 6, c, Theme.TEXT)
    }

    /** A section header: a muted label with a divider line trailing to the right edge. */
    private fun drawHeader(row: Rect, label: String) {
        ntext(label, row.x, row.y + (row.h - Theme.FONT) / 2f, Theme.FONT, Theme.TEXT_MUTED)
        val lineX = row.x + NVGRenderer.textWidth(label, Theme.FONT) + 6
        nrect(lineX, row.y + row.h / 2f, row.right - lineX, 1, Theme.DIVIDER)
    }

    // --- input (returns whether the event was consumed) ---------------------

    fun mouseClicked(mx: Double, my: Double): Boolean {
        if (closeButton().contains(mx, my)) {
            requestClose()
            return true
        }
        val categories = Category.entries
        for (i in categories.indices) {
            if (categoryRect(i).contains(mx, my)) {
                commitEdit()
                category = categories[i]
                rebuild()
                return true
            }
        }
        if (category == Category.CLASSES) {
            for (i in CLASS_TABS.indices) {
                if (classTabRect(i).contains(mx, my)) {
                    classTab = CLASS_TABS[i]
                    rebuild()
                    return true
                }
            }
        }
        if (clickRow(mx, my)) return true
        commitEdit() // clicked empty space — finish any in-progress callout edit
        return false
    }

    /** Dispatches a click to the row under the cursor; every category goes through the same [placed] model. */
    private fun clickRow(mx: Double, my: Double): Boolean {
        for (p in placed) {
            if (!p.rect.contains(mx, my)) continue
            when (val item = p.item) {
                is ToggleItem -> {
                    commitEdit()
                    item.action()
                    PeekConfig.get().save()
                }
                is CycleItem -> {
                    commitEdit()
                    item.action()
                    PeekConfig.get().save()
                }
                is SliderItem -> {
                    val c = cycleControlRect(p.rect)
                    if (mx < c.x || mx > c.right) return false // the label side isn't draggable
                    draggingSlider = p
                    setSliderFromMouse(p, mx)
                }
                is CalloutItem -> clickCallout(p.rect, item.entry, mx, my)
                else -> return false // header/note — not interactive
            }
            return true
        }
        return false
    }

    private fun clickCallout(row: Rect, entry: Callouts.Entry, mx: Double, my: Double) {
        if (calloutFieldRect(row).contains(mx, my)) {
            if (entry.label != editingCallout) {
                commitEdit() // focus this field for editing
                editingCallout = entry.label
                editBuffer = entry.text ?: ""
            }
            return
        }
        commitEdit()
        if (toggleControlRect(row).contains(mx, my)) {
            PeekConfig.get().callouts.toggle(entry.label)
            PeekConfig.get().save()
        }
    }

    fun mouseDragged(mx: Double): Boolean {
        val slider = draggingSlider ?: return false
        setSliderFromMouse(slider, mx)
        return true
    }

    fun mouseReleased(): Boolean {
        if (draggingSlider == null) return false
        draggingSlider = null
        PeekConfig.get().save()
        return true
    }

    /** Sets a slider row's bound value from the cursor x, snapped to a clean step. */
    private fun setSliderFromMouse(placed: Placed, mx: Double) {
        val slider = placed.item as? SliderItem ?: return
        val c = cycleControlRect(placed.rect)
        val trackW = (c.w - SLIDER_VAL_W).toFloat()
        val frac = clamp01(((mx - c.x) / trackW).toFloat())
        var value = slider.min + frac * (slider.max - slider.min)
        // Finer steps for the smaller-range sliders (visibility 0..1, arrow size ≤1.5).
        val step = if (slider.max <= 1.0f) 0.01f else if (slider.max <= 2.0f) 0.05f else 0.1f
        value = Math.round(value / step) * step
        slider.set(value)
    }

    private fun clamp01(v: Float): Float = maxOf(0f, minOf(1f, v))

    /** Saves the in-progress callout text edit (if any) to config and clears the focus. */
    private fun commitEdit() {
        val editing = editingCallout ?: return
        PeekConfig.get().callouts.setText(editing, editBuffer)
        PeekConfig.get().save()
        editingCallout = null
        rebuild() // the cached callout rows carry the effective text — refresh them
    }

    /** Handles a key by GLFW keycode. While a callout is being edited, all keys are swallowed. */
    fun keyPressed(key: Int): Boolean {
        if (editingCallout == null) return false
        when {
            key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER -> commitEdit()
            key == GLFW.GLFW_KEY_ESCAPE -> editingCallout = null // cancel, discarding the buffer
            key == GLFW.GLFW_KEY_BACKSPACE && editBuffer.isNotEmpty() ->
                editBuffer = editBuffer.substring(0, editBuffer.length - 1)
        }
        return true // swallow keys while editing so they don't close the screen or act as shortcuts
    }

    /** Appends typed text to the callout edit buffer (chat-safe characters only). */
    fun typeChar(text: String): Boolean {
        if (editingCallout == null) return false
        for (c in text) {
            if (isAllowedChatCharacter(c)) editBuffer += c
        }
        return true
    }

    /** Call when the host closes: commits any in-progress edit and saves the config. */
    fun onClosed() {
        commitEdit()
        PeekConfig.get().save()
    }

    companion object {
        /** Width reserved at the right of a slider control for its value text. */
        private const val SLIDER_VAL_W = 30

        private val CLASS_TABS = arrayOf(
            DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER, DungeonClass.MAGE, DungeonClass.TANK,
        )

        /** The per-boss visibility toggles, in fight order. */
        private val BOSS_TOGGLES = listOf(
            DungeonPhase.BOSS_MAXOR to "Maxor",
            DungeonPhase.BOSS_STORM to "Storm",
            DungeonPhase.BOSS_GOLDOR to "Goldor",
            DungeonPhase.BOSS_NECRON to "Necron",
        )

        /** Mirrors Minecraft's chat-character filter (no §, no control chars) without referencing MC. */
        private fun isAllowedChatCharacter(c: Char): Boolean = c != '§' && c >= ' ' && c != '\u007F'
    }
}
