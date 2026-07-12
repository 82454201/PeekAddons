package org.peekaddons.skyblock.client.data

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.contents.PlainTextContents
import org.peekaddons.skyblock.client.util.LegacyText

/**
 * Decorated player nicks from `config/peekaddons/nicks.json`: player name → its `§`-coded replacement
 * (hex `§x§R§R§G§G§B§B` runs included, see [LegacyText]). Wherever a rendered line contains one of the
 * names as a whole word — the in-world name tag, the tab list — [apply] splices the decorated component
 * over just the name, so prefixes and suffixes around it (Hypixel ranks, class tags) survive. Purely
 * client-side: only players running the mod see it, and nothing is sent anywhere.
 */
object Nicks {

    @Volatile
    private var nicks: Map<String, Component> = emptyMap()

    /** Compiles the raw file, parsing each `§`-coded nick once. Called by [JSONDataLoader] on (re)load. */
    @JvmStatic
    fun compile(data: NicksData) {
        val compiled = LinkedHashMap<String, Component>()
        for ((name, coded) in data) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || coded.isNullOrBlank()) continue
            compiled[trimmed] = LegacyText.parse(coded)
        }
        nicks = compiled
    }

    /**
     * The component with every whole-word nicks.json name replaced by its decorated nick — or the SAME
     * instance when nothing matches (the common case), so callers can identity-compare to skip work.
     */
    @JvmStatic
    fun apply(component: Component): Component {
        if (nicks.isEmpty()) return component
        val flat = component.string
        if (nicks.keys.none { findWord(flat, it, 0) >= 0 }) return component
        return rebuild(component)
    }

    /** Rebuilds the tree, splicing nicks into literal runs; returns the original node when untouched. */
    private fun rebuild(node: Component): Component {
        val text = (node.contents as? PlainTextContents)?.text()
        var changed = false
        val rebuilt: MutableComponent
        if (text != null && nicks.keys.any { findWord(text, it, 0) >= 0 }) {
            rebuilt = splice(text)
            changed = true
        } else {
            rebuilt = MutableComponent.create(node.contents)
        }
        rebuilt.setStyle(node.style)
        for (sibling in node.siblings) {
            val replaced = rebuild(sibling)
            if (replaced !== sibling) changed = true
            rebuilt.append(replaced)
        }
        return if (changed) rebuilt else node
    }

    /** One literal run's text as a component, each embedded name replaced by its decorated nick. */
    private fun splice(text: String): MutableComponent {
        val out = Component.empty()
        var i = 0
        while (i < text.length) {
            var at = -1
            var name: String? = null
            for (candidate in nicks.keys) {
                val found = findWord(text, candidate, i)
                if (found >= 0 && (at == -1 || found < at)) {
                    at = found
                    name = candidate
                }
            }
            if (at < 0) break
            if (at > i) out.append(text.substring(i, at))
            out.append(nicks[name]!!.copy())
            i = at + name!!.length
        }
        if (i < text.length) out.append(text.substring(i))
        return out
    }

    /** The first whole-word occurrence of [name] in [text] at/after [from], or -1. */
    private fun findWord(text: String, name: String, from: Int): Int {
        var i = from
        while (true) {
            val at = text.indexOf(name, i)
            if (at < 0) return -1
            val before = if (at == 0) null else text[at - 1]
            val after = if (at + name.length >= text.length) null else text[at + name.length]
            if ((before == null || !nameChar(before)) && (after == null || !nameChar(after))) return at
            i = at + 1
        }
    }

    /** Whether the char could be part of a Minecraft name — a nick never matches inside a longer name. */
    private fun nameChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'
}
