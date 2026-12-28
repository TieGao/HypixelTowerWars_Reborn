package io.github.pako25.towerWars.domain.match;

/** Structured outcome of any queue-join attempt. */
public enum JoinResult {
    SUCCESS,
    NO_PERMISSION,
    NOT_IDLE,
    ARENA_NOT_FOUND,
    ARENA_DISABLED,
    ARENA_OCCUPIED,
    TEAMS_DISABLED,
    MODE_CONFLICT,
    ALREADY_IN_QUEUE,
    QUEUE_FULL,
    MEMBER_OFFLINE,
    MEMBER_BUSY,
    /** A third-party plugin cancelled the join through TowerWarsPlayerJoinQueueEvent. */
    CANCELLED,
    /** A multi-player Core party can only queue in team mode, not as solo lanes. */
    PARTY_MODE_CONFLICT,
    INTERNAL_ERROR
}
