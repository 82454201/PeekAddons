package org.peekaddons.skyblock.client.config;

import java.util.HashMap;
import java.util.Map;

/**
 * Positions of the movable on-screen HUD widgets (e.g. the "Early Enter 2" countdown), edited via
 * {@code /pa hud}. Serialized to JSON by Gson as part of {@link PeekConfig}.
 *
 * <p>Each position is the widget's <b>center</b>, stored normalized to the screen ({@code 0..1} of the
 * GUI-scaled width/height) so a widget keeps its relative spot across resolutions and GUI scales.
 */
public final class HudConfig {

    /** A normalized screen position (0..1, the center point of a widget) plus a size multiplier. */
    public static final class Pos {
        public float x;
        public float y;
        /** Size multiplier (1.0 = default), adjusted with the scroll wheel in the {@code /pa hud} editor. */
        public float scale = 1.0f;

        public Pos() {
        }

        public Pos(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    /** Widget centers keyed by widget id. Absent widgets fall back to their built-in default. */
    public Map<String, Pos> widgets = new HashMap<>();

    /** The stored position for a widget, seeding the given default the first time it's asked for. */
    public Pos positionOr(String id, float defaultX, float defaultY) {
        return widgets.computeIfAbsent(id, k -> new Pos(defaultX, defaultY));
    }
}
