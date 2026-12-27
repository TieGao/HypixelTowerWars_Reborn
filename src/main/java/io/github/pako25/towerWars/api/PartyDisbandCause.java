package io.github.pako25.towerWars.api;

/** Why a party was dissolved, as reported by a party-disband event. */
public enum PartyDisbandCause {
    /** The leader explicitly disbanded the party. */
    DISBANDED,
    /** A member left and fewer than two members remained. */
    MEMBER_LEFT,
    /** A member was kicked and fewer than two members remained. */
    MEMBER_KICKED
}
