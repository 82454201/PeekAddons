package org.peekaddons.skyblock.client.data

/**
 * Gson POJO for `config/peekaddons/goldor.json` — the Goldor terminal phase's objectives, defined once and
 * **assigned to classes per objective**, replacing per-class `BOSS_GOLDOR` blocks in the class files.
 *
 * `sections` is keyed by section order (`"0"` = always visible, like a class file's `sections`). Each
 * section lists its [Section.terminals], [Section.devices] and [Section.levers] — spot-shaped objects (same
 * fields as a class-file spot) plus a `classes` list naming who runs each one; an objective with no classes
 * is placed but shown to nobody until assigned. [Section.paths] are chevron ribbons with the same `classes`
 * gate; [Section.labels] are shared in-world text, shown to every class.
 *
 * ```json
 * {
 *   "sections": {
 *     "1": {
 *       "terminals": [ { "label": "Terminal 4", "pos": [90, 122, 101], "classes": ["Mage"] } ],
 *       "levers":    [ { "label": "Left lever", "pos": [106, 124, 113], "classes": ["Archer"] } ]
 *     }
 *   }
 * }
 * ```
 *
 * Compiled by [RouteData.compileGoldor] into each assigned class's `BOSS_GOLDOR` routes.
 */
class GoldorData {

    @JvmField var sections: Map<String, Section> = emptyMap()

    class Section {
        @JvmField var terminals: List<Objective> = emptyList()
        @JvmField var devices: List<Objective> = emptyList()
        @JvmField var levers: List<Objective> = emptyList()
        @JvmField var paths: List<AssignedPath> = emptyList()
        @JvmField var labels: List<JSONData.LabelData> = emptyList()
    }

    /** A spot-shaped objective (label/pos/icon/trigger/…) plus the classes assigned to run it. */
    class Objective : JSONData.SpotData() {
        @JvmField var classes: List<String> = emptyList()
    }

    /** A chevron-ribbon path plus the classes it draws for. */
    class AssignedPath : JSONData.PathData() {
        @JvmField var classes: List<String> = emptyList()
    }
}
