# F7 waypoint data — file & object reference

This folder holds the editable F7/M7 boss data. There is **one file per class** —
`archer.json`, `berserker.json`, `healer.json`, `mage.json`, `tank.json` — plus the shared
`guide.json` (Guide-widget text), `partychat.json` (party-chat message templates), `routes.json`
(which classes run each route, and where), and `theme.json` (dashboard appearance).

On first launch each file is copied to `config/peekaddons/<name>.json`; **that copy is what the game
reads and what you edit**. Re-read your edits live with `/pa reload` (or `/pa dev fullreload` to
overwrite the config copies from these bundled defaults).

Coordinates are Minecraft block coords `[x, y, z]` (integers).

---

## File shape

```jsonc
{
  "phases": {
    "BOSS_MAXOR": { /* elements, flat */ },
    "BOSS_GOLDOR": {
      "sections": {
        "1": {
          /* elements shown in section 1 */
          "mechanics": { /* elements gated by section 1 AND a mechanic toggle */ }
        }
      }
    }
  }
}
```

Each key under `"phases"` is a **boss phase**. A phase lists its elements **flat**
(`spots`, `paths`, `dbBlocks`, `labels`, `callouts` — ungated) or, for `BOSS_GOLDOR`, nested in
[`sections`](#sections-goldor-only) (section gate). A section can further nest a
[`mechanics`](#mechanics) map, adding a dashboard-toggle gate on top of the section.

| Phase key | Boss |
|---|---|
| `BOSS_MAXOR` | Maxor |
| `BOSS_STORM` | Storm |
| `BOSS_GOLDOR` | Goldor (terminals) |
| `BOSS_NECRON` | Necron |

A **combined key** shares one block of data across several phases, e.g.
`"BOSS_MAXOR,BOSS_STORM": { … }`. A single-phase key of the same name overrides it field-by-field.

---

## Elements

Every element below can carry two optional **gates**, both expressed by *where* the element is nested
(no `"section"`/`"mechanic"` field to write by hand):

- **section membership** — Goldor only, nest under a [`sections`](#sections-goldor-only) map. Ungated
  elements just sit in the plain top-level lists.
- **mechanic** — nest under a [`mechanics`](#mechanics) map *inside a section*. It's then gated by both
  that section and the mechanic's dashboard toggle (hidden unless the local class enables the mechanic).

### `spots`

A destination **waypoint** (a beacon/marker you path to). Spots in a phase are linked head-to-tail
by tracer lines in list order (the "tracer chain").

| Field | Type | Meaning |
|---|---|---|
| `label` | string | Text drawn at the waypoint. |
| `pos` | `[x,y,z]` **or** `[[x,y,z],[x,y,z]]` | A single block, or a vertex **pair** — the marker sits at the first vertex and its icon spans to the second (icon grows the further apart they are). |
| `tracer` | bool (default `true`) | `false` = this spot neither gives nor receives tracer-chain lines. |
| `icon` | string, optional | An [icon name](#icons) drawn on the marker. |
| `fromSec` / `untilSec` | int, optional | Time window in seconds into the phase; outside it the spot is hidden. Omit = whole phase. |
| `trigger` | object, optional | A proximity [`trigger`](#trigger-nested-in-a-spot). |
| `mechanic` | string, optional | See gates above. |

```jsonc
{ "label": "Left Bonzo jump", "pos": [87, 243, 30], "tracer": true, "icon": "BLAZE_ROD",
  "trigger": { "guide": "bonzoJump" } }

// vertex-pair form (icon spans the two points):
{ "label": "Arrows Device", "pos": [[-1, 120, 76], [3, 120, 78]], "tracer": true }
```

### `paths`

A standalone **animated chevron ribbon** through a list of points, drawn in the class color. A peer
of a spot (its own coordinates, not attached to a spot).

| Field | Type | Meaning |
|---|---|---|
| `points` | `[[x,y,z], …]` (2+) | Ordered vertices, start → end. |
| `mechanic` | string, optional | See gates above. |

```jsonc
{ "points": [[110, 119, 79], [110, 113, 73]] }
```

### `dbBlocks`

**Dungeon Breaker block highlights** — an inclusive box of blocks to mine, tinted the configured
db-block color.

| Field | Type | Meaning |
|---|---|---|
| `from` | `[x,y,z]` | One corner (inclusive). |
| `to` | `[x,y,z]` | Opposite corner (inclusive). |
| `followsCountdown` | bool (default `false`) | Tint follows a countdown: configured color before it starts, red while running, green once ended (only Early Enter 2 has one). |
| `mechanic` | string, optional | See gates above. |

```jsonc
{ "from": [58, 120, 122], "to": [58, 121, 117], "mechanic": "coring" }
```

### `labels`

Floating **in-world text** at a block position (no beacon, no tracer).

| Field | Type | Meaning |
|---|---|---|
| `text` | string | The text to draw. |
| `pos` | `[x,y,z]` | Where to anchor it. |
| `mechanic` | string, optional | See gates above. |

```jsonc
{ "text": "CORE", "pos": [58, 122, 122] }
```

### `callouts`

A **timed Guide message** — not a placed object, but phase-scoped guidance. Shown on the Guide HUD
widget `atSec` into the phase.

| Field | Type | Meaning |
|---|---|---|
| `guide` | string | Key into [`guide.json`](#guidejson) `timedMessages`. |
| `atSec` | int | Seconds into the phase to show it. |

```jsonc
{ "guide": "dpsMaxorBeam", "atSec": 20 }
```

### `trigger` (nested in a spot)

A one-shot cue that fires when the player enters the spot's box, **only while that spot is on the
local player's own route**. Provide either a `guide` key or inline `parts`.

| Field | Type | Meaning |
|---|---|---|
| `guide` | string, optional | Key into [`guide.json`](#guidejson) `triggerMessages` (the on-screen Guide text). |
| `parts` | `[{ "text", "color", "bold" }]`, optional | Inline Guide message when no `guide` key is used. `color` is a Minecraft `ChatFormatting` name (e.g. `"RED"`); `bold` defaults `false`. |
| `partyChat` | string, optional | Key into [`partychat.json`](#partychatjson); its text is auto-sent to party chat as `/pc <text>` on reaching the spot. |

Party-chat sends (`partyChat`) are toggleable and editable per-spot in the dashboard.

```jsonc
"trigger": { "guide": "ssc", "partyChat": "atSSC" }

// inline parts for the Guide message, no keys:
"trigger": { "parts": [ { "text": "Use " }, { "text": "BONZO STAFF", "color": "RED", "bold": true }, { "text": " to jump" } ] }
```

### `sections` (Goldor only)

Replaces the flat lists in `BOSS_GOLDOR`. An **object keyed by section order**: `"0"` is *always*
visible (ungated); `"1".."n"` are the gated sections, each shown **only while it is the current
section** — a section's elements appear when you reach it and disappear once you pass it. The cursor
advances on Hypixel's `"The gate has been destroyed!"` chat line (and the core entrance opening).

Keys are the order, so gaps are fine — a class only lists the sections it actually has elements in.
Each section value holds the same element lists (`spots`, `paths`, `dbBlocks`, `labels`), and may also
hold a [`mechanics`](#mechanics) map to gate some of its children on a dashboard toggle as well.

```jsonc
"BOSS_GOLDOR": {
  "sections": {
    "0": { "labels": [ { "text": "CORE", "pos": [58, 122, 122] } ] },   // always on
    "1": {
      "spots": [ { "label": "Terminal 4", "pos": [90, 122, 101], "tracer": true } ],
      "mechanics": {                                                    // section 1 + toggle
        "earlyEnter2": {
          "spots":    [ { "label": "Early Enter 2", "pos": [95, 121, 121], "untilSec": 10, "tracer": false } ],
          "dbBlocks": [ { "from": [95, 121, 122], "to": [95, 122, 124], "followsCountdown": true } ]
        }
      }
    },
    "2": {
      "spots": [ { "label": "Terminal 2", "pos": [59, 120, 124], "tracer": true } ],
      "mechanics": { "coring": { "dbBlocks": [ { "from": [58, 120, 122], "to": [58, 121, 117] } ] } }
    }
  }
}
```

---

## Reference tables

### Icons

| Name | Sprite |
|---|---|
| `JUMP_BOOST` | Jump Boost effect |
| `BLAZE_ROD` | Blaze Rod item |
| `HASTE` | Haste effect |
| `SPEED` | Speed effect |

### Mechanics

A **`mechanics`** map lives **inside a section** (keyed by mechanic) and nests the elements that
mechanic owns. Those children are gated by **both** the section they're in **and** the mechanic — hidden
unless the local class has that mechanic enabled. A class's dashboard panel **automatically shows a
toggle for each mechanic its own files use**.

| Key | Dashboard name |
|---|---|
| `earlyEnter2` | Early Enter 2 |
| `earlyEnter3` | Early Enter 3 |
| `coring` | Coring |

See the [`sections`](#sections-goldor-only) example above: Early Enter 2 lives in section `"1"`'s
`mechanics`, and Coring in section `"2"`'s. For a mechanic that shouldn't be tied to a section, put it
under section `"0"` (always visible) — it's then gated by the toggle alone.

---

## `partychat.json` (party-chat messages)

A flat map of **key → message text**. A spot's [`trigger`](#trigger-nested-in-a-spot) names one via
`partyChat`, and the mod sends that text as `/pc <text>` to party chat when the player reaches the
spot. Editing the message here changes it everywhere it's referenced.

A callout only exists when the key is **both** defined here **and** referenced by a trigger: a
trigger naming a key that has no entry here is dropped with a warning in the log (nothing is sent,
and it does not appear in the dashboard's Callouts tab); an entry here that no trigger references
is simply unused.

```jsonc
{
  "atSSC": "@Healer I'm at Simon Says!"
}
```

Referenced from a class file:

```jsonc
"trigger": { "guide": "ssc", "partyChat": "atSSC" }
```

(Routes like Early Enter 2 are **not** a separate file — they live in each class's own JSON as normal
elements tagged with a [mechanic](#mechanics).)

---

## `routes.json` (route assignments)

Declares each route — keyed by its [mechanic](#mechanics) token (`"earlyEnter2"`, `"ee2"`, …) —
and **who runs it, where**: `classes` lists the dungeon classes assigned to the route, `bosses`
the boss phases it shows in (both accept multiple entries; `"GOLDOR"` and `"BOSS_GOLDOR"` both
parse). A route may also carry its **own elements**, written directly in the route object with the
same shape as a phase body (`spots`/`paths`/`dbBlocks`/`labels`, flat or nested in `sections`) —
they are defined once and drawn for every assigned class in every assigned phase, so shared routes
aren't duplicated across class files:

```jsonc
{
  "earlyEnter2": {
    "classes": ["Archer", "Mage"],
    "bosses": ["GOLDOR"],
    "sections": {
      "1": {
        "spots":    [ { "label": "Early Enter 2", "pos": [95,121,121], "untilSec": 10 } ],
        "dbBlocks": [ { "from": [95,121,122], "to": [95,122,124], "followsCountdown": true } ]
      }
    }
  },
  "coring": { "classes": ["Mage"], "bosses": ["GOLDOR"] }
}
```

Effects: route elements (and any class-file element still tagged with the route's mechanic) draw
only for the listed classes in the listed phases, on top of the section gate and the per-class
dashboard toggle; the dashboard's **Routes** section shows a toggle for exactly the routes assigned
to that class; the EE2 countdown widget only shows for assigned classes. A mechanic with **no**
entry here is ungoverned — its tagged elements show wherever they're placed. Unknown route
keys/classes/bosses warn in the log and are dropped; route `callouts` are ignored (timed callouts
stay per class file).

## `guide.json` (Guide-widget text)

Reusable, styled message strings referenced by key.

| Section | Referenced by |
|---|---|
| `triggerMessages` | a spot's [`trigger`](#trigger-nested-in-a-spot) `guide` |
| `timedMessages` | a [`callout`](#callouts) `guide` |

Each entry is a list of styled runs — `{ "text", "color", "bold" }` — so wording *and* color are
editable without a rebuild.

```jsonc
"bonzoJump": [
  { "text": "Use " },
  { "text": "BONZO STAFF", "color": "RED", "bold": true },
  { "text": " to jump" }
]
```

## `theme.json` (dashboard appearance)

Skins the `/pa` dashboard without a rebuild: edit → `/pa reload` → reopen (P). Or iterate without
the game at all: `./gradlew dashboardPreview` opens the real dashboard in a bare GLFW window
reading the same `run/config/peekaddons` files, and **auto-reloads the moment you save** any JSON
there (**R** forces a reload, **+/-** changes the preview scale, **Esc** quits). Both maps are
optional and partial — a missing key keeps the built-in dark default, and deleting an entry
restores it on the next reload. The bundled default lists every supported key with its stock value.

| Map | Values |
|---|---|
| `colors` | `#RRGGBB` (opaque) or `#AARRGGBB` hex strings |
| `layout` | GUI-scaled pixels (`fontSize` may be fractional) |

Color keys: `screenDim`, `windowBg`, `titleBarBg`, `sidebarBg`, `panelBg`, `topbarBg`, `rowBg`,
`rowBgHover`, `headerBg`, `accent`, `accentDim`, `text`, `textMuted`, `toggleOff`, `toggleKnob`,
`divider`, `closeHover`, `treeLine`, `watermark`.

Layout keys: `panelWidth`, `panelHeight`, `titleHeight`, `sidebarWidth`, `topbarHeight`, `rowStep`,
`headerHeight`, `headerGap`, `calloutLabelWidth`, `treeIndent`, `cornerRadius` (0 = sharp),
`toggleWidth`, `toggleHeight`, `fontSize`, `watermarkSize`.

```jsonc
{ "colors": { "accent": "#B36AE2" }, "layout": { "panelWidth": 420 } }
```
