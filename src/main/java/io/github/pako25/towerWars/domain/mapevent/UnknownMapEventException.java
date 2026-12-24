package io.github.pako25.towerWars.domain.mapevent;

import java.util.Collection;
import java.util.List;

/** Raised when looking up an event id that is not present in a {@link MapEventRegistry}. */
public final class UnknownMapEventException extends IllegalArgumentException {

    private final String typeId;
    private final List<String> availableIds;

    public UnknownMapEventException(String typeId, Collection<String> availableIds) {
        super("Unknown map event type '" + typeId + "'. Available types: "
                + String.join(", ", availableIds == null ? List.of() : availableIds));
        this.typeId = typeId;
        this.availableIds = availableIds == null
                ? List.of()
                : List.copyOf(availableIds);
    }

    public String typeId() {
        return typeId;
    }

    public List<String> availableIds() {
        return availableIds;
    }
}
