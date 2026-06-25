package org.peekaddons.skyblock.client.dungeon;

import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.parser.ScoreboardParser;
import org.peekaddons.skyblock.client.parser.TabListParser;
import org.peekaddons.skyblock.client.util.TextUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The dungeon state machine. Owns the single {@link DungeonState}, polls the scoreboard/tab list
 * each second for floor + party, and listens to chat to drive boss-phase transitions.
 *
 * <p>Detection is intentionally split by reliability:
 * <ul>
 *   <li><b>Floor &amp; "are we in a dungeon"</b> — scoreboard sidebar (polled).</li>
 *   <li><b>Party classes</b> — tab list (polled).</li>
 *   <li><b>Boss phase transitions</b> — chat dialogue (event-driven, instant).</li>
 * </ul>
 */
public final class DungeonManager {

    private static final Logger LOGGER = LoggerFactory.getLogger("skyblock/dungeon");

    /** How often (in client ticks) to re-read the scoreboard + tab list. 20 ticks ≈ 1 second. */
    private static final int POLL_INTERVAL_TICKS = 20;

    /**
     * Consecutive polls with no SkyBlock scoreboard before we treat the run as ended. The sidebar
     * briefly vanishes during boss-instance transitions (and other server hops), so a single missed
     * read must NOT wipe an in-progress fight — only a sustained absence does.
     */
    private static final int OFF_SKYBLOCK_RESET_POLLS = 5;

    private final DungeonState state = new DungeonState();
    private int tickCounter = 0;
    private int offSkyblockPolls = 0;
    private String partySignature = "";

    public DungeonState state() {
        return state;
    }

    /** Registers the tick + chat listeners. Call once from the client initializer. */
    public void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++tickCounter >= POLL_INTERVAL_TICKS) {
                tickCounter = 0;
                poll();
            }
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                onChat(message);
            }
        });

        LOGGER.info("Dungeon state machine registered");
    }

    // --- polling (scoreboard + tab list) -----------------------------------

    private void poll() {
        if (!ScoreboardParser.onSkyblock()) {
            // Debounced: tolerate transient sidebar gaps (boss-instance transitions) before resetting.
            offSkyblockPolls++;
            if (state.inDungeon() && offSkyblockPolls >= OFF_SKYBLOCK_RESET_POLLS) {
                LOGGER.info("Left SkyBlock for {} polls; resetting dungeon state", offSkyblockPolls);
                state.reset();
            }
            return;
        }
        offSkyblockPolls = 0;

        DungeonFloor floor = ScoreboardParser.currentFloor();
        state.setFloor(floor);

        boolean inDungeonArea = floor != DungeonFloor.UNKNOWN;
        if (!inDungeonArea) {
            if (state.inDungeon()) {
                state.reset();
            }
            return;
        }

        // We're inside a dungeon. If we have no phase yet, we're at least "ready".
        if (state.phase() == DungeonPhase.NONE) {
            state.setPhase(DungeonPhase.READY);
            LOGGER.info("Entered dungeon on {}", floor.displayName());
        }

        updateParty();
    }

    private void updateParty() {
        List<DungeonPlayer> party = TabListParser.parse();
        if (party.isEmpty()) {
            return;
        }
        String signature = signatureOf(party);
        if (!signature.equals(partySignature)) {
            partySignature = signature;
            state.setParty(party);
            LOGGER.info("Party updated: {}", party);
        }
    }

    private static String signatureOf(List<DungeonPlayer> party) {
        StringBuilder sb = new StringBuilder();
        for (DungeonPlayer player : party) {
            sb.append(player.uuid()).append('=').append(player.dungeonClass()).append(';');
        }
        return sb.toString();
    }

    // --- chat-driven phase transitions -------------------------------------

    private void onChat(Component message) {
        String line = TextUtil.clean(message).toLowerCase(Locale.ROOT);
        if (line.isEmpty()) {
            return;
        }

        if (matchesAny(line, DungeonTriggers.DUNGEON_COMPLETE)) {
            state.setPhase(DungeonPhase.COMPLETE);
            return;
        }
        if (matchesAny(line, DungeonTriggers.DUNGEON_STARTED) && !state.inBoss()) {
            state.setPhase(DungeonPhase.CLEARING);
            return;
        }

        // Boss phases (F7/M7 Wither King). Checked latest-first so re-spoken lines don't regress.
        if (matchesAny(line, DungeonTriggers.PHASE_DRAGONS)) {
            enterBossPhase(DungeonPhase.BOSS_DRAGONS);
        } else if (matchesAny(line, DungeonTriggers.PHASE_NECRON)) {
            enterBossPhase(DungeonPhase.BOSS_NECRON);
        } else if (matchesAny(line, DungeonTriggers.PHASE_GOLDOR)) {
            enterBossPhase(DungeonPhase.BOSS_GOLDOR);
        } else if (matchesAny(line, DungeonTriggers.PHASE_STORM)) {
            enterBossPhase(DungeonPhase.BOSS_STORM);
        } else if (matchesAny(line, DungeonTriggers.PHASE_MAXOR)) {
            enterBossPhase(DungeonPhase.BOSS_MAXOR);
        }
    }

    private void enterBossPhase(DungeonPhase phase) {
        if (state.phase() == phase) {
            return;
        }
        state.setPhase(phase);
        LOGGER.info("Boss phase -> {} (class: {})", phase, state.localClass());
    }

    private static boolean matchesAny(String line, String[] triggers) {
        for (String trigger : triggers) {
            if (line.contains(trigger.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
