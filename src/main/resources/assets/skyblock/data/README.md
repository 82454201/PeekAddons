# F7 waypoint data — file & object reference

This folder holds the editable F7/M7 boss data. There is **one file per class** —
`archer.json`, `berserker.json`, `healer.json`, `mage.json`, `tank.json` — plus the shared
`guide.json` (Guide-widget text), `partychat.json` (party-chat message templates), `routes.json`
(the routes and their elements), `goldor.json` (the terminal phase's objectives, assigned to
classes), `countdowns.json` (HUD countdown widgets), `nicks.json` (decorated player nicks), and
`theme.json` (dashboard appearance).

On first launch each file is copied to `config/peekaddons/<name>.json`; **that copy is what the game
reads and what you edit**. Re-read your edits live with `/pa reload` (or `/pa dev fullreload` to
overwrite the config copies from these bundled defaults).

The dashboard's saved state lives beside them in **`config/peekaddons/config/`** — one
`<class>_config.json` per class (e.g. `mage_config.json`: every toggle and customization made in
that class's panel), auto-written on every dashboard change; global settings (sliders, callouts,
HUD positions) stay in `config/peekaddons.json`. These are state, not data — they have no bundled
defaults and `fullreload` leaves them alone. That whole Classes state can also be shared as a single
file: see [Presets](#presets-shareable-classes-setups).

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
by tracer lines in list order (the "tracer chain"). Chains stay **inside a route**: a route's spots
chain together, the class's own untagged spots chain together, and no line ever crosses between
routes.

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
| `followsCountdown` | string, optional | The **name of a [`countdowns.json`](#countdownsjson-hud-countdown-widgets) countdown**: the tint follows its state — configured color before it starts, red while it runs, green once it has ended. Omit for a plain block. |
| `mechanic` | string, optional | See gates above. |

```jsonc
{ "from": [58, 120, 122], "to": [58, 121, 117], "mechanic": "coring" }
{ "from": [95, 121, 122], "to": [95, 122, 124], "followsCountdown": "ee2" }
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
widget `atSec` into the phase. In a class file it always fires; written in a
[`routes.json`](#routesjson-routes) route body it fires only while the class runs that route (see
also the route-level `"guide"` shorthand there).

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
          "dbBlocks": [ { "from": [95, 121, 122], "to": [95, 122, 124], "followsCountdown": "ee2" } ]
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

A **`mechanics`** map lives **inside a section** (keyed by route) and nests the elements that
route owns. Those children are gated by **both** the section they're in **and** the route — hidden
unless the local class has that route enabled.

**Routes are defined by [`routes.json`](#routesjson-routes) alone** — there is no list in code. A
route exists by having a key in that file; the dashboard shows a toggle for every one, for every
class, in file order. A `mechanic` tag (or `mechanics` map key) that names no routes.json route is
**ungoverned**: it warns in the log and the element shows unconditionally. Route names are matched
case-insensitively ignoring `_`/`-`/spaces (so `earlyEnter2`, `EARLY_ENTER_2`, and any declared
alias like `ee2` all resolve to the same route — older saved configs keep working).

See the [`sections`](#sections-goldor-only) example above: Early Enter 2 lives in section `"1"`'s
`mechanics`, and Coring in section `"2"`'s. For a route that shouldn't be tied to a section, put it
under section `"0"` (always visible) — it's then gated by the toggle alone.

The **`ssc`** route (camping the Simon Says device so the healer can leap to you) owns its device
spot — with its `sscTrigger` guide message and `atSSC` party-chat callout — in `routes.json` the
same way, announces itself when its phase starts (`"guide": "sscStart"`), and starts off
(`"defaultOn": false`): whoever camps SS toggles it on, whatever class they run.

The last six are the **Maxor crystal routes** — the three ways up to a crystal (the Bonzo-staff
jump, Jerrychine-gun climbing, Spring Boots), each placed per side, so left and right are separate
routes. Both Bonzo routes own their whole element set (lava pool → jump → crystal → podium) in
`routes.json`; every class sees all six toggles and picks its way (and side) by toggling. All six
start **off** (`"defaultOn": false`) so each player opts into their way up. The Jerrychine and
Spring Boots routes are declared but have no elements yet — write them into the route object the
same way.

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

Referenced from a spot's `trigger` (in a class file, or in a route's own elements — the bundled
`ssc` route in [`routes.json`](#routesjson-routes) uses this one):

```jsonc
"trigger": { "guide": "ssc", "partyChat": "atSSC" }
```

---

## `nicks.json` (decorated player nicks)

A flat map of **player name → `§`-coded replacement**. Wherever a rendered line contains the name as a
whole word — the in-world name tag (Hypixel's armor-stand stand-ins included) and the tab list — the
decorated version is spliced over just the name, so rank prefixes and class suffixes around it survive.
Purely client-side: only players running the mod see it.

Values take the vanilla codes (`§0`–`§f`, `§k`–`§o`, `§r`) plus the `§x§R§R§G§G§B§B` hex form, so
per-character gradients work; a color code resets the modifiers, exactly like chat.

```jsonc
{
  "Peek82454201": "§x§2§A§9§2§5§9§l§oP§x§3§D§9§3§5§2§l§oe…"
}
```

---

## `routes.json` (routes)

**The route roster.** Every key in this file defines a route — keys are free-form (`"earlyEnter2"`,
`"myNewStrat"`, …), and adding a key is all it takes to add a route: no code change, no rebuild.
Each route declares **where it shows**: `bosses` lists the boss phases (multiple entries fine;
`"GOLDOR"` and `"BOSS_GOLDOR"` both parse). There is **no class assignment**: every class gets a
dashboard toggle for every route and opts in or out itself, so any class can try any route. A
class's config file (`config/peekaddons/config/<class>_config.json`) lists exactly the routes that
class has enabled — anything not listed is off, so new routes never need config entries until
someone turns them on.

Optional metadata per route: `"name"` sets the dashboard toggle label (omitted, it's derived from
the key — `"earlyEnter2"` → "Early Enter 2"); `"aliases"` lists extra tokens that resolve to the
route wherever a route name is accepted (element tags, presets, countdown `route` gates);
`"defaultOn": false` keeps the route out of the pre-enabled set a **brand-new** class config starts
with (on a shared name, one member's `false` keeps the whole toggle off); `"guide"` names a
[`guide.json`](#guidejson) `timedMessages` key shown on the Guide widget the moment one of the
route's `bosses` phases starts — shorthand for a [`callouts`](#callouts) entry at `atSec` 0. Both
it and any `callouts` list written in a route body fire only for classes running the route (the
dashboard toggle), unlike a class file's own callouts, which are never gated.

**Keys that share a display name are one route.** Names match like any route token
(case-insensitive, `_`/`-`/spaces ignored), and the dashboard shows a **single toggle** — labeled
with the shared name, at the first member's position in the file — that gates every member's
elements at once. Each member still declares its own `bosses` and its own elements, which show only
in that member's phases, so one strat can be split across keys (say, a setup spot in one boss and a
trigger spot in another) and still ride one switch. Element tags, presets, and countdown gates may
name the shared name or any member key — they all resolve to the same toggle. A route may also carry its **own elements**, written directly in the route object with the
same shape as a phase body (`spots`/`paths`/`dbBlocks`/`labels`, flat or nested in `sections`) —
they are defined once and drawn, in the route's phases, for whichever classes have the toggle on:

```jsonc
{
  "earlyEnter2": {
    "aliases": ["ee2"],
    "bosses": ["GOLDOR"],
    "sections": {
      "1": {
        "spots":    [ { "label": "Early Enter 2", "pos": [95,121,121], "untilSec": 10 } ],
        "dbBlocks": [ { "from": [95,121,122], "to": [95,122,124], "followsCountdown": "ee2" } ]
      }
    }
  },
  "coring": { "name": "Coring", "bosses": ["GOLDOR"] }
}
```

Effects: route elements (and any class-file element still tagged with the route's mechanic) draw
only in the listed phases and only while the class's own toggle for the route is on (plus the
section gate); the dashboard's **Routes** section shows a toggle for **every** route in every
class's panel; a [`countdowns.json`](#countdownsjson-hud-countdown-widgets) countdown whose `route`
names the route only shows its widget while that toggle is on. A mechanic with **no** entry here is
ungoverned — its tagged elements show wherever they're placed. Unknown route keys/bosses warn in
the log and are dropped; route `callouts` are ignored (timed callouts stay per class file).

## `goldor.json` (terminal-phase assignments)

The Goldor terminal phase's objectives, defined **once** and **assigned to classes per objective**
— this replaces per-class `BOSS_GOLDOR` blocks in the class files, so re-assigning a terminal is a
one-line edit here instead of moving elements between files.

`sections` is keyed by section order exactly like a class file's
[`sections`](#sections-goldor-only) (`"0"` = always visible; the section gate applies). Each
section can list:

| Key | Shape | Meaning |
|---|---|---|
| `terminals`, `devices`, `levers` | [spot](#spots) fields + `classes` | An objective waypoint; drawn only for the classes listed in `classes`. An empty/missing `classes` means **nobody sees it** until assigned. The three keys are equivalent groupings — use whichever matches the object. |
| `paths` | [path](#paths) fields + `classes` | An approach chevron ribbon, drawn only for its `classes`. |
| `labels` | [label](#labels) fields | Shared in-world text, shown to **every** class. |

Objectives are walked section by section (numeric order), so each class's tracer chain follows the
fight; unknown class names warn in the log and are dropped.

The dashboard's **Goldor** category visualizes this file: a progression line split into the four
sections, each section's terminals drawn as numbered squares in the assigned class's currently
picked waypoint color, its devices/levers as a tree list beneath the section number (unassigned
objectives gray), and a class-color legend underneath. **Edit** switches the panel into edit mode —
clicking a square cycles that objective class-to-class — and **Save** writes the new `classes`
lists back into this file. Presets can rewrite the assignments too, via their
[`goldor` block](#presets-shareable-classes-setups).

```jsonc
{
  "sections": {
    "0": { "labels": [ { "text": "CORE", "pos": [58, 122, 122] } ] },
    "1": {
      "terminals": [ { "label": "Terminal 4", "pos": [90, 122, 101], "classes": ["Mage"] } ],
      "levers":    [ { "label": "Left lever", "pos": [106, 124, 113], "classes": ["Archer"] } ],
      "paths":     [ { "classes": ["Tank"], "points": [[110, 119, 79], [110, 113, 73]] } ]
    }
  }
}
```

(A class file can still carry extra `BOSS_GOLDOR` content of its own — anything here is overlaid on
top. Route content like Early Enter 2 or Coring stays in [`routes.json`](#routesjson-routes).)

## `countdowns.json` (HUD countdown widgets)

Defines **countdown HUD widgets** without a rebuild: each top-level key is one widget, holding a
`countdown` object. The widget shows `TEXT: 9.4s` counting down, color-coded by time left (green >
66%, yellow > 33%, else red), and stays hidden until its countdown starts. The **key is the widget
id**: its position is saved under it (drag it in `/pa hud`, where every entry appears
automatically), so renaming a key forgets its saved position.

```jsonc
{
  "ee2": {
    "countdown": { "text": "EARLY ENTER 2", "time": 10, "type": "seconds",
                   "startWhen": "TERMINALS", "route": "earlyEnter2" }
  },
  "thunder": {
    "countdown": { "text": "THUNDER", "time": 28, "type": "seconds", "startWhen": "STORM" }
  }
}
```

A db-block connects to a countdown by writing its key in
[`followsCountdown`](#dbblocks) — the block's tint then follows that countdown's state.

### `countdown`

| Field | Type | Meaning |
|---|---|---|
| `time` | number | The duration, in the unit set by `type`. Fractional is fine (`4.75`). |
| `text` | string | The label drawn next to the seconds counting down. Defaults to the key. |
| `type` | `"seconds"` (default) or `"tick"` | The unit of `time`: real seconds (20 server ticks each) or raw server ticks. Either way the countdown is decremented once per **server** tick, so it stays in lockstep with the server clock even when its TPS dips. |
| `startWhen` | string | The phase that starts (and restarts) it — one of the values below. |
| `route` | string, optional | A [`routes.json`](#routesjson-routes) route key: the widget then shows only while the local class has that route's dashboard toggle on. The countdown itself still runs (a `followsCountdown` db-block keeps working); only the widget is gated. |

### `startWhen` phases

Every phase a countdown can start from. These are the boundaries Odin's **Time Split** module uses,
so they are finer-grained than the class-file phase keys in one spot: the Goldor phase is split into
`TERMINALS` (the phase opens) and `GOLDOR` (terminals done, core opening).

| Value | Starts when | Chat trigger | Also accepted |
|---|---|---|---|
| `DUNGEON_START` | the run begins | Mort greets the party as the entrance opens | `START` |
| `MAXOR` | Maxor's phase begins | first `[BOSS] Maxor:` line | `BOSS_MAXOR` |
| `STORM` | Storm's phase begins | `[BOSS] Storm: Pathetic Maxor, just like expected.` | `BOSS_STORM` |
| `TERMINALS` | Goldor terminals begin | `[BOSS] Goldor: Who dares trespass into my domain?` | `TERMS`, `BOSS_GOLDOR` |
| `GOLDOR` | terminals done | `The Core entrance is opening!` | `CORE_OPENING`, `CORE` |
| `NECRON` | Necron's phase begins | first `[BOSS] Necron:` line | `BOSS_NECRON` |
| `DRAGONS` | the M7 dragons spawn | `[BOSS] Necron: All this for nothing` / Wither King | `WITHER_KING`, `BOSS_DRAGONS` |

Values are case-insensitive. An unknown `startWhen`, a missing `countdown` object, or a
non-positive `time` drops the entry with a warning in the log.

The bundled default defines `ee2` (10s from the terminals opening, gated by the `earlyEnter2`
route, followed by its db-block) and `thunder` (28s from Storm's spawn to the Thunder Strike).
Only PY stays built in — it starts on a mid-phase boss shout rather than a phase, which
`startWhen` can't express.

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

## Presets (shareable Classes setups)

The dashboard's **Presets** category lists every `.json` in **`config/peekaddons/presets/`** — one
file per preset, shown by its `title` and `author` with an **Apply** button. Applying replaces the
Classes state per class the preset mentions (enable, waypoint color, boss toggles, route toggles);
classes it doesn't mention are left untouched. Files dropped into the folder appear the next time
the category is opened — no reload needed.

Make one with **`/pa preset export <title>`** (writes your current class setup, authored under your
IGN), or by hand — each class block is exactly the shape of a `config/<class>_config.json`:

```jsonc
{
  "title": "EE2 speedrun",
  "author": "Steve",
  "classes": {
    "MAGE":   { "enabled": true, "color": "AQUA",  "hiddenPhases": [], "enabledRoutes": ["earlyEnter2"] },
    "ARCHER": { "enabled": true, "color": "GREEN", "hiddenPhases": ["BOSS_MAXOR"], "enabledRoutes": ["leftBonzoJump"] }
  }
}
```

A preset may also carry a **`goldor`** block — section order → objective label → class name(s) —
which rewrites the matching `classes` lists in [`goldor.json`](#goldorjson-terminal-phase-assignments)
when applied. Exports include your current assignments automatically:

```jsonc
"goldor": { "1": { "Terminal 3": "Healer", "Right lever": ["Archer"] } }
```

Names are forgiving (case-insensitive, usual aliases): classes accept `"mage"`, colors the name or
label, phases the short or full key (`"MAXOR"`/`"BOSS_MAXOR"`), routes any routes.json key or alias
ignoring `_`/`-`/spaces (`"earlyEnter2"`/`"EARLY_ENTER_2"`/`"ee2"`; the older `enabledMechanics`
list key still loads). Anything unknown is skipped with a log warning instead of failing the whole
preset.

Color keys: `screenDim`, `windowBg`, `titleBarBg`, `sidebarBg`, `panelBg`, `topbarBg`, `rowBg`,
`rowBgHover`, `headerBg`, `accent`, `accentDim`, `text`, `textMuted`, `toggleOff`, `toggleKnob`,
`divider`, `treeLine`, `watermark`.

Layout keys: `panelWidth`, `panelHeight`, `titleHeight`, `sidebarWidth`, `topbarHeight`, `rowStep`,
`headerHeight`, `headerGap`, `calloutLabelWidth`, `treeIndent`, `cornerRadius` (0 = sharp),
`toggleWidth`, `toggleHeight`, `fontSize`, `watermarkSize`.

```jsonc
{ "colors": { "accent": "#B36AE2" }, "layout": { "panelWidth": 420 } }
```
