package io.github.pako25.towerWars.Arena.MobData.MobAbilities;

import io.github.pako25.towerWars.Arena.MobType;
import io.github.pako25.towerWars.Arena.TWMob;
import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.Audio.GameSounds;
import io.github.pako25.towerWars.Audio.SoundCue;
import org.bukkit.util.Vector;

import java.util.ArrayList;

public class SplitAbility implements DeathAbility {

    private final TWMob twMob;
    private final Track track;

    public SplitAbility(TWMob twMob) {
        this.twMob = twMob;
        track = twMob.getTrack();
    }

    @Override
    public boolean onDeath(boolean killed) {
        if (killed) {
            GameSounds.playToTrack(track, SoundCue.MOB_SPLIT);
            // The zombie can die before the delayed startNavigation() ran (or
            // while a path rebuild failed). getNearestWaypointIndex() compares
            // against the parent's own route and returns 0 when empty, which is
            // the safe fallback; dereferencing a null path would abort the
            // death ability and leak the exception into the tower attack loop.
            int nextWaypointIndex = twMob.getMobNavigation().getNearestWaypointIndex();
            if (nextWaypointIndex < 0) nextWaypointIndex = 0;
            track.summonMob(MobType.MINI_ZOMBIE, getNewTrimmedPath(nextWaypointIndex), twMob.getSummonerTWPlayer());
            track.summonMob(MobType.MINI_ZOMBIE, getNewTrimmedPath(nextWaypointIndex), twMob.getSummonerTWPlayer());
            track.summonMob(MobType.MINI_ZOMBIE, getNewTrimmedPath(nextWaypointIndex), twMob.getSummonerTWPlayer());
        }
        return false;
    }

    private ArrayList<Vector> getNewTrimmedPath(int nextWaypointIndex) {
        // Follow the parent's own route. Imperial has two branches per lane; a
        // freshly drawn random path could send the mini zombies down the other
        // branch, teleporting them across the dividing wall.
        ArrayList<Vector> path = twMob.getPath();
        if (path == null || path.isEmpty()) {
            path = track.getRandomPath();
        }
        ArrayList<Vector> trimmedPath = new ArrayList<>();

        trimmedPath.add(twMob.getLocation().clone().subtract(track.getTrackSpawn()).toVector()); //spawn
        int start = Math.min(nextWaypointIndex + 1, path.size() - 1);
        for (int i = start; i < path.size(); i++) {
            trimmedPath.add(path.get(i));
        }

        return trimmedPath;
    }

    @Override
    public boolean isAbilityType(AbilityTypes abilityType) {
        return abilityType == AbilityTypes.DEATH;
    }
}
