package io.github.pako25.towerWars.arena.MobData;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.config.CustomConfig;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class MobStates {
    private final HashMap<MobType, MobState> mobStates = new HashMap<>();
    private float powerCreepHealthMultiplyer = 1;

    public MobStates() {
        loadDefaultMobStates();
    }

    private void loadDefaultMobStates() {
        FileConfiguration cfg = CustomConfig.getFileConfiguration("mobConfig");
        // P2-02: strict catalog validation at startup (unknown ability/tag/key
        // ids fail loudly with a location-prefixed message instead of silently
        // skipping the mob's abilities).
        io.github.pako25.towerWars.domain.mob.MobCatalog.fromFlatConfig(cfg.getValues(true));

        for (String key : cfg.getKeys(false)) {
            Material material = Material.valueOf(cfg.getString(key + ".shop_material"));
            String name = cfg.getString(key + ".name");
            int cost = cfg.getInt(key + ".cost");
            int health = cfg.getInt(key + ".health");
            double speed = cfg.getDouble(key + ".speed");
            int income = cfg.getInt(key + ".income");
            String entityTypeString = cfg.getString(key + ".entity_type");
            String category = cfg.getString(key + ".category");
            boolean unsummonable = cfg.getBoolean(key + ".unsummonable");
            MobType mobType = MobType.valueOf(key);

            mobStates.put(mobType, new MobState(material, name, cost, health, speed, income, category.equals("advanced"), mobType, EntityType.valueOf(entityTypeString), cfg, !unsummonable, this));
        }
    }

    public MobState getMobState(MobType mobType) {
        return mobStates.get(mobType);
    }

    public Set<Map.Entry<MobType, MobState>> getEntrySet() {
        return mobStates.entrySet();
    }

    public float getPowerCreepHealthMultiplyer() {
        return powerCreepHealthMultiplyer;
    }

    /**
     * Restores the round-start state: drops power creep and every per-track
     * monster summon counter (health/speed/income bonuses from the previous
     * round must not carry over). Team economy lives on {@code TeamState}, not
     * here, so this reset never touches gold, income or stock.
     */
    public void reset() {
        mobStates.clear();
        powerCreepHealthMultiplyer = 1;
        loadDefaultMobStates();
    }

    public void multiplyPowerCreepMultiplyer(float multiplyer) {
        // Keep the factor strictly above -1: a value <= -1 would zero out or
        // invert every monster's health. Non-finite config values are ignored.
        float safeMultiplier = Float.isFinite(multiplyer) ? Math.max(-0.999f, multiplyer) : 0f;
        powerCreepHealthMultiplyer = powerCreepHealthMultiplyer * (1 + safeMultiplier);
    }
}
