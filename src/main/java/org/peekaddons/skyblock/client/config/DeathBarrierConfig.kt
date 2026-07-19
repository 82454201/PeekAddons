package org.peekaddons.skyblock.client.config

/* The Goldor death-barrier alert component (dashboard "Settings" → Death Barrier tree). */
class DeathBarrierConfig {

    /* Master switch: off disables the whole component regardless of the per-output toggles below. */
    @JvmField var enabled = true

    /* The "Death zone alert" HUD text widget. */
    @JvmField var widget = true

    /* The full-screen world-border-style red vignette. */
    @JvmField var vignette = true
}
