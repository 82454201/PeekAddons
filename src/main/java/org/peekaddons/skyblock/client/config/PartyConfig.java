package org.peekaddons.skyblock.client.config;

/**
 * Party-wide settings (not tied to one class) shown under the dashboard's "Party" category.
 * Serialized to JSON by Gson as part of {@link PeekConfig}.
 *
 * <p>These describe how the <i>party</i> has divided up shared work, so a class's own route can adapt
 * to what teammates are covering — e.g. {@link #berserkerI4} changes which Goldor terminals the Mage
 * is guided to.
 */
public final class PartyConfig {

    /**
     * Whether the Berserker is handling the "i4" assignment in the Goldor terminal phase. When on,
     * the Mage is guided to terminals 4 and 3 in Side 1 (otherwise the Mage gets no Goldor route).
     */
    public boolean berserkerI4 = false;

    /** Whether the party is running the Simon Says Camp (SSC) strategy. */
    public boolean ssc = false;

    // greenToYellow / purpleToYellow are a mutually exclusive pair (the dashboard enforces it): enabling
    // one turns the other off, so exactly one is always active. They pick which color routes to yellow.

    /** Route Green to Yellow. Opposite of {@link #purpleToYellow}. */
    public boolean greenToYellow = true;

    /** Route Purple to Yellow. Opposite of {@link #greenToYellow}. */
    public boolean purpleToYellow = false;
}
