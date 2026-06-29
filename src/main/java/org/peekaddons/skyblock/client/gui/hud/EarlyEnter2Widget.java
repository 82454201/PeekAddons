package org.peekaddons.skyblock.client.gui.hud;

import org.peekaddons.skyblock.client.SkyblockClient;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;
import org.peekaddons.skyblock.client.dungeon.DungeonState;

/**
 * The "EARLY ENTER 2" countdown shown for the first {@value #COUNTDOWN_MS}ms of the Goldor phase
 * ("EARLY ENTER 2: 10s" counting down to "1s"). Live, it's driven off the phase timer
 * ({@link DungeonState#millisInPhase()}) and gated by the "Early Enter 2" Party toggle.
 * {@code /pa dev countdown} ({@link #startTest()}) fires the same countdown anywhere for testing in
 * singleplayer, ignoring the dungeon state and the toggle.
 */
public final class EarlyEnter2Widget extends HudWidget {

    private static final long COUNTDOWN_MS = 10_000L;
    private static final String LABEL = "EARLY ENTER 2";

    /** Wall-clock time the dev test countdown ends, or 0 when inactive. */
    private static long testEndMs = 0L;

    public EarlyEnter2Widget() {
        super("early_enter_2", "Early Enter 2", 0.5f, 0.06f);
    }

    /** Starts a 10s test countdown that shows anywhere, ignoring dungeon state and the Party toggle. */
    public static void startTest() {
        testEndMs = System.currentTimeMillis() + COUNTDOWN_MS;
    }

    @Override
    public String sampleText() {
        return LABEL + ": 10s";
    }

    @Override
    public String liveText() {
        Integer remaining = remainingSeconds();
        return remaining == null ? null : LABEL + ": " + remaining + "s";
    }

    /** Seconds left to show (10 down to 1), or {@code null} when the countdown shouldn't be drawn. */
    private static Integer remainingSeconds() {
        // Dev test countdown takes precedence and ignores dungeon state / the Party toggle.
        long now = System.currentTimeMillis();
        if (now < testEndMs) {
            return (int) Math.ceil((testEndMs - now) / 1000.0);
        }
        // Live: only when the local class has Early Enter 2 enabled, during the first 10s of Goldor.
        DungeonState dungeon = SkyblockClient.dungeon();
        if (!PeekConfig.get().forClass(dungeon.localClass()).earlyEnter2) {
            return null;
        }
        if (dungeon.phase() != DungeonPhase.BOSS_GOLDOR) {
            return null;
        }
        long millisInPhase = dungeon.millisInPhase();
        if (millisInPhase >= COUNTDOWN_MS) {
            return null;
        }
        return (int) Math.ceil((COUNTDOWN_MS - millisInPhase) / 1000.0);   // 10 down to 1
    }
}
