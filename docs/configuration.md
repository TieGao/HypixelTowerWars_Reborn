# Configuration Guide

This guide describes arena management commands, join‐sign setup, configuration files, permissions, and general setup instructions.

---

## 🏟 Arena Management

### `/towerwars arena list`
- **Description**: View all arenas with their status (enabled/disabled) and whether they are free to join.
- **Permission**: `towerwars.list` _(default: `everyone`)_

### `/towerwars arena configure <arenaName>`
- **Description**:
    - If `<arenaName>` does not exist, creates a new arena.
    - If it exists, opens the custom in‑game arena configurator to edit paths, spawn points, tower spots, lives, etc.
- **Permission**: `towerwars.configure` _(default: `op`)_
- **Check out Arena configuration instructions at the bottom!**

---

## 🔖 Join Signs

1. Place a sign with the **first line** exactly: `[towerwars]`
2. On the **second line**, write the exact name of the arena you want this sign to link to.
3. The plugin will automatically configure the rest.

- **Place‑Sign Permission**: `towerwars.placesign` _(default: `op`)_
- **Use‑Sign Permission**: `towerwars.usesign` _(default: `everyone`)_

---

## 🛠 Configuration Files

All configuration files are located in `plugins/TowerWarsReborn/`.

| File                  | Purpose                                                                                                                                            |
|-----------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| `config.yml`          | Enables/disables arenas; toggles stat tracking. **Note:** Arenas **not listed** here will **not** be loaded, even if their individual files exist. |
| `mobConfig.yml`       | Balance individual mob types: cost, income granted on send, speed, lives, custom abilities.                                                        |
| `towerConfig.yml`     | Balance tower types: cost, range, splash radius, attack rate, special behaviors.                                                                   |
| `<arenaName>.yml`     | Per‑arena settings (paths, spawns, tower spots, paths). _Do not edit manually._                              |
| `signs.yml`           | Managed join‐sign registry. _Leave alone unless migrating or troubleshooting._                                                                     |

---

## ⚙️ Match Settings (`settings.yml`)

`settings.yml` lives in `plugins/TowerWarsReborn/`. Read it live, then run `/towerwars config reload`, or use the
comment-preserving `config` command:

```text
/towerwars config list
/towerwars config get game.rounds
/towerwars config set game.rounds 3
```

### `game.rounds` — multi-round matches

| Key | Type | Default | Allowed | Takes effect |
|-----|------|---------|---------|--------------|
| `game.rounds` | integer | `1` | `1`–`9` | next queued match (`NEXT_GAME`) |

- `1` (default) keeps the original single-round, last-lane-standing match
  completely unchanged, including spectator mode for eliminated players.
- `2`–`9` plays that many rounds in one match. The queue reads the value when it
  builds its `GameModeDefinition` (`GameModeDefinition.builtin(...)` selects
  `FixedRoundsPolicy(rounds)`; `rounds == 1` keeps `SingleRoundPolicy`), so a
  change applies to queues created afterwards and never changes a running match.
- `0`, `10`, negative and non-integer values are rejected by the schema guard
  (`integer between 1 and 9`), both on file load and through `config set`.

#### Round lifecycle (`game.rounds > 1`)

1. **Round and match end conditions.** A round ends when
   `RoundPolicy.isRoundOver(aliveTracks)` holds — with the built-in policy, as
   soon as only one lane is still alive. The match ends when
   `RoundPolicy.isMatchOver(roundsCompleted, aliveTracks)` holds after that
   round is recorded: `game.rounds` rounds have been completed, or no lane is
   left. The existing hard match limit (`game.max_game_seconds`), admin abort,
   plugin disable and internal error still end the whole match immediately.
2. **Between rounds.** When the match continues:
   - The finished round is scored: the last surviving lane receives one round
     win; a round nobody survives counts as completed without a winner.
     `game.round_ended` and `game.round_score` are broadcast to every online
     participant.
   - Every lane still in the match is reset for the next round:
     - **Cleared:** monsters (active, queued and kill displays), towers, active
       skill effects (portals, fireballs, overcharge), power creep and per-track
       monster summon-count bonuses, path cursor.
     - **Restored:** `game.lives` lives, alive state, spawn teleport, full
       health/hunger/saturation, adventure mode + flight, skill cooldown, the
       summon-protection window (`game.summon_protection_seconds`) and the
       first-income delay (`game.first_income_delay_seconds`).
     - **Preserved:** team membership and `TeamState` (gold, income, shared
       stock), personal stock (legacy 0.3 ruleset), inventory, selected skill
       and the player's session. Players stay in `PLAYING`: they are **not**
       sent to the lobby, are **not** put into spectator mode and do **not** get
       their lobby snapshot restored between rounds.
   - `game.round_started` is broadcast and the next round begins (summon
     protection and the first-income delay apply again).
