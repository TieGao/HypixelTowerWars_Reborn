package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobData.MobState;
import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.tower.Tower;
import io.github.pako25.towerWars.tower.TowerType;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@link CompanionMarket} backed by the live {@code towerConfig.yml} /
 * {@code mobConfig.yml} prices of one lane.
 *
 * <p>Prices are read on every decision instead of being cached, so a
 * {@code /towerwars config reload} is picked up by the next companion tick.
 * The shop-form resolution mirrors {@code SummonMobInventory}: locked monsters
 * stay hidden, and an advanced monster replaces its basic form once the lane's
 * income unlocks that evolution.</p>
 */
public final class LiveCompanionMarket implements CompanionMarket {

    private final MobStates mobStates;

    public LiveCompanionMarket(MobStates mobStates) {
        this.mobStates = mobStates;
    }

    @Override
    public int towerCost(TowerType type, int level, int prestige) {
        if (type == null) return Integer.MAX_VALUE;
        int cost = Tower.getTowerBuyCost(type, level, prestige);
        return cost <= 0 ? Integer.MAX_VALUE : cost;
    }

    @Override
    public int towerRange(TowerType type, int level, int prestige) {
        if (type == null) return 8;
        FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
        if (cfg == null) return 8;
        String path = prestige == 0
                ? type.name() + ".levels." + level
                : type.name() + ".prestiges." + prestige;
        int range = cfg.getInt(path + ".range", 8);
        return range > 0 ? range : 8;
    }

    @Override
    public List<MobOffer> mobOffers(int income) {
        if (mobStates == null) return List.of();
        List<MobOffer> offers = new ArrayList<>();
        for (MobType baseType : MobType.values()) {
            MobState state = mobStates.getMobState(baseType);
            if (state == null || !state.isSummonable() || state.isAdvanced()) continue;
            // Same unlock gate as the summon menu: the shop entry is a barrier
            // until the lane's income reaches incomeToUnlock.
            if (state.getIncomeToUnlock() > income) continue;
            // Mirrors the shop: an unlocked evolution replaces its basic form.
            MobState shopState = state;
            int evolveAt = state.getIncomeToPrestige();
            if (evolveAt > 0 && evolveAt < income) {
                MobState advanced = mobStates.getMobState(state.getAdvancedForm());
                if (advanced != null && advanced.isSummonable()) shopState = advanced;
            }
            int cost = shopState.getCost(income);
            int gain = shopState.getIncome(income);
            if (cost <= 0) continue;
            boolean infinite = shopState.getMobType() == MobType.DEATH_RIDER;
            offers.add(new MobOffer(shopState.getMobType(), cost, gain, infinite, baseType));
        }
        return offers;
    }

    /**
     * Resolves the base (shop) monster behind a summoned/evolved form, so the
     * companion can keep an auto-summon selection keyed like a player's.
     */
    public MobType baseTypeFor(MobType summonedType) {
        if (mobStates == null || summonedType == null) return null;
        MobState state = mobStates.getMobState(summonedType);
        if (state == null || !state.isSummonable()) return null;
        if (!state.isAdvanced()) return summonedType;
        for (Map.Entry<MobType, MobState> entry : mobStates.getEntrySet()) {
            MobState candidate = entry.getValue();
            if (candidate == null || candidate.isAdvanced() || !candidate.isSummonable()) continue;
            if (candidate.getAdvancedForm() == summonedType) return entry.getKey();
        }
        return null;
    }

    /** True when the tower config still has this tower; used to skip removed content. */
    public boolean hasTower(TowerType type) {
        if (type == null) return false;
        FileConfiguration cfg = CustomConfig.getFileConfiguration("towerConfig");
        return cfg != null && cfg.isConfigurationSection(type.name());
    }
}
