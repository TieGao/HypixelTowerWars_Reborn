package io.github.pako25.towerWars.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fired after a new party has been created (the first invite was accepted and
 * the party now has at least two members). Notification only.
 */
public final class TowerWarsPartyCreateEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID partyId;
    private final UUID leaderId;
    private final List<UUID> memberIds;

    /**
     * @param partyId   stable id of the new party
     * @param leaderId  leader of the party (the inviter)
     * @param memberIds all party members, leader first
     */
    public TowerWarsPartyCreateEvent(@NotNull UUID partyId, @NotNull UUID leaderId,
                                     @NotNull List<UUID> memberIds) {
        this.partyId = Objects.requireNonNull(partyId, "partyId");
        this.leaderId = Objects.requireNonNull(leaderId, "leaderId");
        this.memberIds = List.copyOf(Objects.requireNonNull(memberIds, "memberIds"));
    }

    public @NotNull UUID getPartyId() {
        return partyId;
    }

    public @NotNull UUID getLeaderId() {
        return leaderId;
    }

    /** Unmodifiable party member UUIDs, leader first. */
    public @NotNull List<UUID> getMemberIds() {
        return memberIds;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
