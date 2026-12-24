package io.github.pako25.towerWars.infrastructure.ownership;

import io.github.pako25.towerWars.domain.ownership.EntityOwnership;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Writes and reads {@link EntityOwnership} on entity PDC.
 *
 * <p>Tagged entities are non-persistent by default; their arena chunk ticket
 * keeps them alive while the match owns them. Cleaners can then distinguish
 * plugin entities from map decorations without global UUID sets.</p>
 */
public final class EntityOwnershipPdc {

    private EntityOwnershipPdc() {
    }

    private static NamespacedKey key(Plugin plugin, String name) {
        return new NamespacedKey(plugin, name);
    }

    public static void tag(Entity entity, Plugin plugin, EntityOwnership ownership) {
        if (entity == null || plugin == null || ownership == null) return;
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.set(key(plugin, EntityOwnership.PDC_OWNER_MATCH), PersistentDataType.STRING,
                ownership.ownerMatch());
        pdc.set(key(plugin, EntityOwnership.PDC_KIND), PersistentDataType.STRING,
                ownership.kind());
        entity.setPersistent(false);
    }

    public static EntityOwnership read(Entity entity, Plugin plugin) {
        if (entity == null || plugin == null) return null;
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        String owner = pdc.get(key(plugin, EntityOwnership.PDC_OWNER_MATCH), PersistentDataType.STRING);
        String kind = pdc.get(key(plugin, EntityOwnership.PDC_KIND), PersistentDataType.STRING);
        if (owner == null || kind == null) return null;
        return new EntityOwnership(owner, kind);
    }

    public static boolean ownedBy(Entity entity, Plugin plugin, String matchId) {
        EntityOwnership ownership = read(entity, plugin);
        return ownership != null && ownership.ownedBy(matchId);
    }

    public static boolean isPluginEntity(Entity entity, Plugin plugin) {
        return read(entity, plugin) != null;
    }
}
