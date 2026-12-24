package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.lang.Lang;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Throttles repeated failure/cooldown messages to the same player. */
public final class SkillFeedbackThrottle {

    private static final long FAILURE_FEEDBACK_THROTTLE_MILLIS = 750L;

    private final Map<UUID, Long> lastFeedbackMillis = new HashMap<>();

    public void sendThrottled(Player player, String key, Object... args) {
        if (player == null || key == null) return;
        long now = System.currentTimeMillis();
        Long last = lastFeedbackMillis.get(player.getUniqueId());
        if (last != null && now - last < FAILURE_FEEDBACK_THROTTLE_MILLIS) return;
        lastFeedbackMillis.put(player.getUniqueId(), now);
        player.sendMessage(Lang.c(player, key, args));
    }

    public void clear(UUID uuid) {
        if (uuid != null) lastFeedbackMillis.remove(uuid);
    }

    public void clearAll() {
        lastFeedbackMillis.clear();
    }
}
