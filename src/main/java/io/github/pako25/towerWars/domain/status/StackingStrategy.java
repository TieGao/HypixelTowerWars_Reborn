package io.github.pako25.towerWars.domain.status;

/** Defines how a repeated application of the same status effect combines with the active one. */
public enum StackingStrategy {
    /** Keep the stronger amplifier/duration (a weaker re-application is ignored). */
    STRONGEST_WINS,
    /** Re-apply and refresh the timer to the longer of old/new duration. */
    REFRESH,
    /** Add amplifiers up to {@link StatusEffectContainer#MAX_AMPLIFIER}. */
    STACK_AMPLIFIER,
    /** Add durations together while keeping the stronger amplifier. */
    STACK_DURATION
}
