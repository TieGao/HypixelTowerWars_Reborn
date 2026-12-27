package io.github.pako25.towerWars.api.event;

import io.github.pako25.towerWars.api.PartyDisbandCause;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fired after a party has been dissolved (explicit disband, or a member left or
 * was kicked and fewer than two members remained). Notification only.
 */
public final class TowerWarsPartyDisbandEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID partyId;
    private final UUID leaderId;
    private final List<UUID> formerMemberIds;
    private final PartyDisbandCause cause;

    /**
     * @param partyId        id of the dissolved party
     * @param leaderId       leader of the party at dissolution time
     * @param formerMemberIds all members the party had before it was dissolved, leader first
     * @param cause          why the party was dissolved
     */
    public TowerWarsPartyDisbandEvent(@NotNull UUID partyId, @NotNull UUID leaderId,
                                      @NotNull List<UUID> formerMemberIds, @NotNull PartyDisbandCause cause) {
        this.partyId = Objects.requireNonNull(partyId, "partyId");
        this.leaderId = Objects.requireNonNull(leaderId, "leaderId");
        this.formerMemberIds = List.copyOf(Objects.requireNonNull(formerMemberIds, "formerMemberIds"));
        this.cause = Objects.requireNonNull(cause, "cause");
    }

    public @NotNull UUID getPartyId() {
        return partyId;
    }

    public @NotNull UUID getLeaderId() {
        return leaderId;
    }

    /** Unmodifiable UUIDs of the members the party had before dissolution, leader first. */
    public @NotNull List<UUID> getFormerMemberIds() {
        return formerMemberIds;
    }

    public @NotNull PartyDisbandCause getCause() {
        return cause;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
