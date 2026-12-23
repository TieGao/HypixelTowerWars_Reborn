# 🚀 TowerWarsReborn

A complete remake of the sadly removed Hypixel's TowerWars with some additional features and a lot of configuration options.

**Supported Minecraft Versions**: `1.21+` (Paper)

---

## 📄 Documentation

Detailed guides can be found in the `docs/` folder:

- [Installation](docs/installation.md) – Setup and prerequisites
- [Usage](docs/usage.md) – Basic commands and gameplay
- [Configuration](docs/configuration.md) – For server administrators
- [配置与多语言](配置与多语言.md) – 可调数值（settings/effects/skills）与中英双语/名称翻译说明（归档补充）
- [音效复原考证与实现](../10_音效复原/README.md) – 原版音效证据、36 个可配置声音事件、实机录像候选与限制（归档补充）

---

## ⚙️ Features

### Core Gameplay (Inspired by Hypixel TowerWars)
- Strategic tower placement to defend your lane (8 towers)
    - Replicated tower functionalities and abilities
- Send mobs to enemy lanes and take their lives (29 mobs)
    - Custom mob abilities
    - Evolution by income
    - Evolution by summoning
- Player skills (5): Fireball, Freeze, Nuke, Cosmic Anomaly, OverCharge (`/towerwars skill`, `skills.yml`)
- 30-second pre-match preparation lobby (`game.preparation_seconds`): right-click six coloured wool blocks to pick a team/lane (solo 1 per colour, team 2 per colour), choose a skill with `/towerwars skill` or the enchanted-book selector; match timers stay frozen until the official start
- 2-player team mode (6 teams × 2) alongside solo (`/towerwars join <arena> [solo|team]`, `teams.*`)
- Spectator mode for eliminated players: in a multiplayer match whose lane runs out of lives while at least two other lanes remain alive, every member of that lane enters vanilla spectator mode where they fell instead of returning to the lobby (inventory/skills/sidebar cleared, loss still recorded). Spectators watch until the match ends, can leave early with `/towerwars leave`, and are released back to the lobby when the match finishes or on disconnect. The final-two loser, time-outs, forfeits and disconnects still return straight to the lobby (`SpectatorRules`, `spectator.*` lang keys)
- Reconnect grace for accidental mid-match disconnects: an active participant's lane/team slot, shared gold/income/towers, personal stock, skill and auto-summon state are held for `game.reconnect_grace_seconds` (default **300 s / 5 minutes**, set `0` to disable). Their inventory is snapshotted in memory and restored with the same lane position, sidebar and flight when they log back in inside the window; teammates are told about the disconnect/return. When the grace expires the old disconnect forfeit applies (solo/last lane eliminated, team member removed); if the match ends while they are offline they are settled safely and their next login is a clean lobby player (`ReconnectRules`, `reconnect.track_held/restored/teammate_returned` lang keys)
- Free party system: `/towerwars party invite|accept|leave|kick|list|disband|join` — a full party is guaranteed to share the same lane (same Track, shared gold/income/towers/lives); `party.*` lang keys, 18 unit tests
- Auto-summon: right-click a monster icon in the Summon Mob menu (or a walking monster in your lane) to send one unit of that type every second; the icon lore shows ON/OFF. Auto-summon stops when a basic mob evolves; you can still enable it on an already-evolved form. Automatic sends are silent; manual clicks keep the summon cue.
- Hotbar tower shortcuts: right-click a tower entry in the Place Tower menu to get a reusable shortcut item (`tw_item=tower_shortcut`); right-click it on an empty grass block in your lane to place that tower, or on an existing tower to open its upgrade menu
- Optional map events (`fall`) — **replica-only extension, not part of original TowerWars**, disabled by default: `settings.yml` → `map_events.*` (8 keys), manual trigger `/towerwars mapevent <arena> [fall]` (console allowed)
- Latest values (2026-12-17 calibration): monsters calibrated to Full Guide (2019-03-31) in-game screenshots + NamuWiki r15–r38 (Sheep 22, Ghast 75,000/1,200,000, Charged Creeper 6.0, …); skills calibrated to NamuWiki (Fireball 100,000 damage; Nuke and Cosmic Anomaly exclude bosses)
- Economy (income & gold) with replicated sidebar
- Queuing system with countdown and bossbar
- Sound effects: 36 configurable cues / 41 vanilla layers in `sounds.yml` — tower placement, upgrade, specialisation, sale, attack; summon; kill; life lost/stolen; income; power creep; countdown; win/lose/elimination; all five skills; map events. See [10_音效复原](../10_音效复原/README.md): only placement, summon and life-loss sounds are confirmed for the original by player testimony; the exact sound IDs (and everything else) are a documented reconstruction, not a 1:1 copy.
- As close as possible to the original in terms of balancing

### Additional features
- Complex stat tracking using SQLite
- Interactable lobby join signs
- Custom GUI arena configurator
- Permission system
- Highly customizable (`settings.yml` / `effects.yml` / `skills.yml` / `sounds.yml`, `/towerwars config list|get|set|reload`)
- Localisation: English + Simplified Chinese, chosen automatically from the player's client locale
  (`lang/<locale>/*.yml`, 12 fragments / 576 keys per language, including translated monster/tower/prestige names, tower special texts, monster special-skill texts, party, map-event, auto-summon, spectator and reconnect status messages)

---

## 🔨 Build, Test & CI

Requires **JDK 21**. The Gradle wrapper is pinned to 8.14.1 and the build applies
`paperweight.userdev` (Paper 1.21.4 dev bundle), so the first build downloads a
few hundred MB and takes a few minutes.

```bash
./gradlew build -x test     # compile and produce build/libs/TowerWarsReborn-*.jar
```

### Running the tests

The unit tests live in `src/test/java` and are plain JUnit 5 with **no Bukkit
dependencies**.

`gradle test` does **not** work for this project: paperweight rewrites the test
runtime classpath into the mojang namespace and Gradle's test worker then throws
`ClassNotFoundException` for the test class it just compiled. Instead, compile
with Gradle and run the tests with a plain `java` + JUnit Platform launcher:

- **Windows (local):** `09_服务器重建与运行/scripts/run-plugin-tests.ps1` in the
  archive root — by default it discovers and runs every `*Test` class under
  `src/test/java`; pass `-TestClass <fully.qualified.Name>` to run one class.
- **CI (GitHub Actions):** [`.github/workflows/build.yml`](.github/workflows/build.yml)
  compiles main + test sources, runs the tests with the JUnit Platform Console
  Standalone (scanning `build/classes/java/main` and `build/classes/java/test`),
  then runs `./gradlew build -x test` and uploads the plugin jar.

Current suite (2026-12-17): **18 test classes / 193 tests** — the round-10 baseline of 13
classes / 150 tests, plus `TeamSelectionRulesTest` (12), `SoundRulesTest` (16),
`AutoSummonRulesTest` (4), `SpectatorRulesTest` (4) and `ReconnectRulesTest` (6).
All 193 pass locally.

---

## 🛠️ Support & Contribution

Need help, want to report bugs, or contribute improvements?

- 🚨 Join the discord for support: [**Discord**](https://discord.gg/yUgyTG3kFV)
- 🐞 Report bugs via GitHub Issues or Discord
- For custom feature requests or collaboration, contact via Discord.

---

Made by [**PAKO25**](https://github.com/PAKO25).