3. **Forfeits are not revived.** `/towerwars leave`, a team member leaving, or
   an expired reconnect grace removes that player/lane from the match for good,
   so it cannot take part in later rounds. This also works when the lane was
   already eliminated for the current round while waiting for the reset.
   Eliminated players stay in the arena but cannot place towers, summon
   monsters or cast skills until the next round starts. A player inside the
   reconnect grace keeps their lane and economy across a round reset and resumes
   in whichever round is current when they return.
4. **Champion and final result.** The match clock is **not** reset between
   rounds. When the match completes its rounds normally, the champion is the
   lane still in the match with the most round wins. Ties are broken in this
   order:
   1. winner of the most recent round that had a winner;
   2. highest remaining lives at match end;
   3. earliest lane in the arena's `trackSpawns` order.

   Forfeited lanes are not eligible. If no eligible lane won any round (for
   example a force-started single lane that dies before winning one), there is
   no champion and every remaining lane loses. The champion lane and its players
   are written to the existing result (`Game#getWinnerLaneId()`,
   `Game#getWinnerPlayerIds()`, `TowerWarsGameEndEvent#getWinnerLaneId()` /
   `getWinnerPlayerIds()`, end reason `LAST_LANE_STANDING`); champion members
   receive a win, every other lane still in the match receives a loss. The
   champion is announced with `game.round_champion`.
5. **Round-scoped counters.** Lane eliminations reported by snapshots and the
   match-end event (`eliminations`) accumulate across the whole match, while the
   in-round stock-refill speedup from eliminations restarts at zero after every
   round reset. The full-price tower sale counter
   (`economy.sell_full_price_uses_per_game`) is per match, not per round.
   If every other team forfeits and only one lane remains, no walkover round is
   awarded: that lane plays on alone until it is eliminated or the match clock
   runs out (the existing timeout rules apply).

The new broadcasts live in `lang/<locale>/game.yml` under `game.round_started`,
`game.round_ended`, `game.round_score` and `game.round_champion`.

---

## 🔐 Permissions Reference

| Permission             | Default    | Description                                                                   |
|------------------------|------------|-------------------------------------------------------------------------------|
| `towerwars.list`       | `everyone` | View available arenas with their enabled/disabled and free/join status.       |
| `towerwars.configure`  | `op`       | Use `/towerwars arena configure <arenaName>`.                                 |
| `towerwars.placesign`  | `op`       | Place `[towerwars]` arena join signs.                                         |
| `towerwars.usesign`    | `everyone` | Join an arena by clicking a configured join sign.                             |
| `towerwars.play`       | `everyone` | Use `/towerwars join <arenaName>` and `/towerwars leave`.                     |
| `towerwars.forcestart` | `op`       | Start a game before the countdown has finished usign `/towerwars forcestart`. |
| `towerwars.debug`      | `noone`    | `/towerwars debug` and `/towerwars increaseincome <amount>`                   |

---

## 📝 Configuration Instructions

Carefully read these instructions when creating or editing an arena with `/towerwars arena configure <arenaName>`.

### Arena configuration files
These files include mostly raw data that is parsed in the plugin. Modifying it without understanding the plugins inner workings is highly discouraged.

### Arena world
The arena world is the world in which all tracks will be located. You cannot set track spawns, bounds or path waypoints in any other world.
It must be set first since it's the basis for track spawns.

### Multiple slots (same template, concurrent matches)
By default an arena file has one playable slot: `worldName` is the world and the slot id equals the arena file name. To let two matches of the same template run at the same time, add a `slots` list and give each slot its own world copy:

```yaml
worldName: Battlehold          # legacy fallback, still required by the editor
slots:
  - id: main
    worldName: Battlehold
  - id: copy
    worldName: Battlehold_copy
```

