package io.github.pako25.towerWars.domain.mode;

/** Decides whether a match is decided by the surviving lanes. */
public interface WinCondition {

    String id();

    boolean isMatchOver(int aliveTracks);
}
