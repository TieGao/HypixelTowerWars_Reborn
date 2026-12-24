package io.github.pako25.towerWars.content.skill;

/** Port for sending a lang key (with optional arguments) to a recipient id. */
@FunctionalInterface
public interface MessageSender {

    void send(String recipientId, String key, Object... args);
}