- Slot ids must be unique inside the arena file; world names must be unique across all configured slots.
- Every world in `slots` is loaded at startup and receives its own chunk tickets.
- A queue still targets the arena template; when a match starts, the first free slot is leased. The slot is released only by the match that owns it.
- Copy the world folder **before** the server starts it; do not point two slots at the same world.
- Paper 26.x may move additional worlds into `<main-world>/dimensions/minecraft/<lowercase>/` after the first boot; the loader accepts both layouts.
  
### Track spawns
- Each track spawn belongs to a specific track. A track has its own bounds and path waypoints. 
- All tracks are identical in their bounds, path configurations and **ORIENTATION** but can differ elsewhere.
- Track spawns are 'anchors' for each track. They are the only absolute location that is stored, all bounds and path waypoints are vectors and therefore relative to their corresponding track spawns. This allows easier moving and configuring of tracks.
- You need to set at least 2 track spawns and at most 6.

### Track bounds
- Track bounds are 2-dimensional 'corners' of a track. The Y coordinate is ignored, therefore tracks can not be stacked on top of one another. 
- Towers can only be placed INSIDE track bounds.
- The bounds must form a rectangle. 
- They need to be set only for one track spawn and will be automatically configured for all other tracks. The same applies to path waypoints.
  
### Paths
- Paths are made up of waypoints that tell the mobs where to go. 
- Mobs can only move in a straight line parallel to the axes.
- Mobs can also move up or down but only over slabs!
- There can be multiple paths in a single track (but at least one).
  
### Path waypoints
- Waypoints need to be set in the correct order (start to end, marked by white and black smoke particles). 
- Between two neighbouring waypoints at most one coordinate direction can differ.
- Each path must consist of at least 2 waypoints (the shared `ArenaGeometryValidator` minimum; the in-game editor enforces 3), and no more than 6 lanes are supported.

### Other
- Tower place material defines the type of block on which towers can be placed.
- Lobby location, if set, teleports players to a "lobby" when they join a queue.
- When enabling the arena some checks are performed to determine configuration validity, but they shouldn't be relied on!

---

## 🤖 Companion Lanes (headless AI opponents)

### How to use them (the short version)

1. Click **TowerWars** in the lobby map menu and pick a map + `solo`.
2. A **54-slot preparation room** opens immediately. It is the only place you
   configure the match.
3. In that room:
   - click a **coloured wool** to pick your lane,
   - click a **book** to pick your skill,
   - click **green / red concrete** to add or remove companion lanes,
   - click **emerald block** (`Start now`) to skip the countdown, or
   - click **barrier** (`Leave`) to cancel.
4. The 30-second countdown ends and the match starts with your picks.

After the match starts, the normal TowerWars items apply: right-click the
**armor stand** item to place towers and the **nether star** item to send
monsters. Companions use their own lane economy for the same two actions;
**you never control them directly**.

Check live companion state any time with `/towerwars companion list`.

### What a companion does

- It is a **player-less lane**: no body, no movement, no combat.
- It **builds towers** on its own lane with its own gold (spaced out, never
  stacked in one corner).
- It **sends monsters** to every other lane, preferring the best income per
  gold, and stops spending below a gold reserve so it can keep building.
- It **upgrades** what it already owns once its tower target is reached.

### Configuration

```yaml
companion:
  enabled: true      # turn the feature on/off
  count: 5           # default lanes offered in the room (0-5)
  difficulty: normal # easy | normal | hard
  names: ["Ally_Ash", "Ally_Birch", "Ally_Cedar", "Ally_Dune", "Ally_Elm"]
```

`count` is only the **initial** value seeded into the preparation room; the
real per-match value is whatever the players leave it at in the GUI.

| Preset | Tower target | Tower cap | Gold reserve | Decision interval |
|---|---|---|---|---|
| `easy` | 4 | 6 | 40 | 6 s |
| `normal` | 8 | 10 | 20 | 2 s |
| `hard` | 12 | 14 | 10 | 1 s |

### Matchmaking and preparation are one phase

`queue.countdown_seconds` is short (2 s) and the preparation room runs the
real `game.preparation_seconds` (30 s) countdown. Players therefore wait once,
not twice. A **single player can start a solo match** as long as companions are
enabled and `count > 0`; the companion lanes fill the remaining lanes.

Team matches never get companions.
