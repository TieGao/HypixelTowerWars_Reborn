package io.github.pako25.towerWars.application.event;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;

/**
 * Single dispatch point for all custom TowerWars Bukkit events.
 *
 * <p>Business code calls {@link #fire(Event)} for notification events and
 * {@link #fireCancellable(Event)} for cancellable actions. The actual
 * {@link org.bukkit.plugin.PluginManager#callEvent(Event)} call lives behind the
 * {@link Sink} port so the composition root can plug in the Bukkit bridge while
 * plain JVM tests plug in a recording/cancelling sink. When no sink is bound
 * (for example in unit tests that construct internal objects directly) firing
 * is a no-op and cancellable actions are allowed.</p>
 */
public final class GameEvents {

    /** Receives every event fired through this class. */
    @FunctionalInterface
    public interface Sink {
        void call(Event event);
    }

    private static volatile Sink sink;

    private GameEvents() {
    }

    /** Binds the event sink; {@code null} clears it. */
    public static void bind(Sink eventSink) {
        sink = eventSink;
    }

    public static boolean isBound() {
        return sink != null;
    }

    /** Fires a notification event. No-op when no sink is bound. */
    public static void fire(Event event) {
        Sink current = sink;
        if (current != null && event != null) {
            current.call(event);
        }
    }

    /**
     * Fires a cancellable event before its state change.
     *
     * @return {@code true} when the action may proceed, {@code false} when a
     *         listener cancelled the event (the caller must then leave every
     *         piece of state, balance and cooldown untouched)
     */
    public static boolean fireCancellable(Event event) {
        if (!(event instanceof Cancellable cancellable)) {
            throw new IllegalArgumentException(
                    "Cancellable event required, got " + (event == null ? "null" : event.getClass().getName()));
        }
        fire(event);
        return !cancellable.isCancelled();
    }
}
