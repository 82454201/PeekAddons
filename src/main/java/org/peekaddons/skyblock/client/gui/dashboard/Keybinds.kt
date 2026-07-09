package org.peekaddons.skyblock.client.gui.dashboard

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import org.lwjgl.glfw.GLFW

/** Registers the keybind that opens the dashboard. Default: `P`. */
object Keybinds {

    private lateinit var openDashboard: KeyMapping

    @JvmStatic
    fun register() {
        openDashboard = KeyMappingHelper.registerKeyMapping(
            KeyMapping(
                "key.peekaddons.open_dashboard",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_P,
                KeyMapping.Category.MISC,
            ),
        )

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (openDashboard.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(DashboardScreen())
                }
            }
        }
    }
}
