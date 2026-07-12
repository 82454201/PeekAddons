package org.peekaddons.skyblock.client.util

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import net.minecraft.network.chat.TextColor

/**
 * Parses `§`-coded strings into styled [Component]s: the vanilla codes (`§0`–`§f` colors, `§k`–`§o`
 * modifiers, `§r` reset) plus the Bungee/Hypixel hex form `§x§R§R§G§G§B§B`, which the vanilla chat
 * renderer can't display from legacy text — parsing it here turns per-character gradients (decorated
 * nicks) into real RGB component styles.
 *
 * Vanilla semantics: a color (named or hex) resets the modifiers; unknown codes are dropped. Each colored
 * run's style is written out in full (color + all five modifiers) so the result never inherits stray
 * formatting from whatever component it gets spliced into.
 */
object LegacyText {

    private const val SECTION = '§'

    /** The parsed component: an inherit-everything root holding one styled literal per formatting run. */
    @JvmStatic
    fun parse(text: String): MutableComponent {
        val out = Component.empty()
        val run = StringBuilder()
        var style = Style.EMPTY

        fun flush() {
            if (run.isNotEmpty()) {
                out.append(Component.literal(run.toString()).setStyle(style))
                run.setLength(0)
            }
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != SECTION || i + 1 >= text.length) {
                run.append(c)
                i++
                continue
            }
            val code = text[i + 1].lowercaseChar()
            if (code == 'x') {
                val rgb = hexColor(text, i + 2)
                if (rgb != null) {
                    flush()
                    style = colored(TextColor.fromRgb(rgb))
                    i += 14 // §x plus six §H pairs
                } else {
                    i += 2 // malformed hex run: drop the §x, keep the rest as text
                }
                continue
            }
            val formatting = ChatFormatting.getByCode(code)
            when {
                formatting == null -> {} // unknown code: dropped, like vanilla
                formatting == ChatFormatting.RESET -> {
                    flush()
                    style = Style.EMPTY
                }
                formatting.isColor -> {
                    flush()
                    style = colored(TextColor.fromLegacyFormat(formatting))
                }
                else -> {
                    flush()
                    style = style.applyFormat(formatting)
                }
            }
            i += 2
        }
        flush()
        return out
    }

    /** A color change: the new color with every modifier explicitly off, as the legacy renderer does. */
    private fun colored(color: TextColor?): Style = Style.EMPTY
        .withColor(color)
        .withBold(false)
        .withItalic(false)
        .withUnderlined(false)
        .withStrikethrough(false)
        .withObfuscated(false)

    /** The packed RGB of six `§H` hex-digit pairs starting at [start], or `null` when malformed. */
    private fun hexColor(text: String, start: Int): Int? {
        if (start + 12 > text.length) return null
        var rgb = 0
        var i = start
        repeat(6) {
            if (text[i] != SECTION) return null
            val digit = Character.digit(text[i + 1], 16)
            if (digit < 0) return null
            rgb = (rgb shl 4) or digit
            i += 2
        }
        return rgb
    }
}
