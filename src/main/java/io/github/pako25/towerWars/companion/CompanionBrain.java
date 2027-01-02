package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.tower.TowerType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Deterministic decision core of one companion lane.
 *
 * <p>Pure Java: it only reads the {@link CompanionSituation} snapshot and the
 * {@link CompanionMarket} prices, so the whole behaviour is unit tested without
 * a server. The controller that owns the lane turns the returned plan into a
 * real tower or summon.</p>
 *
 * <p>Tower strategy is stage- and counter-driven through
 * {@link CompanionTowerDoctrine} and {@link CompanionStage}:</p>
 * <ol>
 *   <li><b>EARLY</b>: ignore the reserve until the early tower floor (3) and
 *       rush cheap efficient defence (Archer / Slime, filler Archer) before any
 *       monster spending.</li>
 *   <li><b>MID</b>: complete and upgrade the core combat roster (Magma, Tesla,
 *       Guardian, Witch) using cost-efficiency ratings plus counter cards
 *       derived from the threats actually standing on the lane.</li>
 *   <li><b>LATE</b>: only when rich and late, add the support towers (Villager
 *       against ability casters, Enderman against runners/bosses); otherwise
 *       keep upgrading and specialising maxed towers into the branch that best
 *       answers the observed threats.</li>
 * </ol>
 *
 * <p>Monster spending uses only part of the surplus and locks completely once
 * that surplus reaches half of the next tower-action cost, so the lane always
 * accumulates enough gold to buy its next tower or upgrade instead of getting
 * stuck buying cheap auto-summon monsters forever.</p>
 */
public final class CompanionBrain {

    /** Very cheap opening towers before the lane can afford its core roster. */
    private static final List<TowerType> EARLY_BUILD_ORDER = List.of(
            TowerType.ARCHER, TowerType.SLIME, TowerType.MAGMA);

    /** Full roster order: core combat first, luxury support last. */
    private static final List<TowerType> BUILD_PLAN = List.of(
            TowerType.ARCHER, TowerType.SLIME, TowerType.MAGMA, TowerType.GUARDIAN,
            TowerType.TESLA, TowerType.WITCH, TowerType.VILLAGER, TowerType.ENDERMAN);

    private static final int BOSS_TREASURY_MULTIPLIER = 3;

    private final CompanionDifficulty difficulty;

    public CompanionBrain(CompanionDifficulty difficulty, RandomGenerator random) {
        this.difficulty = difficulty == null ? CompanionDifficulty.NORMAL : difficulty;
    }

    /** Chooses at most one purchase for this tick (tower first, then monster). */
    public CompanionDecision decide(CompanionSituation situation, CompanionMarket market) {
        if (situation == null || market == null) return CompanionDecision.NONE;
        LaneEconomyView lane = situation.lane();
        if (!lane.canAct()) return CompanionDecision.NONE;

        CompanionDecision tower = decideTower(situation, market);
        if (!tower.isEmpty()) return tower;
        return decideMob(situation, market);
    }

    // ------------------------------------------------------------------
    // Towers
    // ------------------------------------------------------------------

