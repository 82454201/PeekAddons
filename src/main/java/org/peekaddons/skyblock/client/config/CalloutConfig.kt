package org.peekaddons.skyblock.client.config

/* Callouts are party chat messages that are automatically sent when triggered, this is the config of the callouts in the dashboard */
class CalloutConfig {

    @JvmField var enabled = true

    @JvmField var disabled: MutableSet<String> = HashSet()

    @JvmField var text: MutableMap<String, String> = HashMap()

    fun isEnabled(label: String): Boolean = enabled && !disabled.contains(label)

    fun toggle(label: String) {
        if (!disabled.remove(label)) {
            disabled.add(label)
        }
    }

    fun textOr(label: String, fallback: String?): String? = text[label] ?: fallback

    fun setText(label: String, value: String) {
        text[label] = value
    }
}
