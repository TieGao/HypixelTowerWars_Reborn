package io.github.pako25.towerWars.application.session;

import java.util.UUID;

/** Minimal identity contract for an entry owned by {@link PlayerSessionService}. */
public interface SessionParticipant {

    UUID id();
}
