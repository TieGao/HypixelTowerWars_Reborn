package io.github.pako25.towerWars.domain.mapevent;

import java.util.Objects;

/** A phase transition emitted by {@link MatchEventScheduler#tick(int)}. */
public record EventSignal(ScheduledEvent event, Phase phase) {

    public enum Phase {
        WARNING,
        IMPACT
    }

    public EventSignal {
        Objects.requireNonNull(event, "event must not be null");
        Objects.requireNonNull(phase, "phase must not be null");
    }
}
