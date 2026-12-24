package io.github.pako25.towerWars.GameManagment;

import io.github.pako25.towerWars.config.Settings;
import io.github.pako25.towerWars.content.mapevent.MapEventCatalog;
import io.github.pako25.towerWars.domain.mapevent.EventSignal;
import io.github.pako25.towerWars.domain.mapevent.MapEventContext;
import io.github.pako25.towerWars.domain.mapevent.MapEventRegistry;
import io.github.pako25.towerWars.domain.mapevent.MapEventType;
import io.github.pako25.towerWars.domain.mapevent.MatchEventScheduler;
import io.github.pako25.towerWars.domain.mapevent.ScheduledEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Optional, replica-only map events (built-in: the "fall" falling-block hazard).
 *
 * <p>Original Hypixel TowerWars had no periodic map hazards; this system is an
 * extension. It is disabled by default ({@code settings.yml -> map_events.enabled})
 * and can be triggered manually with {@code /towerwars mapevent <arena> [type]}
 * for testing even while automatic events are disabled.</p>
 *
 * <p>One {@link MatchEventScheduler} is owned per running {@link Game} and driven
 * by that game's tick counter (4 game ticks = 1 second). All event types are
 * resolved from the instance-owned {@link MapEventRegistry}; per-event behaviour
 * lives in the registered {@link MapEventType} hooks. Multiple event types can
 * be pending concurrently in one match.</p>
 */
public final class MapEventManager {

    private final Map<Game, MatchEventScheduler> schedulers = new HashMap<>();
    private final MapEventRegistry registry;
    private final Random random = new Random();
    private final GameManager gameManager;
    private JavaPlugin plugin;
    private BukkitTask task;

    public MapEventManager(GameManager gameManager) {
        this(gameManager, MapEventCatalog.createRegistry());
    }

    /** Injectable registry (used by tests and alternate catalogs). */
    public MapEventManager(GameManager gameManager, MapEventRegistry registry) {
        this.gameManager = gameManager;
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    public MapEventRegistry registry() {
        return registry;
    }

    /** Type used when a manual trigger omits the type argument. */
    public String defaultTypeId() {
        if (registry.contains(MapEventCatalog.DEFAULT_TYPE)) return MapEventCatalog.DEFAULT_TYPE;
        List<String> ids = registry.ids();
        return ids.isEmpty() ? null : ids.get(0);
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    public void start(JavaPlugin plugin) {
        this.plugin = plugin;
        if (task != null && !task.isCancelled()) return;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 5L, 5L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (MatchEventScheduler scheduler : schedulers.values()) scheduler.close();
        schedulers.clear();
    }

    /** Releases all pending events of a finished match. */
    public void closeGame(Game game) {
        MatchEventScheduler scheduler = schedulers.remove(game);
        if (scheduler != null) scheduler.close();
    }

    // ------------------------------------------------------------------
    // Scheduling
    // ------------------------------------------------------------------

    private void tickAll() {
        try {
            tickAllInternal();
        } catch (RuntimeException ex) {
            // A broken map event must never kill the global scheduler task and
            // silently disable every later event for the whole server.
            if (plugin != null) {
                plugin.getLogger().severe("Map event tick failed: " + ex);
                ex.printStackTrace();
            }
        }
    }

    private void tickAllInternal() {
        List<Game> games = gameManager.getGames();
        if (games.isEmpty()) {
            stopSchedulers();
            return;
        }
        schedulers.keySet().removeIf(game -> !games.contains(game));
        boolean autoEnabled = Settings.getBoolean("map_events.enabled");
        for (Game game : games) {
            MatchEventScheduler scheduler = schedulers.computeIfAbsent(game, g -> new MatchEventScheduler(registry));
            List<EventSignal> signals = scheduler.tick(game.getTickCounter(), autoEnabled,
                    game, this::configFor, random);
            dispatch(game, scheduler, signals);
        }
    }

    private void stopSchedulers() {
        for (MatchEventScheduler scheduler : schedulers.values()) scheduler.close();
        schedulers.clear();
    }

    /**
     * Manually triggers an event in the running game of this arena (used by
     * {@code /towerwars mapevent}). Works even when automatic events are off.
     *
     * @return null on success, otherwise {@code no_game}, {@code unknown_type},
     *         {@code pending} or {@code no_target}
     */
    public String trigger(String arenaName) {
        return trigger(arenaName, defaultTypeId());
    }

    /**
     * Manually triggers the registered event type {@code typeId} in the running
     * game of {@code arenaName}. Unknown ids are reported as {@code unknown_type}
     * rather than silently ignored (the command renders a localized error).
     */
    public String trigger(String arenaName, String typeId) {
        Game game = gameManager.getGame(arenaName);
        if (game == null) return "no_game";
        MapEventType type = registry.get(typeId);
        if (type == null) return "unknown_type";
        MatchEventScheduler scheduler = schedulers.computeIfAbsent(game, g -> new MatchEventScheduler(registry));
        if (scheduler.isPending(type.id())) return "pending";
        Map<String, Object> config = configFor(type);
        ScheduledEvent event = MatchEventScheduler.createEvent(type, config, game, game.getTickCounter(), random);
        if (event == null) return "no_target";
        scheduler.schedule(event, MapEventContext.intValue(config, "interval_seconds", 90));
        dispatch(game, scheduler, scheduler.dispatchDue(game.getTickCounter()));
        return null;
    }

    // ------------------------------------------------------------------
    // Dispatch & configuration
    // ------------------------------------------------------------------

    private void dispatch(Game game, MatchEventScheduler scheduler, List<EventSignal> signals) {
        for (EventSignal signal : signals) {
            MapEventType type = registry.get(signal.event().typeId());
            if (type == null) continue;
            MapEventContext context = new MapEventContext(game, game.getTickCounter(), configFor(type), random);
            try {
                scheduler.dispatch(signal, context);
            } catch (RuntimeException ex) {
                if (plugin != null) {
                    plugin.getLogger().severe("Map event '" + signal.event().typeId() + "' "
                            + signal.phase() + " failed: " + ex);
                }
            }
        }
    }

    /**
     * Resolves a type's declared config keys from {@code settings.yml}: a
     * per-type override {@code map_events.<type>.<key>} wins over the legacy
     * shared key {@code map_events.<key>}, which wins over the spec default.
     */
    private Map<String, Object> configFor(MapEventType type) {
        Map<String, Object> config = new LinkedHashMap<>(type.configSpec());
        Set<String> known = Settings.keys();
        for (String key : type.configSpec().keySet()) {
            String scoped = "map_events." + type.id() + "." + key;
            String flat = "map_events." + key;
            if (known.contains(scoped)) config.put(key, Settings.raw(scoped));
            else if (known.contains(flat)) config.put(key, Settings.raw(flat));
        }
        return config;
    }
}
