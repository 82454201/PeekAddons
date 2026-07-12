package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import org.peekaddons.skyblock.client.parser.ScoreboardParser
import org.peekaddons.skyblock.client.parser.TabListParser
import org.slf4j.LoggerFactory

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
        // Must be the dispatcher's first subscriber: later handlers (Goldor sections) read the phase this sets.
        ChatDispatcher.subscribe { _, lower -> onChat(lower) }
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

    /** `line` is the cleaned, lowercased chat text from the [ChatDispatcher]. */
    private fun onChat(line: String) {
        if (matchesAny(line, DungeonTriggers.DUNGEON_COMPLETE)) {
            state.setPhase(DungeonPhase.COMPLETE)
            return
        }
        if (matchesAny(line, DungeonTriggers.DUNGEON_STARTED) && !state.inBoss()) {
            state.setPhase(DungeonPhase.CLEARING)
            return
        }

        // Boss phases (F7/M7 Wither King). Checked latest-first so one line matching two triggers resolves
        // to the later phase; [enterBossPhase] separately refuses to move backwards on late dialogue.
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
        val current = state.phase()
        if (current == phase) return
        // Bosses only move forward. The wither lords keep talking after their phase ends — Goldor's death
        // dialogue ("Necron, forgive me.") interleaves with Necron's opener — and a late line must not drag
        // the run backwards: re-entering BOSS_GOLDOR restarts the TERMINALS countdowns (EE2). A run reset
        // leaves the boss range entirely, so recovery after a scoreboard blackout still latches onto the
        // next boss line. (DungeonPhase is declared in fight order, so ordinal comparison is progression.)
        if (current.isInBoss() && phase < current) {
            LOGGER.debug("Ignoring late {} dialogue while in {}", phase, current)
            return
        }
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

        /** Whether the (lowercased) line contains any trigger; [DungeonTriggers] stores them pre-lowercased. */
        private fun matchesAny(line: String, triggers: Array<String>): Boolean {
            for (trigger in triggers) {
                if (line.contains(trigger)) return true
            }
            return false
        }
    }
}
