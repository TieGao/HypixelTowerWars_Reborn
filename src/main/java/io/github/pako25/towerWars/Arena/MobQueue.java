package io.github.pako25.towerWars.Arena;

import java.util.ArrayList;
import java.util.Iterator;

public class MobQueue {
    private final ArrayList<QueuedMob> mobList = new ArrayList<>();

    public void add(TWMob mob) {
        mobList.add(new QueuedMob(mob));
    }

    public ArrayList<TWMob> tick() {
        ArrayList<TWMob> out = new ArrayList<>();
        Iterator<QueuedMob> iterator = mobList.iterator();
        while (iterator.hasNext()) {
            QueuedMob queuedMob = iterator.next();
            queuedMob.increaseStatus();
            if (queuedMob.status > 1) {
                out.add(queuedMob.mob);
                iterator.remove();
            }
        }
        return out;
    }

    public int size() {
        return mobList.size();
    }

    /**
     * Removes and returns every mob still waiting to be released. Used when a
     * lane closes: those mobs already exist as entities, so they must be ended
     * instead of being leaked into the world.
     */
    public ArrayList<TWMob> clear() {
        ArrayList<TWMob> out = new ArrayList<>();
        for (QueuedMob queuedMob : mobList) {
            out.add(queuedMob.mob);
        }
        mobList.clear();
        return out;
    }
}

class QueuedMob {
    public final TWMob mob;
    public int status = 0;

    public QueuedMob(TWMob mob) {
        this.mob = mob;
    }

    public void increaseStatus() {
        status++;
    }
}
