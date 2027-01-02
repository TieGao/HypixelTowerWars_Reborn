package io.github.pako25.towerWars.arena;

import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.player.TWPlayer;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.UUID;

/**
 * Something that can own a summoned monster.
 *
 * <p>A real player ({@link TWPlayer}) is the normal implementation. The
 * companion lanes have no {@code Player} at all, so they provide a small
 * headless implementation with a stable synthetic id. {@link TWMob} only needs
 * these facts, never a live connection, which keeps monster ownership working
 * when nobody is online on that lane.</p>
 */
public interface MobSummoner {

    /** Stable identity used by events and the public API snapshots. */
    UUID summonerId();

    /** Display name shown above the summoned monster. */
    String summonerName();

    /** Lane colour used to paint the monster's name tag. */
    NamedTextColor summonerColor();

    /** Lane the summoner is currently playing on, or null outside a match. */
    Track summonerTrack();

    /** Current income of the summoner's lane pool (drives cost/income scaling). */
    int summonerIncome();

    /** Per-lane monster states (power creep, summon counters) of the summoner. */
    MobStates summonerMobStates();

    /** The live player behind this summoner, or null for a headless companion. */
    TWPlayer asPlayer();
}
