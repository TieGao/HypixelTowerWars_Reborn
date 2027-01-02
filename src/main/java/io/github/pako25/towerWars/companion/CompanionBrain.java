package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.tower.TowerType;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Deterministic decision core of one companion lane.
 *
 * <p>Pure Java: it only reads the {@link CompanionSituation} snapshot and the
 * {@link CompanionMarket} prices, so the whole behaviour is unit tested without
 * a server. The controller that owns the lane turns the returned plan into a
 * real tower or summon.</p>
 *
 * <p>Strategy, in priority order:</p>
 * <ol>
 *   <li>Keep building until {@link CompanionDifficulty#targetTowers()} is reached,
 *       always leaving {@link CompanionDifficulty#goldReserve()} gold in the pool;
 *       the reserve is ignored only while the lane has no tower at all. The
 *       next tower type follows a fixed rotation through every tower kind
 *       (Archer, Slime, Magma, Guardian, Tesla, Witch, Villager, Enderman) and
 *       the lane saves for that type instead of spamming a cheaper fallback
 *       like another 10-gold Archer.</li>
 *   <li>Once the target is reached, upgrade towers through every real tier of
 *       the config (not a hardcoded level 3) and, when a tower is maxed,
 *       specialize it into an available prestige branch.</li>
 *   <li>Spend the monster share of the surplus on the strongest unlocked shop
 *       monster the lane can afford (including evolved forms), which keeps
 *       income growing and applies real pressure; income-less bosses are bought
 *       only from a rich war chest. The rest of the surplus is saved so the lane
 *       can still reach its next upgrade/prestige.</li>
 * </ol>
 */
public final class CompanionBrain {

    /** Towers a companion builds, in a fixed rotation covering every tower type. */
    private static final List<TowerType> BUILD_ROTATION = List.of(
            TowerType.ARCHER, TowerType.SLIME, TowerType.MAGMA, TowerType.GUARDIAN,
            TowerType.TESLA, TowerType.WITCH, TowerType.VILLAGER, TowerType.ENDERMAN);

    private static final int BOSS_TREASURY_MULTIPLIER = 3;

    private final CompanionDifficulty difficulty;
    private final RandomGenerator random;

    public CompanionBrain(CompanionDifficulty difficulty, RandomGenerator random) {
        this.difficulty = difficulty == null ? CompanionDifficulty.NORMAL : difficulty;
        this.random = random == null ? RandomGenerator.getDefault() : random;
    }

    /**
     * Chooses at most one purchase for this tick (tower first, then monster).
     *
     * @return {@link CompanionDecision#NONE} when the lane should wait
     */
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
        if (!lane.canAct()) return CompanionDecision.NONE;
        if (!lane.hasTowerSlot()) return CompanionDecision.NONE;

        // lane.towers() is the authoritative count on the lane; the detailed
        // list is only used to find upgrade/prestige candidates.
        int ownTowers = lane.towers();
        int cap = Math.min(difficulty.towerCap(), lane.maxTowers());
        int target = Math.min(difficulty.targetTowers(), cap);
        if (ownTowers < target) {
            boolean mustBuild = ownTowers == 0;
            int budget = mustBuild ? lane.gold() : lane.gold() - difficulty.goldReserve();
            if (budget <= 0) return CompanionDecision.NONE;
            return buildTower(situation, market, budget);
        }

        // Target reached: grow what is already standing (level upgrades first,
        // then prestige branches) instead of paving more level-1 towers.
        return difficulty.upgradesEnabled()
                ? decideUpgrade(situation, market)
                : CompanionDecision.NONE;
    }

    private CompanionDecision buildTower(CompanionSituation situation, CompanionMarket market, int budget) {
        TowerType type = nextRotationTower(situation.lane().towers(), market);
        if (type == null) return CompanionDecision.NONE;
        int cost = market.towerCost(type, 1, 0);
        if (!isAffordable(cost, budget)) {
            // Save for the next tower in the rotation. Falling back to the
            // cheapest tower (usually Archer) here would spend every 10 gold
            // on skeleton towers and the lane would never afford the others.
            return CompanionDecision.NONE;
        }
        return CompanionDecision.tower(new CompanionTowerPlan(type, 1, 0, cost));
    }

    /** Next tower type in the rotation, skipping tower kinds absent from the config. */
    private static TowerType nextRotationTower(int ownedTowers, CompanionMarket market) {
        int size = BUILD_ROTATION.size();
        int start = Math.floorMod(Math.max(0, ownedTowers), size);
        for (int i = 0; i < size; i++) {
            TowerType candidate = BUILD_ROTATION.get((start + i) % size);
            int cost = market.towerCost(candidate, 1, 0);
            if (cost > 0 && cost != Integer.MAX_VALUE) return candidate;
        }
        return null;
    }

    private CompanionDecision decideUpgrade(CompanionSituation situation, CompanionMarket market) {
        LaneEconomyView lane = situation.lane();
        int budget = lane.gold() - difficulty.goldReserve();
        if (budget <= 0) return CompanionDecision.NONE;

        // First grow normal levels, using each tower's real configured maxLevel.
        CompanionTowerState upgradeTarget = null;
        int upgradeCost = Integer.MAX_VALUE;
        for (CompanionTowerState tower : situation.towers()) {
            if (tower.prestige() != 0) continue;
            int maxLevel = market.towerMaxLevel(tower.type());
            if (maxLevel <= 0 || tower.level() >= maxLevel) continue;
            int cost = market.towerUpgradeCost(tower.type(), tower.level());
            if (!isAffordable(cost, budget) || cost >= upgradeCost) continue;
            upgradeTarget = tower;
            upgradeCost = cost;
        }
        if (upgradeTarget != null) {
            return CompanionDecision.tower(new CompanionTowerPlan(upgradeTarget.type(),
                    upgradeTarget.level() + 1, 0, upgradeCost));
        }

        // A max-level tower can specialize when the config defines prestige branches.
        CompanionTowerState prestigeTarget = null;
        int prestigeBranch = 0;
        int prestigeCost = Integer.MAX_VALUE;
        for (CompanionTowerState tower : situation.towers()) {
            if (tower.prestige() != 0) continue;
            int maxLevel = market.towerMaxLevel(tower.type());
            if (maxLevel <= 0 || tower.level() != maxLevel) continue;
            List<Integer> branches = market.towerPrestigeBranches(tower.type(), maxLevel);
            if (branches.isEmpty()) continue;
            for (int branch : rotatedBranches(branches)) {
                int cost = market.towerPrestigeCost(tower.type(), maxLevel, branch);
                if (!isAffordable(cost, budget) || cost >= prestigeCost) continue;
                prestigeTarget = tower;
                prestigeBranch = branch;
                prestigeCost = cost;
            }
        }
        if (prestigeTarget == null) return CompanionDecision.NONE;
        return CompanionDecision.tower(new CompanionTowerPlan(prestigeTarget.type(),
                prestigeTarget.level() + 1, prestigeBranch, prestigeCost));
    }

    private List<Integer> rotatedBranches(List<Integer> branches) {
        int size = branches.size();
        int start = random.nextInt(size);
        List<Integer> ordered = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ordered.add(branches.get((start + i) % size));
        }
        return ordered;
    }

    // ------------------------------------------------------------------
    // Monsters
    // ------------------------------------------------------------------

    /** Chooses the strongest affordable monster, or a rich-lane boss. */
    public CompanionDecision decideMob(CompanionSituation situation, CompanionMarket market) {
        if (situation == null || market == null) return CompanionDecision.NONE;
        LaneEconomyView lane = situation.lane();
        if (!lane.canAct()) return CompanionDecision.NONE;
        if (lane.summonLocked()) return CompanionDecision.NONE;
        // A lane without towers must keep every coin for building.
        if (situation.towerCount() == 0) return CompanionDecision.NONE;

        int budget = difficulty.mobBudget(lane.gold());
        if (budget <= 0) return CompanionDecision.NONE;

        List<MobOffer> offers = new ArrayList<>(market.mobOffers(lane.income()));
        offers.removeIf(offer -> !offer.infiniteStock() && lane.stock() <= 0);
        offers.removeIf(offer -> !isAffordable(offer.cost(), budget));
        if (offers.isEmpty()) return CompanionDecision.NONE;

        MobOffer incomeBest = null;
        MobOffer bossBest = null;
        for (MobOffer offer : offers) {
            if (offer.income() > 0) {
                // Strongest = highest absolute income (then cost) instead of the
                // old income/cost ratio, which always picked the cheapest basic
                // Silverfish/Chicken and never sent advanced or evolved monsters.
                if (isStrongerOffer(offer, incomeBest)) {
                    incomeBest = offer;
                }
            } else if (lane.gold() >= (long) BOSS_TREASURY_MULTIPLIER * offer.cost()) {
                // Ghast/Death Rider do not grow income: only convert a rich
                // war chest into boss pressure.
                if (bossBest == null || offer.cost() > bossBest.cost()) {
                    bossBest = offer;
                }
            }
        }
        MobOffer chosen = bossBest != null ? bossBest : incomeBest;
        if (chosen == null) return CompanionDecision.NONE;
        return CompanionDecision.mob(new CompanionMobPlan(chosen.type(), chosen.cost(), chosen.income()));
    }

    /**
     * True when {@code candidate} is a strictly stronger shop offer than the
     * current one: higher income first, then a higher cost tier. Used both to
     * pick a monster and to upgrade an active auto-summon target when a newly
     * unlocked monster or evolved form becomes affordable.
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