    /** Chooses a new tower, a level upgrade or a prestige specialization. */
    public CompanionDecision decideTower(CompanionSituation situation, CompanionMarket market) {
        if (situation == null || market == null) return CompanionDecision.NONE;
        LaneEconomyView lane = situation.lane();
        if (!lane.canAct() || !lane.hasTowerSlot()) return CompanionDecision.NONE;

        int ownTowers = lane.towers();
        int cap = Math.min(difficulty.towerCap(), lane.maxTowers());
        int target = Math.min(difficulty.targetTowers(), cap);
        if (target <= 0) return CompanionDecision.NONE;

        CompanionStage stage = CompanionStage.of(situation, difficulty);
        int earlyFloor = Math.min(difficulty.earlyTowerFloor(), target);
        boolean early = ownTowers < earlyFloor;
        int budget = lane.gold() - (early ? 0 : difficulty.goldReserve());
        if (budget <= 0) return CompanionDecision.NONE;

        if (ownTowers < target) {
            TowerType next = chooseNextTower(situation, market, stage);
            if (next != null) {
                int cost = market.towerCost(next, 1, 0);
                boolean support = isSupportTower(next);
                boolean richForSupport = lane.gold()
                        >= (long) difficulty.goldReserve() + 2L * cost;
                if (!support && isAffordable(cost, budget)) {
                    return buildPlan(next, cost);
                }
                if (support && stage == CompanionStage.LATE && richForSupport
                        && isAffordable(cost, budget)) {
                    return buildPlan(next, cost);
                }
            }
            if (difficulty.upgradesEnabled()) {
                CompanionDecision upgrade = buyBestAffordableUpgrade(situation, market, budget, stage);
                if (!upgrade.isEmpty()) return upgrade;
                CompanionDecision prestige = buyBestAffordablePrestige(
                        situation, market, budget, situation.threats());
                if (!prestige.isEmpty()) return prestige;
            }
            if (early) {
                TowerType filler = cheapestAffordableCombatTower(market, budget);
                if (filler != null) {
                    int cost = market.towerCost(filler, 1, 0);
                    if (isAffordable(cost, budget)) return buildPlan(filler, cost);
                }
            }
            return CompanionDecision.NONE;
        }

        if (!difficulty.upgradesEnabled()) return CompanionDecision.NONE;
        CompanionDecision upgrade = buyBestAffordableUpgrade(situation, market, budget, stage);
        if (!upgrade.isEmpty()) return upgrade;
        return buyBestAffordablePrestige(situation, market, budget, situation.threats());
    }

    private static CompanionDecision buildPlan(TowerType type, int cost) {
        return CompanionDecision.tower(new CompanionTowerPlan(type, 1, 0, cost));
    }

    /** Next tower type for the current stage, taking counter cards into account. */
    private TowerType chooseNextTower(CompanionSituation situation, CompanionMarket market,
                                      CompanionStage stage) {
        EnumSet<TowerType> owned = EnumSet.noneOf(TowerType.class);
        for (CompanionTowerState tower : situation.towers()) {
            owned.add(tower.type());
        }
        if (stage == CompanionStage.EARLY) {
            for (TowerType type : EARLY_BUILD_ORDER) {
                if (!owned.contains(type) && isAvailable(market, type)) return type;
            }
            return null;
        }

        List<TowerType> candidates = new ArrayList<>();
        for (TowerType type : BUILD_PLAN) {
            if (owned.contains(type)) continue;
            if (isSupportTower(type) && stage != CompanionStage.LATE) continue;
            if (!isAvailable(market, type)) continue;
            candidates.add(type);
        }
        if (candidates.isEmpty()) {
            int target = Math.min(difficulty.targetTowers(),
                    Math.min(difficulty.towerCap(), situation.lane().maxTowers()));
            if (situation.lane().towers() < target) {
                for (TowerType type : CompanionTowerDoctrine.CORE_TYPES) {
                    if (!owned.contains(type) && isAvailable(market, type)) candidates.add(type);
                }
            }
        }
        if (candidates.isEmpty()) return null;

        TowerType best = null;
        int bestScore = Integer.MIN_VALUE;
        for (TowerType type : candidates) {
            CompanionTowerDoctrine.Entry entry = CompanionTowerDoctrine.entry(type);
            int efficiency = entry == null ? 1 : entry.efficiency(stage);
            int counterMatches = CompanionTowerDoctrine.counterMatches(type, situation.threats());
            int cost = market.towerCost(type, 1, 0);
            int costPenalty = Math.min(6, Math.max(0, cost / 250));
            int score = efficiency * 10 + counterMatches * 4 - costPenalty;
            if (score > bestScore) {
                best = type;
                bestScore = score;
            }
        }
        return best;
    }

    private static TowerType cheapestAffordableCombatTower(CompanionMarket market, int budget) {
        TowerType best = null;
        int bestCost = Integer.MAX_VALUE;
        for (TowerType type : EARLY_BUILD_ORDER) {
            int cost = market.towerCost(type, 1, 0);
            if (!isAffordable(cost, budget)) continue;
            if (cost < bestCost) {
                best = type;
                bestCost = cost;
            }
        }
        return best;
    }

