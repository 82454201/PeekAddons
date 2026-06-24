package org.peekaddons.skyblock.client.config;

/**
 * Which Goldor-phase terminal this class should be guided to. {@link #AUTO} lets the mod assign
 * based on party composition; the numbered values pin a specific terminal.
 */
public enum TerminalAssignment {
    AUTO("Auto"),
    ONE("Terminal 1"),
    TWO("Terminal 2"),
    THREE("Terminal 3"),
    FOUR("Terminal 4"),
    NONE("None");

    private final String label;

    TerminalAssignment(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public TerminalAssignment next() {
        TerminalAssignment[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
