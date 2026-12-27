/**
 * Public, stable API of TowerWarsReborn for third-party plugins.
 *
 * <p>This package and {@code io.github.pako25.towerWars.api.event} are the only
 * supported compile-time dependency for external plugins. Everything in here is
 * either an interface, an immutable record snapshot, a public enum or a Bukkit
 * event; no internal manager, {@code TWPlayer}, {@code Game}, {@code Track} or
 * mutable live collection is exposed.</p>
 *
 * <p>Get the live service through Bukkit's services manager:</p>
 * <pre>{@code
 * TowerWarsService service = Bukkit.getServicesManager().load(TowerWarsService.class);
 * }</pre>
 *
 * <p>All snapshots are detached copies taken at call time: they never change
 * when the underlying match continues, and their collections are unmodifiable.
 * Custom events are documented individually; cancellable events are fired
 * <em>before</em> the corresponding state change and a cancelled event leaves
 * the game state, player balances and inventories untouched.</p>
 */
package io.github.pako25.towerWars.api;
