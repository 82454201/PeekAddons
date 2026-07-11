# PeekAddons

A client-side Fabric mod for Hypixel SkyBlock that guides you through the **F7/M7 boss fight**
(Necron / the Wither King). It draws per-class waypoints, tracer routes, and Dungeon Breaker
blocks directly in the world, shows timed HUD countdowns (Early Enter 2, Thunder, PY), and can
auto-send party callouts when you reach key spots.

Everything is **data-driven**: routes, terminals, guide texts, countdowns, and even the dashboard
theme live in editable JSON files — tweak them and `/pa reload`, no rebuild needed.

## Features

- **In-world waypoints** for every boss phase (Maxor, Storm, Goldor, Necron), colored per class,
  with beams, distance labels, icons, and flowing chevron path arrows
- **Routes** (Early Enter 2/3, Coring, Bonzo/Jerrychine/Spring Boots crystal routes…) defined
  entirely in `routes.json` — add a key, get a dashboard toggle
- **Goldor terminal phase**: terminals/devices/levers assigned per class, section-by-section
  progression, editable visually from the dashboard (click a square, hit Save)
- **Dashboard** (`/pa` or the `P` key): per-class toggles, colors, callout editor, a Goldor
  overview, and shareable **presets** (a friend's whole setup in one JSON file)
- **HUD widgets**: guide messages, data-driven countdowns, all draggable via `/pa hud`
- **Party callouts**: auto `/pc` messages when you reach configured spots

## Install

1. Install [Fabric Loader](https://fabricmc.net/) for Minecraft **26.1.2**
2. Drop [Fabric API](https://modrinth.com/mod/fabric-api),
   [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin), and the PeekAddons
   jar into your `mods/` folder

## Commands

| Command | What it does |
|---|---|
| `/pa` (or press `P`) | Open the dashboard |
| `/pa hud` | Drag/resize the HUD widgets |
| `/pa reload` | Re-read all JSON data live |
| `/pa preset export <title>` | Export your setup as a shareable preset |
| `/pa dev` | Preview all waypoints anywhere (singleplayer testing) |

## Configuration & data

All runtime files live in `config/peekaddons/` (seeded from bundled defaults on first launch).
The full file-format reference — routes, spots, triggers, goldor assignments, countdowns, presets,
theming — is in [`src/main/resources/assets/skyblock/data/README.md`](src/main/resources/assets/skyblock/data/README.md).

## Building

```
./gradlew build          # jar lands in build/libs/
./gradlew dashboardPreview   # open the dashboard UI without launching the game
```

## Disclaimer

Use at your own risk. This mod only reads chat/scoreboard/tab data and renders overlays — no
automation — but you are responsible for complying with Hypixel's mod rules.

## License

Open source under the [MIT License](LICENSE.txt) — use it, fork it, learn from it.

The dashboard's NanoVG rendering bridge is ported from
[Odin](https://github.com/odtheking/Odin) (BSD 3-Clause); its notice is kept in
[THIRD_PARTY_LICENSES.txt](THIRD_PARTY_LICENSES.txt).
