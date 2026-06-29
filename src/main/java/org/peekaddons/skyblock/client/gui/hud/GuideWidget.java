package org.peekaddons.skyblock.client.gui.hud;

import java.util.List;

import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.SkyblockClient;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.data.F7DataLoader;

/**
 * The "Guide" widget: the momentary instruction that tells the local class what to do (e.g. the Tank's
 * "Lead Maxor to the beam"). It replaces the old center-screen title flash with a positionable HUD
 * widget — the waypoint engine calls {@link #show} when a phase callout or a waypoint trigger fires, and
 * the text stays up for {@value #SHOW_MS}ms before clearing. Messages may be formatted {@link Component}s
 * (e.g. a waypoint trigger's bold/colored text).
 */
public final class GuideWidget extends HudWidget {

    /** How long a guide message stays on screen, roughly matching the old title flash. */
    private static final long SHOW_MS = 3_000L;

    private static Component text = null;
    private static long expiryMs = 0L;
    private static int testIndex = 0;

    public GuideWidget() {
        super("guide", "Guide", 0.5f, 0.3f);
    }

    /** Shows plain guidance text on the HUD for a few seconds. Called when a phase callout fires. */
    public static void show(String guidance) {
        show(Component.literal(guidance));
    }

    /** Shows formatted guidance text on the HUD for a few seconds (e.g. a waypoint trigger's message). */
    public static void show(Component guidance) {
        text = guidance;
        expiryMs = System.currentTimeMillis() + SHOW_MS;
    }

    /** Shows the next sample message from {@code guide.json}; each call cycles (for {@code /pa dev guide}). */
    public static void showTest() {
        List<String> samples = F7DataLoader.guide().samples;
        if (samples.isEmpty()) {
            return;
        }
        show(samples.get(testIndex % samples.size()));
        testIndex++;
    }

    @Override
    public String sampleText() {
        return "Lead Maxor to the beam";
    }

    @Override
    public String liveText() {
        Component active = liveComponent();
        return active == null ? null : active.getString();
    }

    @Override
    public Component liveComponent() {
        if (text == null || System.currentTimeMillis() >= expiryMs) {
            return null;
        }
        // Tied to the per-class "Enable guide" switch — hidden when the local class has its guide off.
        if (!PeekConfig.get().forClass(SkyblockClient.dungeon().localClass()).enabled) {
            return null;
        }
        return text;
    }

    @Override
    public int color() {
        return 0xFFFFFFFF;   // white, like a vanilla title
    }
}