    /** Cheapest affordable normal-level upgrade; prefers towers that counter observed threats. */
    private CompanionDecision buyBestAffordableUpgrade(CompanionSituation situation,
                                                       CompanionMarket market,
                                                       int budget,
                                                       CompanionStage stage) {
        CompanionTowerState best = null;
        int bestCost = Integer.MAX_VALUE;
        boolean bestCounters = false;
        for (CompanionTowerState tower : situation.towers()) {
            if (tower.prestige() != 0) continue;
            int maxLevel = market.towerMaxLevel(tower.type());
            if (maxLevel <= 0 || tower.level() >= maxLevel) continue;
            int cost = market.towerUpgradeCost(tower.type(), tower.level());
            if (!isAffordable(cost, budget)) continue;
            boolean counters = CompanionTowerDoctrine.counterMatches(
                    tower.type(), situation.threats()) > 0;
            if (best == null
                    || (counters && !bestCounters)
                    || (counters == bestCounters && cost < bestCost)) {
                best = tower;
                bestCost = cost;
                bestCounters = counters;
            }
        }
        if (best == null) return CompanionDecision.NONE;
        return CompanionDecision.tower(new CompanionTowerPlan(
                best.type(), best.level() + 1, 0, bestCost));
    }

    /** Prestige a max-level tower, choosing the branch that answers current threats first. */
    private CompanionDecision buyBestAffordablePrestige(CompanionSituation situation,
                                                        CompanionMarket market,
                                                        int budget,
                                                        Set<CompanionThreat> threats) {
        CompanionTowerState bestTower = null;
        int bestBranch = 0;
        int bestCost = Integer.MAX_VALUE;
        for (CompanionTowerState tower : situation.towers()) {
            if (tower.prestige() != 0) continue;
            int maxLevel = market.towerMaxLevel(tower.type());
            if (maxLevel <= 0 || tower.level() != maxLevel) continue;
            List<Integer> branches = market.towerPrestigeBranches(tower.type(), maxLevel);
            if (branches.isEmpty()) continue;
            int preferred = CompanionTowerDoctrine.preferredPrestigeBranch(tower.type(), threats);
            List<Integer> ordered = new ArrayList<>();
            if (branches.contains(preferred)) ordered.add(preferred);
            for (int branch : branches) {
                if (!ordered.contains(branch)) ordered.add(branch);
            }
            for (int branch : ordered) {
                int cost = market.towerPrestigeCost(tower.type(), maxLevel, branch);
                if (!isAffordable(cost, budget)) continue;
                if (cost < bestCost) {
                    bestTower = tower;
                    bestBranch = branch;
                    bestCost = cost;
                }
                break;
            }
        }
        if (bestTower == null) return CompanionDecision.NONE;
        return CompanionDecision.tower(new CompanionTowerPlan(
                bestTower.type(), bestTower.level() + 1, bestBranch, bestCost));
    }

    /**
     * Cost of the next tower action the lane is saving towards. Used by the
     * monster-budget lock so cheap monsters can never starve tower growth.
     * Returns {@link Integer#MAX_VALUE} when every tower action is done.
     */
    public int nextTowerGoalCost(CompanionSituation situation, CompanionMarket market) {
        if (situation == null || market == null) return Integer.MAX_VALUE;
        LaneEconomyView lane = situation.lane();
        if (!lane.canAct()) return Integer.MAX_VALUE;
        CompanionStage stage = CompanionStage.of(situation, difficulty);
        int cap = Math.min(difficulty.towerCap(), lane.maxTowers());
        int target = Math.min(difficulty.targetTowers(), cap);
        int own = lane.towers();
        int earlyFloor = Math.min(difficulty.earlyTowerFloor(), target);
        int goal = Integer.MAX_VALUE;

        if (own < target) {
            TowerType next = chooseNextTower(situation, market, stage);
            if (next != null) {
                int cost = market.towerCost(next, 1, 0);
                if (isAvailable(market, next)) {
                    if (isSupportTower(next)) {
                        long richAt = (long) difficulty.goldReserve() + 2L * cost;
                        goal = (int) Math.min(Integer.MAX_VALUE - 1L, richAt);
                    } else {
                        goal = Math.min(goal, cost);
                    }
                }
            }
        }
        if (difficulty.upgradesEnabled()) {
            for (CompanionTowerState tower : situation.towers()) {
                if (tower.prestige() != 0) continue;
                int maxLevel = market.towerMaxLevel(tower.type());
                if (maxLevel <= 0) continue;
                if (tower.level() < maxLevel) {
                    int cost = market.towerUpgradeCost(tower.type(), tower.level());
                    if (isAffordable(cost, Integer.MAX_VALUE)) goal = Math.min(goal, cost);
                } else if (tower.level() == maxLevel) {
                    for (int branch : market.towerPrestigeBranches(tower.type(), maxLevel)) {
                        int cost = market.towerPrestigeCost(tower.type(), maxLevel, branch);
                        if (isAffordable(cost, Integer.MAX_VALUE)) goal = Math.min(goal, cost);
                    }
                }
            }
        }
        if (own < earlyFloor) {
            for (TowerType type : EARLY_BUILD_ORDER) {
                int cost = market.towerCost(type, 1, 0);
                if (isAffordable(cost, Integer.MAX_VALUE)) goal = Math.min(goal, cost);
            }
        }
        return goal;
    }

