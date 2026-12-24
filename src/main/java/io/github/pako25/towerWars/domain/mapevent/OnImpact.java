package io.github.pako25.towerWars.domain.mapevent;

/** Pure-Java hook invoked when a scheduled map event reaches its impact tick. */
@FunctionalInterface
public interface OnImpact {

    void impact(MapEventContext context, ScheduledEvent event);
}
