package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.tower.TowerType;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per-tower doctrine used by the companion AI:
 * <ul>
 *   <li><b>cost efficiency</b> rating (1..5) for EARLY / MID / LATE;</li>
 *   <li><b>function tags</b> (what the tower does: splash, slow, burn, weakness, ...);</li>
 *   <li><b>counter cards</b>: which monster threat tags this tower answers;</li>
 *   <li><b>preferred stages</b> and prestige branch preference.</li>
 * </ul>
 * Pure data so it can be unit tested and reused without a Bukkit runtime.
 */
public final class CompanionTowerDoctrine {

    private CompanionTowerDoctrine() {
    }

    public enum Function {
        CHEAP_DPS, SINGLE_TARGET, SPLASH, SLOW, BURN, WEAKNESS, TELEPORT,
        SUPPORT_PROTECT, SUPPORT_BUFF, PIERCE, RAMP_DPS, ABILITY_DISRUPT,
        LONG_RANGE, BOSS_KILLER, SWARM_CLEAR
    }

    public record Entry(TowerType type,
                        int earlyEfficiency,
                        int midEfficiency,
                        int lateEfficiency,
                        Set<Function> functions,
                        Set<CompanionThreat> counters,
                        Set<CompanionStage> preferredStages,
                        String counterCard) {
        public Entry {
            if (type == null) throw new IllegalArgumentException("type is required");
            earlyEfficiency = clamp(efficiencyOr(earlyEfficiency));
            midEfficiency = clamp(efficiencyOr(midEfficiency));
            lateEfficiency = clamp(efficiencyOr(lateEfficiency));
            functions = functions == null ? Set.of() : Set.copyOf(functions);
            counters = counters == null ? Set.of() : Set.copyOf(counters);
            preferredStages = preferredStages == null ? Set.of() : Set.copyOf(preferredStages);
            counterCard = counterCard == null ? "" : counterCard;
        }

        public int efficiency(CompanionStage stage) {
            if (stage == CompanionStage.EARLY) return earlyEfficiency;
            if (stage == CompanionStage.MID) return midEfficiency;
            return lateEfficiency;
        }
    }

    /** Core combat towers every lane wants before luxury support towers. */
    public static final List<TowerType> CORE_TYPES = List.of(
            TowerType.ARCHER, TowerType.SLIME, TowerType.MAGMA,
            TowerType.GUARDIAN, TowerType.TESLA, TowerType.WITCH);

    public static final List<TowerType> SUPPORT_TYPES = List.of(
            TowerType.VILLAGER, TowerType.ENDERMAN);

    private static final Map<TowerType, Entry> ENTRIES = new EnumMap<>(TowerType.class);

