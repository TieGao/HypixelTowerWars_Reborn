package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.player.TWPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Shared thread-safe snapshots and formatting for Bukkit skill collaborators. */
public final class SkillLaneSupport {

    private SkillLaneSupport() {
    }

    /** Copies {@code track.getActiveMobs()} under its monitor before iterating. */
    public static List<TWMob> snapshotActiveMobs(Track track) {
        if (track == null) return List.of();
        Set<TWMob> activeMobs = track.getActiveMobs();
        if (activeMobs == null) return List.of();
        synchronized (activeMobs) {
            return new ArrayList<>(activeMobs);
        }
    }

    public static List<TWMob> aliveMobs(Track track) {
        List<TWMob> result = new ArrayList<>();
        for (TWMob mob : snapshotActiveMobs(track)) {
            if (mob != null && mob.isAlive()) result.add(mob);
        }
        return result;
    }

    public static String formatMultiplier(double multiplier) {
        if (multiplier == Math.rint(multiplier)) return String.valueOf((long) multiplier);
        return String.format(Locale.ROOT, "%.2f", multiplier);
    }

    /** Distinct tracks currently occupied by online TWPlayer instances. */
    public static Set<Track> activeTracks() {
        Set<Track> tracks = new HashSet<>();
        for (TWPlayer twPlayer : TWPlayer.getTWPlayerCollection()) {
            if (twPlayer != null && twPlayer.getTrack() != null) tracks.add(twPlayer.getTrack());
        }
        return tracks;
    }
}
