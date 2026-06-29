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

    public static final class Pos {
        public float x, y, scale = 1.0f;

        public Pos() {}

        public Pos(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public Pos(float x, float y, float scale) {
            this.x = x;
            this.y = y;
            this.scale = scale;
        }

        // Helper methods (inline-friendly)
        public void set(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public void set(float x, float y, float scale) {
            this.x = x;
            this.y = y;
            this.scale = scale;
        }

        public void add(float dx, float dy) {
            this.x += dx;
            this.y += dy;
        }
    }

    /** Widget centers keyed by widget id. Absent widgets fall back to their built-in default. */
    public Map<String, Pos> widgets = new HashMap<>();

    /** The stored position for a widget, seeding the given default the first time it's asked for. */
    public Pos positionOr(String id, float defaultX, float defaultY) {
        return widgets.computeIfAbsent(id, k -> new Pos(defaultX, defaultY));
    }
}
