package io.github.pako25.towerWars.domain.mapevent;

/** Pure-Java hook invoked when a scheduled map event reaches its warning tick. */
@FunctionalInterface
public interface OnWarning {

    void warn(MapEventContext context, ScheduledEvent event);
}
