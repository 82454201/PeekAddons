package org.peekaddons.skyblock.client.gui.dashboard

import org.lwjgl.glfw.GLFW
import org.peekaddons.skyblock.client.callout.Callouts
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.config.Presets
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.data.RouteData.GoldorObjective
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
        CLASSES("Classes"), CALLOUTS("Callouts"), GOLDOR("Goldor"), PRESETS("Presets"), SETTINGS("Settings"), ABOUT("About")
    }

    // --- item model (shared by draw + click across all categories) ---------

    private sealed interface Item
    private class HeaderItem(val label: String) : Item
    private class NoteItem(val label: String) : Item
    private class ToggleItem(val label: String, val get: () -> Boolean, val action: () -> Unit,
                             val child: Boolean = false) : Item
    private class CycleItem(val label: String, val value: () -> String, val swatch: () -> Int, val action: () -> Unit,
                            val child: Boolean = false) : Item
    private class SliderItem(
        val label: String, val min: Float, val max: Float,
        val get: () -> Float, val set: (Float) -> Unit, val fmt: (Float) -> String,
        val child: Boolean = false,
    ) : Item
    private class CalloutItem(val entry: Callouts.Entry) : Item
    private class PresetItem(val preset: Presets.Preset) : Item
    private class Placed(val item: Item, val rect: Rect)

    private var category = Category.CLASSES
    private var classTab = DungeonClass.ARCHER

    /** The current panel's laid-out rows. Rebuilt on navigation and after edits, not per frame. */
    private var placed: List<Placed> = emptyList()

    /** How far the panel body is scrolled down, in GUI px (0 = top). Reset on navigation. */
    private var scroll = 0

    /** How far [scroll] can go — content height beyond the body cutoff, 0 when everything fits. */
    private var maxScroll = 0

    /** The slider row currently being dragged, or `null`. */
    private var draggingSlider: Placed? = null

    /** `partychat.json` key of the callout whose text field is being edited, or `null`; [editBuffer] holds the live text. */
    private var editingCallout: String? = null
    private var editBuffer = ""

    /** File name of the preset applied most recently this session — its button reads "Applied". */
    private var appliedPreset: String? = null

    /** Whether the Goldor panel is in edit mode: squares cycle class on click, Save writes goldor.json. */
    private var goldorEditing = false

    /** Class reassignments picked in Goldor edit mode but not yet saved, keyed by overview objective. */
    private val goldorPending = HashMap<GoldorObjective, DungeonClass>()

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

    /** Recomputes the current category's items + layout (called on navigation, scroll, and after edits). */
    private fun rebuild() {
        goldorModel = null // panel geometry may have changed (resize); the data check re-caches otherwise
        val items = when (category) {
            Category.CLASSES -> classItems()
            Category.CALLOUTS -> calloutItems()
            Category.GOLDOR -> emptyList() // custom-drawn (the progression line), no item rows
            Category.PRESETS -> presetItems()
            Category.SETTINGS -> settingsItems()
            Category.ABOUT -> emptyList()
        }
        placed = layout(items)
        // Clamp the scroll to the content: rows past the cutoff (right above the watermark) can scroll up.
        val contentBottom = (placed.lastOrNull()?.rect?.bottom ?: 0) + scroll
        maxScroll = maxOf(0, contentBottom + 8 - bodyCutoff())
        if (scroll > maxScroll) {
            scroll = maxScroll
            placed = layout(items)
        }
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

        // Per-class routes: a switch for every roster route, in filename order — any class may try any route.
        val routes = RouteData.routes()
        val failures = JSONDataLoader.routeParseFailures()
        if (routes.isNotEmpty() || failures.isNotEmpty()) {
            items.add(HeaderItem("Routes"))
            for (route in routes) {
                items.add(ToggleItem(route.displayName,
                    { cfg.routeEnabled(route.id) },
                    { cfg.setRouteEnabled(route.id, !cfg.routeEnabled(route.id)) }))
            }
            // A malformed route file is skipped by the loader; say so here instead of only in the log.
            for (name in failures) {
                items.add(NoteItem("$name failed to parse — route skipped (see log)"))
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
            items.add(NoteItem("No callouts configured (add entries to partychat.json)"))
        } else {
            for (entry in entries) items.add(CalloutItem(entry))
        }
        return items
    }

    /** The Presets rows: one row per preset file in the presets folder, or a hint while it's empty. */
    private fun presetItems(): List<Item> {
        val presets = Presets.list()
        if (presets.isEmpty()) {
            return listOf(
                NoteItem("No presets installed"),
                NoteItem("Drop preset files into config/peekaddons/presets"),
            )
        }
        return presets.map { PresetItem(it) }
    }

    /**
     * The Settings rows, grouped into trees: Path (arrow sliders), Death Barrier (its two outputs),
     * Dungeon Breaker Blocks (glow/thickness/color), Spots (glow/thickness) and Tracer
     * (thickness/opacity). Every tree's title row IS its master toggle.
     */
    private fun settingsItems(): List<Item> {
        val c = PeekConfig.get()
        val db = c.deathBarrier
        return listOf(
            ToggleItem("Path", { c.pathsEnabled }, { c.pathsEnabled = !c.pathsEnabled }),
            SliderItem("Arrow speed", 0f, 6.0f, { c.arrowSpeed }, { v -> c.arrowSpeed = v },
                { v -> String.format(Locale.ROOT, "%.1f/s", v) }, child = true),
            SliderItem("Arrow size", 0.25f, 1.5f, { c.arrowSize }, { v -> c.arrowSize = v },
                { v -> String.format(Locale.ROOT, "%.2f", v) }, child = true),
            SliderItem("Visibility", 0f, 1.0f, { c.arrowAlpha }, { v -> c.arrowAlpha = v },
                { v -> "${Math.round(v * 100)}%" }, child = true),
            SliderItem("Thickness", 1.0f, 20.0f, { c.arrowThickness }, { v -> c.arrowThickness = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }, child = true),
            SliderItem("Arrow spacing", 1.0f, 8.0f, { c.arrowSpacing }, { v -> c.arrowSpacing = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }, child = true),
            ToggleItem("Death Barrier", { db.enabled }, { db.enabled = !db.enabled }),
            ToggleItem("Screen effect", { db.vignette }, { db.vignette = !db.vignette }, child = true),
            ToggleItem("Warning widget", { db.widget }, { db.widget = !db.widget }, child = true),
            ToggleItem("Dungeon Breaker Blocks", { c.dbBlocksEnabled }, { c.dbBlocksEnabled = !c.dbBlocksEnabled }),
            SliderItem("Glow", 0f, 1.0f, { c.dbBlockGlow }, { v -> c.dbBlockGlow = v },
                { v -> "${Math.round(v * 100)}%" }, child = true),
            SliderItem("Thickness", 0.5f, 8.0f, { c.dbBlockThickness }, { v -> c.dbBlockThickness = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }, child = true),
            // The highlight color, cycled like the per-class waypoint color.
            CycleItem("Block color", { c.dbBlockColor.label() }, { c.dbBlockColor.argb() },
                { c.dbBlockColor = c.dbBlockColor.next() }, child = true),
            ToggleItem("Spots", { c.spotsEnabled }, { c.spotsEnabled = !c.spotsEnabled }),
            SliderItem("Glow", 0f, 1.0f, { c.spotGlow }, { v -> c.spotGlow = v },
                { v -> "${Math.round(v * 100)}%" }, child = true),
            SliderItem("Thickness", 0.5f, 8.0f, { c.spotThickness }, { v -> c.spotThickness = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }, child = true),
            ToggleItem("Tracer", { c.tracersEnabled }, { c.tracersEnabled = !c.tracersEnabled }),
            SliderItem("Thickness", 0.5f, 8.0f, { c.tracerThickness }, { v -> c.tracerThickness = v },
                { v -> String.format(Locale.ROOT, "%.1f", v) }, child = true),
            SliderItem("Opacity", 0f, 1.0f, { c.tracerAlpha }, { v -> c.tracerAlpha = v },
                { v -> "${Math.round(v * 100)}%" }, child = true),
        )
    }

    /** Lays out items top-to-bottom — headers compact, controls a row tall, tree children inset. */
    private fun layout(items: List<Item>): List<Placed> {
        val b = panelBody()
        val x = b.x + 14
        val w = b.w - 28
        var y = b.y + 10 - scroll
        val out = ArrayList<Placed>(items.size)
        for (item in items) {
            if (item is HeaderItem) {
                y += Theme.HEADER_GAP // breathing room above and below the bar
                out.add(Placed(item, Rect(x, y, w, Theme.HEADER_H)))
                y += Theme.HEADER_H + Theme.HEADER_GAP
            } else {
                val indent = if (isTreeChild(item)) Theme.TREE_INDENT else 0
                out.add(Placed(item, Rect(x + indent, y + 2, w - indent, 20)))
                y += Theme.ROW_STEP
            }
        }
        return out
    }

    /**
     * Rows drawn as children of the row above them, inset with a tree guide: the per-spot callouts, plus
     * any toggle/slider row flagged `child` (the Settings trees, whose parent row carries the master toggle).
     */
    private fun isTreeChild(item: Item): Boolean = when (item) {
        is CalloutItem, is NoteItem -> true
        is ToggleItem -> item.child
        is SliderItem -> item.child
        is CycleItem -> item.child
        else -> false
    }

    /** Whether the row at `i` heads a tree: a control row (not a header) whose next row is its first child. */
    private fun isTreeTitle(i: Int): Boolean =
        !isTreeChild(placed[i].item) && placed[i].item !is HeaderItem &&
            i + 1 < placed.size && isTreeChild(placed[i + 1].item)

    // --- region helpers (GUI-scaled coords; shared by render + click) ------

    private fun titleBar() = Rect(left, top, Theme.PANEL_W, Theme.TITLE_H)
    private fun closeButton() = Rect(left + Theme.PANEL_W - 18, top + (Theme.TITLE_H - 12) / 2, 12, 12)
    private fun sidebar() = Rect(left, top + Theme.TITLE_H, Theme.SIDEBAR_W, Theme.PANEL_H - Theme.TITLE_H)
    private fun panel() = Rect(left + Theme.SIDEBAR_W, top + Theme.TITLE_H, Theme.PANEL_W - Theme.SIDEBAR_W, Theme.PANEL_H - Theme.TITLE_H)
    private fun panelTopbar(): Rect { val p = panel(); return Rect(p.x, p.y, p.w, Theme.TOPBAR_H) }
    private fun panelBody(): Rect { val p = panel(); return Rect(p.x, p.y + Theme.TOPBAR_H, p.w, p.h - Theme.TOPBAR_H) }

    /** Bottom edge of the scrollable row region: rows are clipped here — right above the class watermark. */
    private fun bodyCutoff(): Int {
        val b = panelBody()
        return if (category == Category.CLASSES) b.bottom - Theme.WATERMARK_SIZE.toInt() - 10 else b.bottom - 8
    }

    private fun categoryRect(i: Int): Rect { val s = sidebar(); return Rect(s.x + 8, s.y + 10 + i * 26, s.w - 16, 22) }

    private fun classTabRect(i: Int): Rect {
        val t = panelTopbar()
        val tabW = t.w / CLASS_TABS.size
        return Rect(t.x + i * tabW, t.y, tabW, t.h)
    }

    /** Right-aligned rect for a toggle switch within `row`. */
    private fun toggleControlRect(row: Rect): Rect {
        val w = Theme.TOGGLE_W
        val h = Theme.TOGGLE_H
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

    /** Right-aligned rect for a preset row's Apply button. */
    private fun applyButtonRect(row: Rect): Rect {
        val w = 44
        val h = 18
        return Rect(row.right - w, row.y + (row.h - h) / 2, w, h)
    }

    // --- NanoVG call wrappers (absorb Int→Float; Kotlin has no implicit widening) ---

    private fun nrect(x: Number, y: Number, w: Number, h: Number, argb: Int) =
        NVGRenderer.rect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), argb)

    private fun nrect(x: Number, y: Number, w: Number, h: Number, argb: Int, radius: Number) =
        NVGRenderer.rect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), argb, radius.toFloat())

    private fun ntext(s: String, x: Number, y: Number, size: Float, argb: Int) =
        NVGRenderer.text(s, x.toFloat(), y.toFloat(), size, argb)

    // --- rendering (NanoVG; call between beginFrame/endFrame, GUI-scaled) ---

    fun draw() {
        nrect(0, 0, width, height, Theme.SCREEN_DIM)
        nrect(left, top, Theme.PANEL_W, Theme.PANEL_H, Theme.WINDOW_BG, Theme.CORNER_RADIUS)
        drawTitleBar()
        drawSidebar()

        val p = panel()
        nrect(p.x, p.y, p.w, p.h, Theme.PANEL_BG, Theme.CORNER_RADIUS)
        drawTopbar()
        drawBody()
    }

    private fun textMid(s: String, x: Number, within: Rect, color: Int) {
        ntext(s, x, within.y + (within.h - Theme.FONT) / 2f, Theme.FONT, color)
    }

    private fun drawTitleBar() {
        val bar = titleBar()
        nrect(bar.x, bar.y, bar.w, bar.h, Theme.TITLE_BAR_BG, Theme.CORNER_RADIUS)
        // Mod icon, vertically centered, leading the title.
        val iconSize = Theme.TITLE_H - 8
        NVGRenderer.image(ICON_RESOURCE, (left + 8).toFloat(), top + (Theme.TITLE_H - iconSize) / 2f,
            iconSize.toFloat(), iconSize.toFloat())
        val titleX = left + 8 + iconSize + 5
        ntext("PeekAddons", titleX, top + 6, Theme.FONT, Theme.TEXT)
        val subX = titleX + NVGRenderer.textWidth("PeekAddons ", Theme.FONT) + 6
        ntext("Dungeon Guide", subX, top + 6, Theme.FONT, Theme.TEXT_MUTED)

        val close = closeButton()
        ntext("x", close.x + 3, close.y + 2, Theme.FONT + 1, Theme.TEXT_MUTED)
    }

    private fun drawSidebar() {
        val s = sidebar()
        nrect(s.x, s.y, s.w, s.h, Theme.SIDEBAR_BG)
        nrect(s.right - 1, s.y, 1, s.h, Theme.DIVIDER)

        val categories = Category.entries
        for (i in categories.indices) {
            val r = categoryRect(i)
            val selected = categories[i] == category
            if (selected) {
                nrect(r.x, r.y, r.w, r.h, Theme.ACCENT_DIM, Theme.CORNER_RADIUS)
                nrect(r.x, r.y + 3, 2, r.h - 6, Theme.ACCENT)
            }
            textMid(categories[i].label, r.x + 10, r, if (selected) Theme.TEXT else Theme.TEXT_MUTED)
        }
    }

    private fun drawTopbar() {
        val t = panelTopbar()
        nrect(t.x, t.y, t.w, t.h, Theme.TOPBAR_BG, Theme.CORNER_RADIUS)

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

    private fun drawBody() {
        if (category == Category.GOLDOR) {
            drawGoldor()
            return
        }
        if (category == Category.ABOUT) {
            val msg = category.label + " — coming soon"
            val b = panelBody()
            val x = b.x + (b.w - NVGRenderer.textWidth(msg, Theme.FONT)) / 2f
            ntext(msg, x, b.y + b.h / 2f - 4, Theme.FONT, Theme.TEXT_MUTED)
            return
        }
        if (category == Category.CLASSES) drawClassWatermark()

        // Rows are clipped to the scroll region, which ends right above the watermark.
        val b = panelBody()
        val cutoff = bodyCutoff()
        NVGRenderer.pushScissor(b.x.toFloat(), b.y.toFloat(), b.w.toFloat(), (cutoff - b.y).toFloat())
        drawTreeGuides() // under the rows, so hover/control fills paint over the line ends
        for ((i, p) in placed.withIndex()) {
            // A tree's title row gets a brighter full-width backing bar, like a header but interactive.
            if (isTreeTitle(i)) {
                nrect(b.x, p.rect.y, b.w, p.rect.h, Theme.TREE_TITLE_BG, Theme.CORNER_RADIUS)
            }
            when (val item = p.item) {
                is HeaderItem -> drawHeader(p.rect, item.label)
                is NoteItem -> textMid(item.label, p.rect.x, p.rect, Theme.TEXT_MUTED)
                is ToggleItem -> drawToggle(p.rect, item.label, item.get())
                is CycleItem -> drawCycle(p.rect, item.label, item.value(), item.swatch())
                is SliderItem -> drawSlider(p.rect, item)
                is CalloutItem -> drawCallout(p.rect, item.entry)
                is PresetItem -> drawPreset(p.rect, item.preset)
            }
        }
        // Fade the rows into the panel toward each clipped edge that has more content beyond it.
        val opaque = Theme.PANEL_BG
        val clear = opaque and 0x00FFFFFF
        if (scroll < maxScroll) {
            NVGRenderer.gradientRectV(b.x.toFloat(), (cutoff - FADE_H).toFloat(), b.w.toFloat(), FADE_H.toFloat(), clear, opaque)
        }
        if (scroll > 0) {
            NVGRenderer.gradientRectV(b.x.toFloat(), b.y.toFloat(), b.w.toFloat(), FADE_H.toFloat(), opaque, clear)
        }
        NVGRenderer.popScissor()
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

    // --- Goldor overview (custom-drawn panel; draw and click share the [GoldorSquare] model) ---------

    /** Shared Goldor overview geometry, recomputed cheaply so draw and click always agree. */
    private class GoldorGeom(val x0: Float, val x1: Float, val segW: Float, val trackY: Float, val sections: Int)

    /** One square in the Goldor overview: a terminal on the line, or a device/lever tree row. */
    private class GoldorSquare(
        val objective: GoldorObjective,
        val x: Float, val y: Float, val size: Int,
        /** Clickable width from [x]: the square itself, or square + label for tree rows. */
        val clickW: Float,
    ) {
        fun contains(mx: Double, my: Double): Boolean =
            mx >= x - 1 && mx <= x + clickW + 1 && my >= y - 1 && my <= y + size + 1
    }

    /** The cached Goldor layout: the data it was built from, its geometry, squares, and tree-guide quads. */
    private class GoldorModel(
        val objectives: List<GoldorObjective>,
        val geom: GoldorGeom,
        val squares: List<GoldorSquare>,
        /** Tree guide segments as `{x, y, w, h}`, drawn in [Theme.TREE_LINE]. */
        val guides: List<FloatArray>,
    )

    private var goldorModel: GoldorModel? = null

    /**
     * The current Goldor layout, or `null` when goldor.json has no objectives. Cached — colors are read live
     * at draw time, but geometry only changes with the data (identity-checked) or the panel ([rebuild]
     * invalidates), so draw and click share one model without re-laying-out per frame.
     */
    private fun goldorModel(): GoldorModel? {
        val objectives = RouteData.goldorObjectives()
        if (objectives.isEmpty()) return null
        val cached = goldorModel
        if (cached != null && cached.objectives === objectives) return cached
        val geom = goldorGeom(objectives)
        val squares = goldorSquares(geom, objectives)
        // Tree guides: per section, a trunk drops from under the section number and branches to each row.
        val guides = ArrayList<FloatArray>()
        for (i in 1..geom.sections) {
            val rows = squares.filter { it.objective.kind != GoldorObjective.Kind.TERMINAL && it.objective.sectionOrder == i }
            if (rows.isEmpty()) continue
            val trunkX = rows[0].x - 7
            val top = geom.trackY + 16
            guides.add(floatArrayOf(trunkX, top, 1f, rows.last().y + LEVER_SQ / 2f - top))
            for (row in rows) {
                guides.add(floatArrayOf(trunkX, row.y + LEVER_SQ / 2f, row.x - 2 - trunkX, 1f))
            }
        }
        val model = GoldorModel(objectives, geom, squares, guides)
        goldorModel = model
        return model
    }

    private fun goldorGeom(objectives: List<GoldorObjective>): GoldorGeom {
        val b = panelBody()
        val sections = maxOf(4, objectives.maxOf { it.sectionOrder })
        val x0 = (b.x + 18).toFloat()
        val x1 = (b.right - 18).toFloat()
        return GoldorGeom(x0, x1, (x1 - x0) / sections, b.y + b.h * 0.42f, sections)
    }

    /**
     * Lays out every objective square: each section's terminals as a centered row above the line; its
     * devices/levers as a tree list below the section number — rows left-aligned, the block centered.
     */
    private fun goldorSquares(g: GoldorGeom, objectives: List<GoldorObjective>): List<GoldorSquare> {
        val out = ArrayList<GoldorSquare>(objectives.size)
        for (i in 1..g.sections) {
            val cx = g.x0 + (i - 0.5f) * g.segW
            val terminals = objectives.filter { it.sectionOrder == i && it.kind == GoldorObjective.Kind.TERMINAL }
            var x = cx - (terminals.size * TERM_SQ + (terminals.size - 1) * SQ_GAP) / 2f
            for (terminal in terminals) {
                out.add(GoldorSquare(terminal, x, g.trackY - 10 - TERM_SQ, TERM_SQ, TERM_SQ.toFloat()))
                x += TERM_SQ + SQ_GAP
            }
            val lower = objectives.filter { it.sectionOrder == i && it.kind != GoldorObjective.Kind.TERMINAL }
            if (lower.isEmpty()) continue
            val blockW = lower.maxOf { LEVER_SQ + 4 + NVGRenderer.textWidth(it.label ?: "?", Theme.FONT) }
            val blockX = cx - blockW / 2f
            var y = g.trackY + 20
            for (objective in lower) {
                out.add(GoldorSquare(objective, blockX, y, LEVER_SQ, blockW))
                y += TREE_STEP
            }
        }
        return out
    }

    /** The Goldor panel's Edit/Save button, top-right inside the body. */
    private fun goldorButtonRect(): Rect {
        val b = panelBody()
        return Rect(b.right - 14 - 44, b.y + 8, 44, 18)
    }

    /** An objective square's fill: its pending edit-mode class, else the assigned class's picked color. */
    private fun goldorColor(objective: GoldorObjective): Int {
        val cls = goldorPending[objective] ?: objective.classes.firstOrNull()
        return if (cls != null) PeekConfig.get().forClass(cls).color.argb() else Theme.TOGGLE_OFF
    }

    /**
     * The Goldor overview: the terminal phase as a progression line split into its (four) sections. Each
     * section shows its goldor.json terminals as squares above the line — numbered from their labels and
     * tinted the assigned class's currently picked waypoint color — and its devices/levers as a tree list
     * beneath the section number; a class-color legend sits at the bottom, and unassigned objectives stay
     * toggle-gray. The Edit button switches to edit mode (clicks cycle a square's class); Save writes the
     * reassignments back into goldor.json.
     */
    private fun drawGoldor() {
        val b = panelBody()
        val model = goldorModel()
        if (model == null) {
            val msg = "No Goldor objectives (goldor.json)"
            ntext(msg, b.x + (b.w - NVGRenderer.textWidth(msg, Theme.FONT)) / 2f, b.y + b.h / 2f - 4, Theme.FONT, Theme.TEXT_MUTED)
            return
        }
        val g = model.geom

        val button = goldorButtonRect()
        nrect(button.x, button.y, button.w, button.h, if (goldorEditing) Theme.ACCENT else Theme.ROW_BG, Theme.CORNER_RADIUS)
        textMid(if (goldorEditing) "Save" else "Edit",
            button.x + (button.w - NVGRenderer.textWidth(if (goldorEditing) "Save" else "Edit", Theme.FONT)) / 2f,
            button, if (goldorEditing) Theme.TEXT_ON_ACCENT else Theme.TEXT)
        if (goldorEditing) {
            textMid("Click a square to cycle its class", b.x + 14, button, Theme.TEXT_MUTED)
        }

        centeredText("Terminals", (g.x0 + g.x1) / 2f, g.trackY - 36f, Theme.TEXT_MUTED)

        // The progression line itself, with a milestone node at each section boundary.
        nrect(g.x0, g.trackY - 1, g.x1 - g.x0, 2, Theme.TOGGLE_OFF)
        for (j in 0..g.sections) {
            nrect(g.x0 + j * g.segW - 2.5f, g.trackY - 2.5f, 5, 5, Theme.TEXT_MUTED, Theme.CORNER_RADIUS)
        }
        for (i in 1..g.sections) {
            centeredText(i.toString(), g.x0 + (i - 0.5f) * g.segW, g.trackY + 6f, Theme.TEXT_MUTED)
        }

        for (guide in model.guides) {
            nrect(guide[0], guide[1], guide[2], guide[3], Theme.TREE_LINE)
        }

        for (sq in model.squares) {
            nrect(sq.x, sq.y, sq.size, sq.size, goldorColor(sq.objective), Theme.CORNER_RADIUS)
            if (sq.objective.kind == GoldorObjective.Kind.TERMINAL) {
                val digits = sq.objective.label?.trim()?.takeLastWhile { it.isDigit() } ?: ""
                if (digits.isNotEmpty() && digits.length <= 2) {
                    centeredText(digits, sq.x + sq.size / 2f, sq.y + (sq.size - Theme.FONT) / 2f, Theme.WINDOW_BG)
                }
            } else {
                ntext(sq.objective.label ?: "?", sq.x + sq.size + 4, sq.y + (sq.size - Theme.FONT) / 2f, Theme.FONT, Theme.TEXT)
            }
        }
        drawGoldorLegend(b)
    }

    /** Handles a Goldor-panel click: the Edit/Save button always, square clicks while editing. */
    private fun goldorClick(mx: Double, my: Double): Boolean {
        val model = goldorModel() ?: return false
        if (goldorButtonRect().contains(mx, my)) {
            if (goldorEditing) saveGoldorEdits() else goldorEditing = true
            return true
        }
        if (!goldorEditing) return false
        for (sq in model.squares) {
            if (!sq.contains(mx, my)) continue
            if (sq.objective.label == null) return true // nothing to match in the file — not editable
            val current = goldorPending[sq.objective] ?: sq.objective.classes.firstOrNull()
            goldorPending[sq.objective] = CLASS_TABS[(CLASS_TABS.indexOf(current) + 1) % CLASS_TABS.size]
            return true
        }
        return false
    }

    /** Writes the pending edit-mode reassignments into goldor.json (which reloads the data) and exits editing. */
    private fun saveGoldorEdits() {
        goldorEditing = false
        if (goldorPending.isEmpty()) return
        val changes = goldorPending.entries.map { (objective, cls) ->
            JSONDataLoader.GoldorAssignment(
                objective.sectionOrder, objective.kind.listKey, objective.label ?: "", listOf(cls.displayName()),
            )
        }
        goldorPending.clear()
        JSONDataLoader.updateGoldorAssignments(changes)
    }

    /** The legend mapping square colors to classes: a swatch in each class's current color + its name. */
    private fun drawGoldorLegend(b: Rect) {
        var total = 0f
        for (c in CLASS_TABS) total += LEGEND_SW + 3 + NVGRenderer.textWidth(c.displayName(), Theme.FONT) + 12
        total -= 12 // no gap after the last entry
        var x = b.x + (b.w - total) / 2f
        val y = (b.bottom - 20).toFloat()
        for (c in CLASS_TABS) {
            nrect(x, y, LEGEND_SW, LEGEND_SW, PeekConfig.get().forClass(c).color.argb(), Theme.CORNER_RADIUS)
            x += LEGEND_SW + 3
            ntext(c.displayName(), x, y + (LEGEND_SW - Theme.FONT) / 2f, Theme.FONT, Theme.TEXT_MUTED)
            x += NVGRenderer.textWidth(c.displayName(), Theme.FONT) + 12
        }
    }

    /** Draws `s` horizontally centered on `cx`, top edge at `y`. */
    private fun centeredText(s: String, cx: Float, y: Float, color: Int) =
        ntext(s, cx - NVGRenderer.textWidth(s, Theme.FONT) / 2f, y, Theme.FONT, color)

    /** The shared square switch: outlined track + sliding square knob, drawn into `rect`. */
    private fun drawToggleControl(rect: Rect, on: Boolean) {
        nrect(rect.x, rect.y, rect.w, rect.h, if (on) Theme.ACCENT else Theme.TOGGLE_OFF, Theme.CORNER_RADIUS)
        NVGRenderer.rectOutline(rect.x.toFloat(), rect.y.toFloat(), rect.w.toFloat(), rect.h.toFloat(),
            Theme.TOGGLE_OUTLINE, Theme.CORNER_RADIUS)
        val knob = rect.h - 4
        val kx = if (on) rect.right - knob - 2 else rect.x + 2
        nrect(kx, rect.y + 2, knob, knob, Theme.TOGGLE_KNOB, Theme.CORNER_RADIUS)
    }

    private fun drawToggle(row: Rect, label: String, value: Boolean) {
        textMid(label, row.x, row, Theme.TEXT)
        drawToggleControl(toggleControlRect(row), value)
    }

    /** Right-aligned toggle aside, an editable "/pc <text>" field in the middle, the spot label on the left. */
    private fun drawCallout(row: Rect, entry: Callouts.Entry) {
        textMid(entry.key, row.x, row, Theme.TEXT)

        // Editable text field: shows the live buffer while focused, else the stored text.
        val field = calloutFieldRect(row)
        val editing = entry.key == editingCallout
        nrect(field.x, field.y, field.w, field.h, if (editing) Theme.ROW_BG_HOVER else Theme.ROW_BG, Theme.CORNER_RADIUS)
        val value = if (editing) editBuffer else (entry.text ?: "")
        textMid("/pc", field.x + 6, field, Theme.TEXT_MUTED)
        val textX = field.x + 6 + NVGRenderer.textWidth("/pc ", Theme.FONT)
        textMid(value, textX, field, if (editing) Theme.TEXT else Theme.TEXT_MUTED)
        if (editing) {
            val caretX = textX + NVGRenderer.textWidth(value, Theme.FONT) + 1
            nrect(caretX, field.y + 5, 1, field.h - 10, Theme.TEXT)
        }

        val on = !PeekConfig.get().callouts.disabled.contains(entry.key)
        drawToggleControl(toggleControlRect(row), on)
    }

    /** A preset row: its title + muted "by author" on the left, the Apply button (Applied once used) right. */
    private fun drawPreset(row: Rect, preset: Presets.Preset) {
        val button = applyButtonRect(row)
        val maxW = (button.x - 10 - row.x).toFloat()
        val title = ellipsize(preset.displayTitle(), maxW)
        textMid(title, row.x, row, Theme.TEXT)
        val author = preset.author
        if (!author.isNullOrBlank()) {
            val bylineX = row.x + NVGRenderer.textWidth(title, Theme.FONT) + 6
            val byline = ellipsize("by ${author.trim()}", maxW - (bylineX - row.x))
            if (byline.isNotEmpty()) textMid(byline, bylineX, row, Theme.TEXT_MUTED)
        }
        val applied = preset.fileName == appliedPreset
        nrect(button.x, button.y, button.w, button.h, if (applied) Theme.ACCENT else Theme.ROW_BG, Theme.CORNER_RADIUS)
        val label = if (applied) "Applied" else "Apply"
        val textX = button.x + (button.w - NVGRenderer.textWidth(label, Theme.FONT)) / 2f
        textMid(label, textX, button, if (applied) Theme.TEXT_ON_ACCENT else Theme.TEXT)
    }

    /** Truncates `s` with a trailing "..." so it fits `maxW` px at the theme font ("" if no room at all). */
    private fun ellipsize(s: String, maxW: Float): String {
        if (maxW <= 0) return ""
        if (NVGRenderer.textWidth(s, Theme.FONT) <= maxW) return s
        var end = s.length
        while (end > 0 && NVGRenderer.textWidth(s.substring(0, end) + "...", Theme.FONT) > maxW) end--
        return if (end == 0) "" else s.substring(0, end) + "..."
    }

    private fun drawCycle(row: Rect, label: String, value: String, swatch: Int) {
        textMid(label, row.x, row, Theme.TEXT)

        val c = cycleControlRect(row)
        nrect(c.x, c.y, c.w, c.h, Theme.ROW_BG, Theme.CORNER_RADIUS)
        var textX = (c.x + 8).toFloat()
        if (swatch != 0) {
            nrect(c.x + 6, c.y + (c.h - 8) / 2f, 8, 8, swatch, Theme.CORNER_RADIUS)
            textX = (c.x + 18).toFloat()
        }
        textMid(value, textX, c, Theme.TEXT)
    }

    private fun drawSlider(row: Rect, slider: SliderItem) {
        textMid(slider.label, row.x, row, Theme.TEXT)

        val c = cycleControlRect(row)
        val trackX = c.x.toFloat()
        val trackW = (c.w - SLIDER_VAL_W).toFloat()
        val trackY = c.y + c.h / 2f
        val value = slider.get()
        val frac = clamp01((value - slider.min) / (slider.max - slider.min))
        nrect(trackX, trackY - 1.5f, trackW, 3, Theme.TOGGLE_OFF, Theme.CORNER_RADIUS)
        nrect(trackX, trackY - 1.5f, trackW * frac, 3, Theme.ACCENT, Theme.CORNER_RADIUS)
        nrect(trackX + trackW * frac - 4, trackY - 4, 8, 8, Theme.TOGGLE_KNOB, Theme.CORNER_RADIUS)
        textMid(slider.fmt(value), trackX + trackW + 6, c, Theme.TEXT)
    }

    /** A section header: a darkened topbar-style bar spanning the panel body, with the muted label on it. */
    private fun drawHeader(row: Rect, label: String) {
        val b = panelBody()
        nrect(b.x, row.y, b.w, row.h, Theme.HEADER_BG, Theme.CORNER_RADIUS)
        textMid(label, row.x, row, Theme.TEXT_MUTED)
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
                // Re-scan the preset folder on entry so freshly dropped files show without a reload.
                if (category == Category.PRESETS) Presets.reload()
                // Leaving the Goldor panel discards unsaved edit-mode reassignments.
                goldorEditing = false
                goldorPending.clear()
                scroll = 0
                rebuild()
                return true
            }
        }
        if (category == Category.CLASSES) {
            for (i in CLASS_TABS.indices) {
                if (classTabRect(i).contains(mx, my)) {
                    classTab = CLASS_TABS[i]
                    scroll = 0
                    rebuild()
                    return true
                }
            }
        }
        if (category == Category.GOLDOR && goldorClick(mx, my)) return true
        if (clickRow(mx, my)) return true
        commitEdit() // clicked empty space — finish any in-progress callout edit
        return false
    }

    /** Dispatches a click to the row under the cursor; every category goes through the same [placed] model. */
    private fun clickRow(mx: Double, my: Double): Boolean {
        // Rows outside the scroll region are clipped away — don't let clicks reach them.
        if (my < panelBody().y || my >= bodyCutoff()) return false
        for (p in placed) {
            if (!p.rect.contains(mx, my)) continue
            when (val item = p.item) {
                // Edits accumulate in memory; [onClosed] writes them out once when the dashboard closes.
                is ToggleItem -> {
                    commitEdit()
                    item.action()
                }
                is CycleItem -> {
                    commitEdit()
                    item.action()
                }
                is SliderItem -> {
                    val c = cycleControlRect(p.rect)
                    if (mx < c.x || mx > c.right) return false // the label side isn't draggable
                    draggingSlider = p
                    setSliderFromMouse(p, mx)
                }
                is CalloutItem -> clickCallout(p.rect, item.entry, mx, my)
                is PresetItem -> {
                    if (!applyButtonRect(p.rect).contains(mx, my)) return false
                    Presets.apply(item.preset) // replaces the class configs and saves
                    appliedPreset = item.preset.fileName
                }
                else -> return false // header/note — not interactive
            }
            return true
        }
        return false
    }

    private fun clickCallout(row: Rect, entry: Callouts.Entry, mx: Double, my: Double) {
        if (calloutFieldRect(row).contains(mx, my)) {
            if (entry.key != editingCallout) {
                commitEdit() // focus this field for editing
                editingCallout = entry.key
                editBuffer = entry.text ?: ""
            }
            return
        }
        commitEdit()
        if (toggleControlRect(row).contains(mx, my)) {
            PeekConfig.get().callouts.toggle(entry.key)
        }
    }

    /**
     * Scrolls the panel body by mouse-wheel `deltaY` (positive = wheel up). Consumed while the cursor is over
     * the panel and the content overflows the cutoff; a wheel notch moves one row.
     */
    fun mouseScrolled(mx: Double, my: Double, deltaY: Double): Boolean {
        if (maxScroll <= 0 || deltaY == 0.0 || !panel().contains(mx, my)) return false
        scroll = (scroll - Math.round(deltaY * Theme.ROW_STEP).toInt()).coerceIn(0, maxScroll)
        rebuild()
        return true
    }

    fun mouseDragged(mx: Double): Boolean {
        val slider = draggingSlider ?: return false
        setSliderFromMouse(slider, mx)
        return true
    }

    fun mouseReleased(): Boolean {
        if (draggingSlider == null) return false
        draggingSlider = null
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

    /** Commits the in-progress callout text edit (if any) to the in-memory config and clears the focus. */
    private fun commitEdit() {
        val editing = editingCallout ?: return
        PeekConfig.get().callouts.setText(editing, editBuffer)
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

    /**
     * Call when the host closes: commits any in-progress edit and writes the accumulated config changes
     * (every toggle/slider edit mutates only memory until here). Safe to call twice — the host may see both
     * an explicit close and a screen-removed signal.
     */
    fun onClosed() {
        if (closed) return
        closed = true
        commitEdit()
        PeekConfig.get().save()
    }

    /** Whether [onClosed] already ran (each host creates a fresh view per opening). */
    private var closed = false

    companion object {
        /** The mod icon (also fabric.mod.json's), drawn in the title bar before the name. */
        private const val ICON_RESOURCE = "/assets/skyblock/icon.png"

        /** Width reserved at the right of a slider control for its value text. */
        private const val SLIDER_VAL_W = 30

        /** Height of the fade band blending clipped rows into the panel at the scroll region's edges. */
        private const val FADE_H = 16

        /** Goldor overview metrics: terminal square, device/lever square, square gap, legend swatch (px). */
        private const val TERM_SQ = 11
        private const val LEVER_SQ = 7
        private const val SQ_GAP = 4
        private const val LEGEND_SW = 7

        /** Vertical pitch of the Goldor device/lever tree rows. */
        private const val TREE_STEP = 12

        private val CLASS_TABS = arrayOf(
            DungeonClass.ARCHER, DungeonClass.BERSERKER, DungeonClass.HEALER, DungeonClass.MAGE, DungeonClass.TANK,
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
