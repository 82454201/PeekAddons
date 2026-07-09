package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.parser.ScoreboardParser
import org.peekaddons.skyblock.client.parser.TabListParser
import org.peekaddons.skyblock.client.util.TextUtil
import org.slf4j.LoggerFactory
import java.util.Locale

/**
 * The dungeon state machine. Owns the single [DungeonState], polls the scoreboard/tab list each second for
 * floor + party, and listens to chat to drive boss-phase transitions. Detection is split by reliability:
 * floor & "are we in a dungeon" from the scoreboard sidebar (polled), party classes from the tab list
 * (polled), and boss-phase transitions from chat dialogue (event-driven, instant).
 */
class DungeonManager {

    private val state = DungeonState()
    private var tickCounter = 0
    private var offSkyblockPolls = 0
    private var partySignature = ""

    fun state(): DungeonState = state

    /** Registers the tick + chat listeners. Call once from the client initializer. */
    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { _ ->
            if (++tickCounter >= POLL_INTERVAL_TICKS) {
                tickCounter = 0
                poll()
            }
        }
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (!overlay) onChat(message)
        }
        LOGGER.info("Dungeon state machine registered")
    }

    // --- polling (scoreboard + tab list) -----------------------------------

    private fun poll() {
        if (!ScoreboardParser.onSkyblock()) {
            // Debounced: tolerate transient sidebar gaps (boss-instance transitions) before resetting.
            offSkyblockPolls++
            if (state.inDungeon() && offSkyblockPolls >= OFF_SKYBLOCK_RESET_POLLS) {
                LOGGER.info("Left SkyBlock for {} polls; resetting dungeon state", offSkyblockPolls)
                state.reset()
            }
            return
        }
        offSkyblockPolls = 0

        val floor = ScoreboardParser.currentFloor()
        state.setFloor(floor)

        val inDungeonArea = floor != DungeonFloor.UNKNOWN
        if (!inDungeonArea) {
            if (state.inDungeon()) state.reset()
            return
        }

        // We're inside a dungeon. If we have no phase yet, we're at least "ready".
        if (state.phase() == DungeonPhase.NONE) {
            state.setPhase(DungeonPhase.READY)
            LOGGER.info("Entered dungeon on {}", floor.displayName())
        }

        updateParty()
    }

    private fun updateParty() {
        val party = TabListParser.parse()
        if (party.isEmpty()) return
        val signature = signatureOf(party)
        if (signature != partySignature) {
            partySignature = signature
            state.setParty(party)
            LOGGER.info("Party updated: {}", party)
        }
    }

    // --- chat-driven phase transitions -------------------------------------

    private fun onChat(message: Component) {
        val line = TextUtil.clean(message).lowercase(Locale.ROOT)
        if (line.isEmpty()) return

        if (matchesAny(line, DungeonTriggers.DUNGEON_COMPLETE)) {
            state.setPhase(DungeonPhase.COMPLETE)
            return
        }
        if (matchesAny(line, DungeonTriggers.DUNGEON_STARTED) && !state.inBoss()) {
            state.setPhase(DungeonPhase.CLEARING)
            return
        }

        // Boss phases (F7/M7 Wither King). Checked latest-first so re-spoken lines don't regress.
        if (matchesAny(line, DungeonTriggers.PHASE_DRAGONS)) {
            enterBossPhase(DungeonPhase.BOSS_DRAGONS)
        } else if (matchesAny(line, DungeonTriggers.PHASE_NECRON)) {
            enterBossPhase(DungeonPhase.BOSS_NECRON)
        } else if (matchesAny(line, DungeonTriggers.PHASE_GOLDOR)) {
            enterBossPhase(DungeonPhase.BOSS_GOLDOR)
        } else if (matchesAny(line, DungeonTriggers.PHASE_STORM)) {
            enterBossPhase(DungeonPhase.BOSS_STORM)
        } else if (matchesAny(line, DungeonTriggers.PHASE_MAXOR)) {
            enterBossPhase(DungeonPhase.BOSS_MAXOR)
        }
    }

    private fun enterBossPhase(phase: DungeonPhase) {
        if (state.phase() == phase) return
        state.setPhase(phase)
        LOGGER.info("Boss phase -> {} (class: {})", phase, state.localClass())
    }

    companion object {
        private val LOGGER = LoggerFactory.getLogger("skyblock/dungeon")

        /** How often (in client ticks) to re-read the scoreboard + tab list. 20 ticks ≈ 1 second. */
        private const val POLL_INTERVAL_TICKS = 20

        /**
         * Consecutive polls with no SkyBlock scoreboard before we treat the run as ended. The sidebar briefly
         * vanishes during boss-instance transitions, so a single missed read must not wipe an in-progress fight.
         */
        private const val OFF_SKYBLOCK_RESET_POLLS = 5

        private fun signatureOf(party: List<DungeonPlayer>): String {
            val sb = StringBuilder()
            for (player in party) sb.append(player.uuid).append('=').append(player.dungeonClass).append(';')
            return sb.toString()
        }

        private fun matchesAny(line: String, triggers: Array<String>): Boolean {
            for (trigger in triggers) {
                if (line.contains(trigger.lowercase(Locale.ROOT))) return true
            }
            return false
        }
    }
}
