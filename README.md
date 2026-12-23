# HypixelTowerWars_Reborn

English | [简体中文](README_CN.md)

> Original project and inspiration: [PAKO25 / TowerWarsReborn](https://github.com/PAKO25/TowerWarsReborn) — this repository is an independent replica, **not** a fork of that repository.

A reimplementation of Hypixel's removed TowerWars minigame as a Paper/Purpur plugin, with the full match flow, extensible configuration, party/team systems, English & Simplified Chinese localisation, and persistent stats.

---

## Supported Versions

| Item | Value |
|---|---|
| Servers | Paper / Purpur **1.21.4 – 1.21.11**, **26.1.1 – 26.4.1** |
| Runtime Java | Java 21 for 1.21.x; Java 25 for 26.x |
| Plugin bytecode | Java 21 (major 65) |
| `api-version` | `1.21.4` |

Verified on 19 server builds via bytecode symbol analysis (0 missing API symbols) and real-server startup/functional checks (all 36 sound cues resolve; NMS navigation and mob attributes exercised without errors). Minimum supported version is **1.21.4**; 1.21.1 and older are not supported.

---

## Installation

1. Download `TowerWarsReborn-1.0-SNAPSHOT.jar` from [Releases](https://github.com/TieGao/HypixelTowerWars_Reborn/releases).
2. Place it in the server's `plugins/` directory and restart.
3. On first start the plugin generates `settings.yml`, `effects.yml`, `skills.yml`, `sounds.yml`, `mobConfig.yml`, `towerConfig.yml`, `config.yml`, `managedSigns.yml`, and the `lang/` locale files.
4. Prepare your arena worlds, then use `/towerwars`. From the console, `/towerwars boundscheck <arena>` reports an arena's bounds.

---

## Features

- **Tower defence**: 8 upgradeable and specialisable towers placed along your lane, with reusable shortcut items and configurable refund policy.
- **Lane mobs**: 29 mob types with abilities, evolution by income or summon count, and custom path navigation.
- **Player skills**: Fireball, Freeze, Nuke, Cosmic Anomaly and OverCharge, chosen with `/towerwars skill` or the enchanted-book selector, with per-skill cooldowns and config.
- **Match modes**: solo lanes and 2-player teams (6 teams × 2); 30-second preparation lobby with team selection and skill choice, timers frozen until the match starts.
- **Parties & reconnect grace**: `/towerwars party invite|accept|leave|kick|list|disband|join` keeps a full party on the same lane; a mid-match disconnect holds the player's slot, economy, inventory, skill and auto-summon state for `game.reconnect_grace_seconds` (default 300 s).
- **Spectator mode**: eliminated players in multiplayer matches enter vanilla spectator mode where they fell, can leave early with `/towerwars leave`, and are released when the match ends or on disconnect.
- **Quality of life**: auto-summon, hotbar tower shortcuts, interactable join signs, GUI arena editor, optional `fall` map event (disabled by default).
- **Stats & localisation**: SQLite stat tracking; English and Simplified Chinese (576 keys per locale) selected automatically from the player's client locale; 36 configurable sound cues / 41 vanilla layers.

---

## Commands & Permissions

| Command | Description | Permission |
|---|---|---|
| `/towerwars join <arena> [solo\|team]` | Join an arena | `towerwars.play` |
| `/towerwars leave` | Leave the current match/lobby | `towerwars.play` |
| `/towerwars arena list` | List arenas | `towerwars.list` |
| `/towerwars skill` | Choose / inspect your skill | `towerwars.skill` |
| `/towerwars party invite\|accept\|leave\|kick\|list\|disband\|join` | Party management | `towerwars.play` |
| `/towerwars config list\|get\|set\|reload` | Inspect / edit / reload tunable settings | `towerwars.config` |
| `/towerwars mapevent <arena> [fall]` | Trigger a map event (console allowed) | `towerwars.config` |
| `/towerwars boundscheck <arena>` | Console-only arena bounds diagnostic | Console |
| `/towerwars forcestart` | Skip the preparation countdown | `towerwars.forcestart` |
| `/towerwars configure <arena>` | Open the GUI arena configurator | `towerwars.configure` |
| `/towerwars debug` / `increaseincome` | Debug stick / grant income | `towerwars.debug` |

Command alias: `/tw`.

---

## Build & Tests

Requires **JDK 21** and Gradle Wrapper 8.14.1; `paperweight.userdev` uses the Paper 1.21.4 dev bundle, so the first build downloads a few hundred MB of dependencies.

```bash
./gradlew build -x test     # produce build/libs/TowerWarsReborn-1.0-SNAPSHOT.jar
```

Unit tests are plain JUnit 5 with no Bukkit runtime dependency: 18 test classes / 193 tests. CI ([build.yml](.github/workflows/build.yml)) runs them via the JUnit Platform Console Standalone over `build/classes/java/main` and `build/classes/java/test`.

---

## License

Distributed under **GPL-3.0**, inherited from [PAKO25/TowerWarsReborn](https://github.com/PAKO25/TowerWarsReborn). See [LICENSE](LICENSE).
