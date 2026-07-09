package org.peekaddons.skyblock.client.config

/**
 * Settings for the auto party-chat callouts (the `Callouts` dashboard category): a master on/off, the set of
 * callouts switched off individually, and per-callout text overrides edited in the dashboard. Each callout is
 * identified by its spot label (stable even when the text is edited); its default text comes from the JSON,
 * and an entry in [text] overrides it.
 */
class CalloutConfig {

    /** Master switch for all party-chat callouts. */
    @JvmField var enabled = true

    /** Spot labels whose callout the user switched off individually (everything else is on when [enabled]). */
    @JvmField var disabled: MutableSet<String> = HashSet()

    /** Spot label -> user-edited callout text, overriding the JSON default. */
    @JvmField var text: MutableMap<String, String> = HashMap()

    /** Whether the callout for `label` should fire (master on and not individually disabled). */
    fun isEnabled(label: String): Boolean = enabled && !disabled.contains(label)

    /** Flips the individual on/off state for `label`. */
    fun toggle(label: String) {
        if (!disabled.remove(label)) {
            disabled.add(label)
        }
    }

    /** The effective callout text for `label`: the user's override if set, else `fallback` (the JSON default). */
    fun textOr(label: String, fallback: String?): String? = text[label] ?: fallback

    /** Stores the user-edited callout text for `label`. */
    fun setText(label: String, value: String) {
        text[label] = value
    }
}