    // ------------------------------------------------------------------
    // Monsters
    // ------------------------------------------------------------------

    /** Chooses the strongest affordable monster, or a rich-lane boss. */
    public CompanionDecision decideMob(CompanionSituation situation, CompanionMarket market) {
        if (situation == null || market == null) return CompanionDecision.NONE;
        LaneEconomyView lane = situation.lane();
        if (!lane.canAct() || lane.summonLocked()) return CompanionDecision.NONE;
        int cap = Math.min(difficulty.towerCap(), lane.maxTowers());
        int target = Math.min(difficulty.targetTowers(), cap);
        int earlyFloor = Math.min(difficulty.earlyTowerFloor(), target);
        // Early rush: every coin goes into the first towers before monsters.
        if (lane.towers() < earlyFloor) return CompanionDecision.NONE;
        if (situation.towerCount() == 0) return CompanionDecision.NONE;

        int budget = difficulty.mobBudget(lane.gold(), nextTowerGoalCost(situation, market));
        if (budget <= 0) return CompanionDecision.NONE;

        List<MobOffer> offers = new ArrayList<>(market.mobOffers(lane.income()));
        offers.removeIf(offer -> !offer.infiniteStock() && lane.stock() <= 0);
        offers.removeIf(offer -> !isAffordable(offer.cost(), budget));
        if (offers.isEmpty()) return CompanionDecision.NONE;

        MobOffer incomeBest = null;
        MobOffer bossBest = null;
        for (MobOffer offer : offers) {
            if (offer.income() > 0) {
                if (isStrongerOffer(offer, incomeBest)) incomeBest = offer;
            } else if (lane.gold() >= (long) BOSS_TREASURY_MULTIPLIER * offer.cost()) {
                if (bossBest == null || offer.cost() > bossBest.cost()) bossBest = offer;
            }
        }
        MobOffer chosen = bossBest != null ? bossBest : incomeBest;
        if (chosen == null) return CompanionDecision.NONE;
        return CompanionDecision.mob(new CompanionMobPlan(chosen.type(), chosen.cost(), chosen.income()));
    }

    private static boolean isSupportTower(TowerType type) {
        return CompanionTowerDoctrine.SUPPORT_TYPES.contains(type);
    }

    private static boolean isAvailable(CompanionMarket market, TowerType type) {
        int cost = market.towerCost(type, 1, 0);
        return isAffordable(cost, Integer.MAX_VALUE);
    }

    /**
     * True when {@code candidate} is a strictly stronger shop offer than the
     * current one: higher income first, then a higher cost tier.
     */
    public static boolean isStrongerOffer(MobOffer candidate, MobOffer current) {
        if (candidate == null) return false;
        if (current == null) return true;
        if (candidate.income() != current.income()) return candidate.income() > current.income();
        return candidate.cost() > current.cost();
    }

    private static boolean isAffordable(int cost, int budget) {
        return cost > 0 && cost != Integer.MAX_VALUE && cost <= budget;
    }

    /** Exposed for tests: the monster the brain would pick, or null. */
    static io.github.pako25.towerWars.arena.MobType peekMobChoice(CompanionSituation situation, CompanionMarket market) {
        CompanionDecision decision = new CompanionBrain(CompanionDifficulty.NORMAL,
                RandomGenerator.of("test")).decide(situation, market);
        return decision.mob() == null ? null : decision.mob().type();
    }
}
