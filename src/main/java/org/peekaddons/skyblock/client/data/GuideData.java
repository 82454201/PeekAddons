package org.peekaddons.skyblock.client.data;

import java.util.List;
import java.util.Map;

/**
 * Editable text content for the Guide HUD widget, loaded from {@code config/peekaddons/guide.json} by
 * {@link F7DataLoader}. Messages are grouped by category; each message is a list of styled
 * {@link F7Data.PartData} runs, so wording <em>and</em> color/bold are editable without a rebuild.
 *
 * <ul>
 *   <li>{@code samples} — plain strings {@code /pa dev guide} cycles through for singleplayer testing.</li>
 *   <li>{@code triggerMessages} — shown when a waypoint/CORE trigger fires (referenced by key from
 *       {@link F7Data.TriggerData#message}, e.g. {@code "bonzoJump"}, {@code "goToCore"}).</li>
 *   <li>{@code timedMessages} — shown {@code atSec} into a phase (the callouts; referenced by key from
 *       {@link F7Data.CalloutData#message}, e.g. {@code "dpsMaxorBeam"}).</li>
 * </ul>
 */
public final class GuideData {
    public List<String> samples = List.of();
    public Map<String, List<F7Data.PartData>> triggerMessages = Map.of();
    public Map<String, List<F7Data.PartData>> timedMessages = Map.of();
}
