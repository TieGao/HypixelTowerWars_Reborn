package io.github.pako25.towerWars.arena.MobData;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.config.CustomConfig;
import io.github.pako25.towerWars.lang.Lang;
import io.github.pako25.towerWars.util.MobEvolutionMath;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public class MobState {
    private final int maxSummonCountForBonus;
    private final int deathRiderMaxSummons;
    private final double deathRiderHealthPercentPerSummon;
    private final double deathRiderSpeedPerSummon;
    private final double costMultiplier;
    private final double incomeMultiplier;
    private final int incomeEvolutionBase;
    private final int maxEvolution;
    private final double unlockCostFraction;
    private final int ghastEvolutionIncome;
    private final Material material;
    private final String name;
    private final int cost;
    private final int health;
    private final double speed;
    private final int income;
    private final boolean isAdvanced;
    private int incomeToPrestige;
    private int incomeToUnlock;
    private MobType advancedForm;
    private final MobType mobType;
    private final EntityType entityType;
    private int summonCount = 0;
    private final boolean summonable;
    private final MobStates mobStates;

    public MobState(Material material, String name, int cost, int health, double speed, int income, boolean isAdvanced, MobType mobType, EntityType entityType, FileConfiguration cfg, boolean summonable, MobStates mobStates) {
        this.material = material;
        this.name = name;
        this.cost = cost;
        this.health = health;
        this.speed = speed;
        this.income = income;
        this.isAdvanced = isAdvanced;
        this.mobType = mobType;
        this.entityType = entityType;
        this.summonable = summonable;
        this.mobStates = mobStates;

        // Tunable effect numbers come from effects.yml (see that file for the
        // documentation of every key). Defaults equal the old hardcoded values.
        FileConfiguration effects = effectsConfig();
        // Defensive runtime clamps: the config may have been hand-edited (or
        // written by an older build), so a bad value must degrade gracefully
        // instead of dividing by zero / spinning forever.
        this.maxSummonCountForBonus = Math.max(1,
                effectsInt(effects, "summoning_bonus.max_summons_for_bonus", 300));
        this.deathRiderMaxSummons = Math.max(1,
                effectsInt(effects, "death_rider.max_summons_for_bonus", 300));
        this.deathRiderHealthPercentPerSummon = finiteOr(
                effectsDouble(effects, "death_rider.health_percent_per_summon", 0.03), 0.03);
        this.deathRiderSpeedPerSummon = finiteOr(
                effectsDouble(effects, "death_rider.speed_per_summon", 0.1), 0.1);
        this.costMultiplier = finiteOr(
                effectsDouble(effects, "mob_evolution.cost_multiplier", 1.7), 1.7);
        this.incomeMultiplier = finiteOr(
                effectsDouble(effects, "mob_evolution.income_multiplier", 1.5), 1.5);
        this.incomeEvolutionBase = Math.max(1,
                effectsInt(effects, "mob_evolution.income_evolution_base", 16));
        this.maxEvolution = Math.max(0,
                effectsInt(effects, "mob_evolution.max_evolution", 5));
        this.unlockCostFraction = finiteOr(
                effectsDouble(effects, "mob_evolution.unlock_cost_fraction", 0.2), 0.2);
        this.ghastEvolutionIncome = Math.max(0,
                effectsInt(effects, "mob_evolution.ghast_evolution_income", 400000));

        if (!isAdvanced) {
            advancedForm = MobType.valueOf(cfg.getString(mobType.name() + ".evolution"));
            // 0.3: "Ghast: Income to evolve into death rider increased from
            // 200 000 to 400 000". The evolution's own shop cost (500 000) is
            // not the unlock threshold.
            incomeToPrestige = mobType == MobType.GHAST
                    ? ghastEvolutionIncome
                    : cfg.getInt(advancedForm.name() + ".cost");
            incomeToUnlock = (int) (cost * unlockCostFraction);
        }
    }

    private static FileConfiguration effectsConfig() {
        try {
            return CustomConfig.getFileConfiguration("effects");
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static double effectsDouble(FileConfiguration effects, String key, double def) {
        return effects == null ? def : effects.getDouble(key, def);
    }

    private static int effectsInt(FileConfiguration effects, String key, int def) {
        return effects == null ? def : effects.getInt(key, def);
    }

    private static double finiteOr(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }

    public Material getMaterial() {
        return material;
    }

    public String getName() {
        return name;
    }

    public int getCost(int playerIncome) {
        int incomeEvolution = getIncomeEvolution(playerIncome);
        if (incomeEvolution == 0) return cost;
        return (int) (cost * Math.pow(costMultiplier, incomeEvolution));
    }

    public int getHealth() {
        return (int) (health * mobStates.getPowerCreepHealthMultiplyer()) + getSummoningBonusHealth();
    }

    public double getSpeed() {
        return speed + getSummoningBonusSpeed();
    }

    public int getIncome(int playerIncome) {
        int incomeEvolution = getIncomeEvolution(playerIncome);
        if (incomeEvolution == 0) return income;
        return (int) (income * Math.pow(incomeMultiplier, incomeEvolution)) + getSummoningBonusIncome();
    }

    public boolean isAdvanced() {
        return isAdvanced;
    }

    public int getIncomeToPrestige() {
        return incomeToPrestige;
    }

    public int getIncomeToUnlock() {
        return incomeToUnlock;
    }

    public MobType getAdvancedForm() {
        return advancedForm;
    }

    public MobType getMobType() {
        return mobType;
    }

    public int getSummonCount() {
        return summonCount;
    }

    public void incrementSummon() {
        summonCount++;
    }

    private int getIncomeEvolution(int playerIncome) {
        if (!isAdvanced) return 0;
        return MobEvolutionMath.evolutionStars(cost, incomeEvolutionBase, costMultiplier,
                maxEvolution, playerIncome);
    }

    public String getIncomeEvolutionText(int playerIncome) {
        int incomeEvolution = getIncomeEvolution(playerIncome);
        StringBuilder incomeEvolutionText = new StringBuilder(" ");
        for (int i = 0; i < incomeEvolution; i++) {
            incomeEvolutionText.append("★");
        }
        return incomeEvolutionText.toString();
    }

    public int getIncomeForNextEvolutionByIncome(int playerIncome) {
        if (!isAdvanced) return 0;
        return MobEvolutionMath.nextRequirement(cost, incomeEvolutionBase, costMultiplier,
                maxEvolution, playerIncome);
    }

    /**
     * Localised "summoned bonus" lore lines for the summon menu.
     * Each value is rounded to 2 decimals first (matching the old text) and
     * percentages are then truncated to an integer, exactly like before.
     */
    public List<Component> getSummonedBonusLines(Player player) {
        List<Component> lines = new ArrayList<>();

        int bonusHealth = getSummoningBonusHealth();
        if (bonusHealth > 0) lines.add(Lang.c(player, "inv.summon.bonus.health", bonusHealth));

        float bonusSpeed = getSummoningBonusSpeed();
        if (bonusSpeed > 0) lines.add(Lang.c(player, "inv.summon.bonus.speed", format2(bonusSpeed)));

        int bonusIncome = getSummoningBonusIncome();
        if (bonusIncome > 0) lines.add(Lang.c(player, "inv.summon.bonus.income", bonusIncome));

        float bonusHealing = getSummoningBonusHealingFactor();
        if (bonusHealing > 0) lines.add(Lang.c(player, "inv.summon.bonus.healing", percent(bonusHealing)));

        float bonusSlow = getSummoningBonusSlowFactor();
        if (bonusSlow > 0) lines.add(Lang.c(player, "inv.summon.bonus.slow", percent(bonusSlow)));

        float bonusBlind = getSummoningBonusBlindFactor();
        if (bonusBlind > 0) lines.add(Lang.c(player, "inv.summon.bonus.blind", percent(bonusBlind)));

        float bonusTpDistance = getSummoningBonusTpDistanceFactor();
        if (bonusTpDistance > 0) lines.add(Lang.c(player, "inv.summon.bonus.tp", percent(bonusTpDistance)));

        float bonusStunRange = getSummoningBonusStunRange();
        if (bonusStunRange > 0) lines.add(Lang.c(player, "inv.summon.bonus.stun", percent(bonusStunRange)));

        if (lines.isEmpty()) lines.add(Lang.c(player, "inv.summon.bonus.none"));
        return lines;
    }

    private static String format2(float value) {
        return new BigDecimal(Float.toString(value)).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static int percent(float value) {
        return (int) (Float.parseFloat(format2(value)) * 100);
    }

    public EntityType getEntityType() {
        return entityType;
    }

    public boolean isSummonable() {
        return summonable;
    }

    private int getSummoningBonusHealth() {
        if (mobType == MobType.DEATH_RIDER) {
            // "Gain 3% health per summon" (Full Guide tooltip / namu); the 0.4
            // announcement text says 5%. The in-game tooltip is the primary
            // source here, so 3% (effects.death_rider.health_percent_per_summon).
            return (int) (health * deathRiderHealthPercentPerSummon
                    * Math.min(summonCount, deathRiderMaxSummons));
        }
        if (!(mobType == MobType.WITHER_SKELETON || mobType == MobType.GOLD_ZOMBIE
                || mobType == MobType.DIAMOND_ZOMBIE))
            return 0;
        float amplifier = (float) (Math.min(summonCount, maxSummonCountForBonus)) / maxSummonCountForBonus;
        return (int) (health * amplifier);
    }

    public float getSummoningBonusSpeed() {
        if (mobType == MobType.DEATH_RIDER) {
            // "Gain 0.1 speed per summon", capped at death_rider.max_summons_for_bonus.
            return (float) (deathRiderSpeedPerSummon * Math.min(summonCount, deathRiderMaxSummons));
        }
        if (!(mobType == MobType.RAINBOW_SHEEP || mobType == MobType.RUNNING_IRON_GOLEM || mobType == MobType.MAD_COW))
            return 0;
        float amplifier = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus * 3);
        return (float) (speed * amplifier);
    }

    public int getSummoningBonusIncome() {
        if (!(mobType == MobType.PIGGY_BANK || mobType == MobType.MAD_COW)) return 0;
        float amplifier = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus * 3);
        return (int) (income * amplifier);
    }

    public float getSummoningBonusHealingFactor() {
        if (!(mobType == MobType.HIGH_PRIEST)) return 0;
        float factor = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus * 2);
        return factor;
    }

    public float getSummoningBonusSlowFactor() {
        if (!(mobType == MobType.SPIDER_JOCKEY)) return 0;
        float factor = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus * 2);
        return factor;
    }

    public float getSummoningBonusBlindFactor() {
        if (!(mobType == MobType.SQUID)) return 0;
        float factor = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus * 2);
        return factor;
    }

    public float getSummoningBonusTpDistanceFactor() {
        if (!(mobType == MobType.ENDERMITE)) return 0;
        float factor = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus);
        return factor;
    }

    public float getSummoningBonusStunRange() {
        if (!(mobType == MobType.CHARGED_CREEPER)) return 0;
        float factor = (float) (Math.min(summonCount, maxSummonCountForBonus)) / (maxSummonCountForBonus * 3);
        return factor;
    }
}
