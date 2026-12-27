/**
 * Custom Bukkit events fired by TowerWarsReborn.
 *
 * <p>Every event in this package is a normal synchronous Bukkit
 * {@link org.bukkit.event.Event}: register a listener with
 * {@code plugin.getServer().getPluginManager().registerEvents(listener, plugin)}
 * and annotate handlers with {@code @EventHandler}. Events are always fired on
 * the server's primary thread.</p>
 *
 * <h2>Cancellable events</h2>
 * <p>{@code TowerWarsPlayerJoinQueueEvent}, {@code TowerWarsTowerPlaceEvent},
 * {@code TowerWarsTowerUpgradeEvent}, {@code TowerWarsTowerSellEvent},
 * {@code TowerWarsMobSummonEvent}, {@code TowerWarsSkillSelectEvent} and
 * {@code TowerWarsSkillCastEvent} implement {@link org.bukkit.event.Cancellable}
 * and are fired <b>before</b> the corresponding state change. Cancelling one
 * aborts the whole action: no gold, stock, cooldown, queue entry or game state
 * is changed. No result message is sent to the player for a cancelled action,
 * so a restricting plugin may send its own explanation.</p>
 *
 * <h2>Notification events</h2>
 * <p>{@code TowerWarsGameStartEvent}, {@code TowerWarsGameEndEvent},
 * {@code TowerWarsLaneEliminatedEvent}, {@code TowerWarsPartyCreateEvent},
 * {@code TowerWarsPartyDisbandEvent}, {@code TowerWarsReconnectStartEvent},
 * {@code TowerWarsReconnectRestoreEvent} and
 * {@code TowerWarsReconnectExpireEvent} are fired after the state change has
 * been applied and are not cancellable.</p>
 */
package io.github.pako25.towerWars.api.event;
