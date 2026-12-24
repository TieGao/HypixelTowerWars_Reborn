package io.github.pako25.towerWars.domain.mapevent;

import java.util.Map;

/**
 * Pure-Java target resolution hook for a map event type.
 *
 * <p>Returns the per-occurrence parameters (which become
 * {@link ScheduledEvent#params()}), or {@code null} when the match currently
 * offers no valid target.</p>
 */
@FunctionalInterface
public interface TargetSelector {

    Map<String, Object> select(MapEventContext context, Map<String, Object> config);
}
