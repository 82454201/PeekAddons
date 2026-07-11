package org.peekaddons.skyblock.client.gui.hud.widgets

import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.Countdowns

/**
 * A countdown defined in `countdowns.json` (one [Countdowns.Def]). The JSON key is both the widget id and
 * its `/pa hud` name tag, so a saved position survives reloads; new widgets stack downward by file order.
 * A def with a `route` shows only while the local class has that route's dashboard toggle on — bypassed
 * during a `/pa dev countdown` test run, which must show anywhere.
 */
class CountdownWidget(private val def: Countdowns.Def, index: Int) :
    TickTimerWidget(def.id, def.id, 0.5f, 0.06f + index * 0.04f, def.label, def.totalTicks) {

    override fun remainingTicks(): Int {
        if (def.route != null && !Countdowns.testing()) {
            // A route not in routes.json (warned at reload) resolves to null and leaves the widget ungated.
            val route = RouteData.resolveRoute(def.route)
            if (route != null) {
                val localClass = SkyblockClient.dungeon().localClass()
                if (!PeekConfig.get().forClass(localClass).routeEnabled(route)) return -1
            }
        }
        return def.ticksLeft
    }
}