    static {
        register(new Entry(TowerType.ARCHER, 5, 4, 4,
                EnumSet.of(Function.CHEAP_DPS, Function.SINGLE_TARGET),
                EnumSet.of(CompanionThreat.DODGER, CompanionThreat.FAST, CompanionThreat.TANK),
                EnumSet.of(CompanionStage.EARLY, CompanionStage.MID, CompanionStage.LATE),
                "前期主力单体输出；狙击处理高血量/闪避怪，机枪清杂"));
        register(new Entry(TowerType.SLIME, 4, 4, 3,
                EnumSet.of(Function.SPLASH, Function.SLOW, Function.SWARM_CLEAR),
                EnumSet.of(CompanionThreat.SWARM, CompanionThreat.FAST, CompanionThreat.SPLITTER),
                EnumSet.of(CompanionStage.EARLY, CompanionStage.MID, CompanionStage.LATE),
                "范围伤害+减速：克制成群小怪、快速怪和分裂怪"));
        register(new Entry(TowerType.MAGMA, 3, 5, 4,
                EnumSet.of(Function.SPLASH, Function.BURN, Function.SWARM_CLEAR),
                EnumSet.of(CompanionThreat.SWARM, CompanionThreat.SPLITTER, CompanionThreat.TANK),
                EnumSet.of(CompanionStage.MID, CompanionStage.LATE),
                "中期范围灼烧核心；狱火按最大生命灼烧克制高血量"));
        register(new Entry(TowerType.WITCH, 2, 4, 5,
                EnumSet.of(Function.WEAKNESS),
                EnumSet.of(CompanionThreat.ARMORED, CompanionThreat.TANK, CompanionThreat.HEALER, CompanionThreat.BOSS),
                EnumSet.of(CompanionStage.MID, CompanionStage.LATE),
                "削弱防御放大全队伤害，后期克制重甲/高血量/治疗群"));
        register(new Entry(TowerType.GUARDIAN, 2, 4, 5,
                EnumSet.of(Function.PIERCE, Function.SINGLE_TARGET, Function.ABILITY_DISRUPT),
                EnumSet.of(CompanionThreat.HEALER, CompanionThreat.ABILITY_CASTER, CompanionThreat.SPLITTER, CompanionThreat.TANK),
                EnumSet.of(CompanionStage.MID, CompanionStage.LATE),
                "直线穿透爆发；疲劳封禁治疗/重生/控场技能，克制技能怪"));
        register(new Entry(TowerType.TESLA, 3, 5, 5,
                EnumSet.of(Function.RAMP_DPS, Function.SINGLE_TARGET, Function.LONG_RANGE, Function.BOSS_KILLER),
                EnumSet.of(CompanionThreat.BOSS, CompanionThreat.TANK, CompanionThreat.DODGER, CompanionThreat.HEALER),
                EnumSet.of(CompanionStage.MID, CompanionStage.LATE),
                "长射程单体递增伤害；专杀高血量Boss/坦克/闪避怪"));
        register(new Entry(TowerType.VILLAGER, 1, 2, 5,
                EnumSet.of(Function.SUPPORT_PROTECT, Function.SUPPORT_BUFF),
                EnumSet.of(CompanionThreat.ABILITY_CASTER, CompanionThreat.BOSS),
                EnumSet.of(CompanionStage.LATE),
                "后期辅助：免疫蛛网/眩晕/致盲并给相邻塔加速，对策控制怪"));
        register(new Entry(TowerType.ENDERMAN, 1, 2, 5,
                EnumSet.of(Function.TELEPORT, Function.SINGLE_TARGET, Function.BOSS_KILLER),
                EnumSet.of(CompanionThreat.FAST, CompanionThreat.BOSS, CompanionThreat.TANK),
                EnumSet.of(CompanionStage.LATE),
                "后期对策：传送回退+百分比伤害，拖住快速怪和Boss"));
    }

    private static void register(Entry entry) {
        ENTRIES.put(entry.type(), entry);
    }

    private static int clamp(int value) {
        return Math.max(1, Math.min(5, value));
    }

    private static int efficiencyOr(int value) {
        return value <= 0 ? 1 : value;
    }

    public static Entry entry(TowerType type) {
        return type == null ? null : ENTRIES.get(type);
    }

    /** Number of active threat tags this tower type answers. */
    public static int counterMatches(TowerType type, Set<CompanionThreat> threats) {
        Entry entry = entry(type);
        if (entry == null || threats == null || threats.isEmpty()) return 0;
        int matches = 0;
        for (CompanionThreat threat : threats) {
            if (entry.counters().contains(threat)) matches++;
        }
        return matches;
    }

    /** Preferred prestige branch for the observed threats (1 = first branch, 2 = second). */
    public static int preferredPrestigeBranch(TowerType type, Set<CompanionThreat> threats) {
        if (type == null) return 1;
        Set<CompanionThreat> active = threats == null ? Set.of() : threats;
        return switch (type) {
            case ARCHER -> (active.contains(CompanionThreat.TANK) || active.contains(CompanionThreat.BOSS)
                    || active.contains(CompanionThreat.HEALER)) ? 1 : 2;
            case SLIME -> (active.contains(CompanionThreat.FAST) || active.contains(CompanionThreat.BOSS)) ? 1 : 2;
            case MAGMA -> (active.contains(CompanionThreat.TANK) || active.contains(CompanionThreat.ARMORED)) ? 1 : 2;
            case GUARDIAN -> (active.contains(CompanionThreat.HEALER) || active.contains(CompanionThreat.ABILITY_CASTER)
                    || active.contains(CompanionThreat.SPLITTER) || active.contains(CompanionThreat.BOSS)) ? 2 : 1;
            case TESLA -> (active.contains(CompanionThreat.BOSS) || active.contains(CompanionThreat.TANK)
                    || active.contains(CompanionThreat.HEALER)) ? 1 : 2;
            default -> 1;
        };
    }
}
