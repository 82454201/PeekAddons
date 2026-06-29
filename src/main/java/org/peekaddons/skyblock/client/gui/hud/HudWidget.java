package org.peekaddons.skyblock.client.gui.hud;

import net.minecraft.network.chat.Component;

/**
 * One movable on-screen HUD element (e.g. the "Early Enter 2" countdown). A widget supplies the text to
 * draw — {@link #liveText()} for the real HUD (or {@code null} to stay hidden) and {@link #sampleText()}
 * for the {@code /pa hud} editor, where it must always be visible so it can be dragged. Its position is
 * stored in {@link org.peekaddons.skyblock.client.config.HudConfig} under {@link #id()}, defaulting to
 * {@link #defaultX()}/{@link #defaultY()} (normalized screen center).
 *
 * <p>Most widgets draw plain {@link #liveText()}; a widget that needs colored/bold text overrides
 * {@link #liveComponent()} to return a formatted {@link Component} instead (see {@link GuideWidget}).
 */
public abstract class HudWidget {

    private final String id;
    private final String name;
    private final float defaultX;
    private final float defaultY;

    protected HudWidget(String id, String name, float defaultX, float defaultY) {
        this.id = id;
        this.name = name;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    /** Default center X, normalized to the screen width (0..1). */
    public float defaultX() {
        return defaultX;
    }

    /** Default center Y, normalized to the screen height (0..1). */
    public float defaultY() {
        return defaultY;
    }

    /** The text to draw on the live HUD right now, or {@code null} when the widget should stay hidden. */
    public abstract String liveText();

    /**
     * The formatted text to draw on the live HUD right now, or {@code null} to stay hidden. Defaults to
     * {@link #liveText()} wrapped as a plain literal; override for colored/bold text.
     */
    public Component liveComponent() {
        String text = liveText();
        return text == null ? null : Component.literal(text);
    }

    /** Placeholder text shown in the {@code /pa hud} editor so the widget is always positionable. */
    public abstract String sampleText();

    /** Text color (packed ARGB). */
    public int color() {
        return 0xFFFFD23F;
    }
}
