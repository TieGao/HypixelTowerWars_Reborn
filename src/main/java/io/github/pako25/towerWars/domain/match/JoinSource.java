package io.github.pako25.towerWars.domain.match;

/** Entry point through which a player requested to join a queue. */
public enum JoinSource {
    /** {@code /towerwars join}. */
    COMMAND,
    /** Right-clicking a managed join sign. */
    SIGN,
    /** {@code /towerwars party join}. */
    PARTY,
    /** Server-internal recovery or test harness; no player permission gate. */
    INTERNAL
}
