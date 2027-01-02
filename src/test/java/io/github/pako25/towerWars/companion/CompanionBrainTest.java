package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.tower.TowerType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Behaviour tests for the companion decision core: early rush, stage plan,
 * doctrine counter picks, savings lock, upgrades/prestige and monsters.
 */
class CompanionBrainTest {

    private static final class TestMarket implements CompanionMarket {
        private final List<MobOffer> offers = new ArrayList<>();

        TestMarket() {
            offers.add(new MobOffer(MobType.SILVERFISH, 5, 1, false));
            offers.add(new MobOffer(MobType.CHICKEN, 10, 2, false));
            offers.add(new MobOffer(MobType.ZOMBIE, 75, 12, false));
        }

        TestMarket withOffers(MobOffer... replacements) {
            offers.clear();
            offers.addAll(List.of(replacements));
            return this;
        }

        @Override
        public int towerCost(TowerType type, int level, int prestige) {
            if (type == null) return Integer.MAX_VALUE;
            if (prestige > 0) {
                if (prestige > 2 || level != maxLevel(type) + 1) return Integer.MAX_VALUE;
                return switch (type) {
                    case ARCHER -> 21340;
                    case SLIME -> 38650;
                    case MAGMA -> 63625;
                    case GUARDIAN -> 51500;
                    case TESLA -> 37000;
                    case WITCH, ENDERMAN, VILLAGER -> Integer.MAX_VALUE;
                };
            }
            return switch (type) {
                case ARCHER -> switch (level) {
                    case 1 -> 10;
                    case 2 -> 90;
                    case 3 -> 1340;
                    default -> Integer.MAX_VALUE;
                };
                case SLIME -> switch (level) {
                    case 1 -> 50;
                    case 2 -> 650;
                    case 3 -> 8650;
                    default -> Integer.MAX_VALUE;
                };
                case MAGMA -> switch (level) {
                    case 1 -> 125;
                    case 2 -> 1625;
                    case 3 -> 13625;
                    default -> Integer.MAX_VALUE;
                };
                case WITCH -> switch (level) {
                    case 1 -> 250;
                    case 2 -> 5250;
                    default -> Integer.MAX_VALUE;
                };
                case ENDERMAN -> switch (level) {
                    case 1 -> 2500;
                    case 2 -> 27500;
                    default -> Integer.MAX_VALUE;
                };
                case VILLAGER -> switch (level) {
                    case 1 -> 1000;
                    case 2 -> 26000;
                    default -> Integer.MAX_VALUE;
                };
                case GUARDIAN -> switch (level) {
                    case 1 -> 200;
                    case 2 -> 1500;
                    case 3 -> 11500;
                    default -> Integer.MAX_VALUE;
                };
                case TESLA -> switch (level) {
                    case 1 -> 200;
                    case 2 -> 2000;
                    case 3 -> 12000;
                    default -> Integer.MAX_VALUE;
                };
            };
        }

        private static int maxLevel(TowerType type) {
            return switch (type) {
                case WITCH, ENDERMAN, VILLAGER -> 2;
                default -> 3;
            };
        }

        @Override
        public List<MobOffer> mobOffers(int income) {
            return List.copyOf(offers);
        }
    }

    private static CompanionSituation situation(int gold, int income, int stock, int towers,
                                                int maxTowers, boolean alive, boolean locked, int lives) {
        return new CompanionSituation(
                new LaneEconomyView(gold, income, stock, towers, maxTowers, alive, locked, lives),
                List.of());
    }

    private static CompanionSituation withTowers(int gold, int income, int stock, int towerCount,
                                                 int maxTowers, CompanionTowerState... towers) {
        return withThreats(gold, income, stock, towerCount, maxTowers, Set.of(), towers);
    }

    private static CompanionSituation withThreats(int gold, int income, int stock, int towerCount,
                                                  int maxTowers, Set<CompanionThreat> threats,
                                                  CompanionTowerState... towers) {
        return new CompanionSituation(
                new LaneEconomyView(gold, income, stock, towerCount, maxTowers, true, false, 30),
                List.of(towers), threats);
    }

    private static CompanionTowerState tower(TowerType type, int level) {
        return new CompanionTowerState(type, level, 0);
    }

    private static CompanionBrain brain() {
        return new CompanionBrain(CompanionDifficulty.NORMAL, new Random(42L));
    }

    @Test
    void buildsFirstTowerEvenBelowTheReserve() {
        CompanionDecision decision = brain().decideTower(
                situation(10, 5, 30, 0, 60, true, false, 30), new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.ARCHER, decision.tower().type());
        assertEquals(10, decision.tower().cost());
        assertTrue(decision.tower().isBaseTower());
    }

    @Test
    void earlyRushIgnoresReserveAndBuildsThreeTowersFast() {
        CompanionBrain brain = brain();
        TestMarket market = new TestMarket();
        // Starting gold 75: Archer (10) leaves 65; early floor ignores the 20 reserve,
        // so Slime (50) follows immediately, then the cheapest combat filler (Archer 10).
        CompanionDecision first = brain.decideTower(
                situation(75, 5, 30, 0, 60, true, false, 30), market);
        assertNotNull(first.tower());
        assertEquals(TowerType.ARCHER, first.tower().type());

        CompanionDecision second = brain.decideTower(
                withTowers(65, 5, 30, 1, 60, tower(TowerType.ARCHER, 1)), market);
        assertNotNull(second.tower());
        assertEquals(TowerType.SLIME, second.tower().type());
        assertEquals(50, second.tower().cost());

        CompanionDecision third = brain.decideTower(
                withTowers(15, 5, 30, 2, 60,
                        tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1)), market);
        assertNotNull(third.tower());
        assertEquals(TowerType.ARCHER, third.tower().type());
        assertEquals(10, third.tower().cost());
    }

    @Test
    void earlyFloorGatesMonsterSpending() {
        CompanionSituation twoTowers = withTowers(500, 100, 30, 2, 60,
                tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1));
        assertNull(brain().decideMob(twoTowers, new TestMarket()).mob(),
                "no monsters before the three-tower opening rush completes");
    }

    @Test
    void mobSpendingPausesWhileSavingForTheNextTowerAction() {
        TestMarket market = new TestMarket();
        CompanionTowerState[] opening = {
                tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1), tower(TowerType.ARCHER, 1)};
        // Next goal: Magma 125 or Archer upgrade 80 -> min goal 80; surplus >= 40 locks mobs.
        CompanionSituation saving = withTowers(100, 100, 30, 3, 60, opening);
        assertNull(brain().decideMob(saving, market).mob(),
                "gold near the upgrade cost must be saved for the tower action");

        // Same lane below the lock threshold may spend part of the surplus on monsters.
        CompanionSituation belowLock = withTowers(50, 100, 30, 3, 60, opening);
        CompanionDecision buy = brain().decideMob(belowLock, market);
        assertNotNull(buy.mob());
        assertEquals(MobType.CHICKEN, buy.mob().type());
    }

    @Test
    void nextTowerGoalCostUsesCheapestUpgradeOrNewTower() {
        CompanionSituation opening = withTowers(100, 100, 30, 3, 60,
                tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1), tower(TowerType.ARCHER, 1));
        assertEquals(80, brain().nextTowerGoalCost(opening, new TestMarket()));
    }

    @Test
    void upgradesTakePriorityWhenNextTowerIsTooExpensive() {
        CompanionDecision decision = brain().decideTower(
                withTowers(100, 5, 30, 3, 60,
                        tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1), tower(TowerType.ARCHER, 1)),
                new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.ARCHER, decision.tower().type());
        assertEquals(2, decision.tower().level());
        assertEquals(80, decision.tower().cost());
        assertFalse(decision.tower().isBaseTower());
    }

    @Test
    void midStageBuildsCoreMagmaWhenAffordable() {
        CompanionDecision decision = brain().decideTower(
                withTowers(1000, 5, 30, 3, 60,
                        tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1), tower(TowerType.ARCHER, 1)),
                new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.MAGMA, decision.tower().type());
        assertEquals(125, decision.tower().cost());
        assertTrue(decision.tower().isBaseTower());
    }

    @Test
    void counterCardsChangeTheChosenCoreTower() {
        CompanionTowerState[] owned = {
                tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1), tower(TowerType.GUARDIAN, 1)};
        // No intel: Magma/Tesla tie on MID efficiency; build-plan order picks Magma first.
        CompanionDecision plain = brain().decideTower(
                withTowers(5000, 50, 30, 3, 60, owned), new TestMarket());
        assertNotNull(plain.tower());
        assertEquals(TowerType.MAGMA, plain.tower().type());

        // Boss + tank + healer intel: Tesla counters 3 tags, so it is chosen instead.
        CompanionDecision counter = brain().decideTower(
                withThreats(5000, 50, 30, 3, 60,
                        EnumSet.of(CompanionThreat.BOSS, CompanionThreat.TANK, CompanionThreat.HEALER),
                        owned), new TestMarket());
        assertNotNull(counter.tower());
        assertEquals(TowerType.TESLA, counter.tower().type());
    }

    @Test
    void supportTowersAreDeferredUntilLateAndRich() {
        CompanionTowerState[] coreLvl1 = {
                tower(TowerType.ARCHER, 1), tower(TowerType.SLIME, 1), tower(TowerType.MAGMA, 1),
                tower(TowerType.GUARDIAN, 1), tower(TowerType.TESLA, 1), tower(TowerType.WITCH, 1)};
        // Core built but not upgraded yet: MID stage upgrades instead of buying a Villager.
        CompanionDecision mid = brain().decideTower(
                withTowers(1100, 5, 30, 6, 60, coreLvl1), new TestMarket());
        assertNotNull(mid.tower());
        assertEquals(TowerType.ARCHER, mid.tower().type());
        assertEquals(2, mid.tower().level());

        CompanionTowerState[] coreLvl2 = {
                tower(TowerType.ARCHER, 2), tower(TowerType.SLIME, 2), tower(TowerType.MAGMA, 2),
                tower(TowerType.GUARDIAN, 2), tower(TowerType.TESLA, 2), tower(TowerType.WITCH, 2)};
        // LATE + 2x cost in the bank: Villager support becomes affordable.
        CompanionDecision lateRich = brain().decideTower(
                withTowers(3000, 50, 30, 6, 60, coreLvl2), new TestMarket());
        assertNotNull(lateRich.tower());
        assertEquals(TowerType.VILLAGER, lateRich.tower().type());
        assertEquals(1000, lateRich.tower().cost());

        // LATE but not rich enough: upgrade the core instead of sinking gold into support.
        CompanionDecision latePoor = brain().decideTower(
                withTowers(1500, 50, 30, 6, 60, coreLvl2), new TestMarket());
        assertNotNull(latePoor.tower());
        assertNotEquals(TowerType.VILLAGER, latePoor.tower().type());
    }

    @Test
    void towerUpgradeRespectsEachTowersConfiguredMaxLevel() {
        CompanionDecision witchUpgrade = brain().decideTower(
                withTowers(10000, 50, 30, 8, 60, tower(TowerType.WITCH, 1)),
                new TestMarket());
        assertNotNull(witchUpgrade.tower());
        assertEquals(TowerType.WITCH, witchUpgrade.tower().type());
        assertEquals(2, witchUpgrade.tower().level());
        assertEquals(5000, witchUpgrade.tower().cost());

        CompanionDecision witchMaxed = brain().decideTower(
                withTowers(100000, 50, 30, 8, 60, tower(TowerType.WITCH, 2)),
                new TestMarket());
        assertNull(witchMaxed.tower());
    }

    @Test
    void prestigeBranchFollowsThreatCounterCard() {
        // Boss/threat intel: Archer Sniper (branch 1) answers high-HP targets.
        CompanionDecision sniper = brain().decideTower(
                withThreats(30000, 50, 30, 8, 60,
                        EnumSet.of(CompanionThreat.BOSS),
                        tower(TowerType.ARCHER, 3), tower(TowerType.WITCH, 2)),
                new TestMarket());
        assertNotNull(sniper.tower());
        assertEquals(TowerType.ARCHER, sniper.tower().type());
        assertEquals(4, sniper.tower().level());
        assertEquals(1, sniper.tower().prestige());
        assertEquals(20000, sniper.tower().cost());

        // Swarm intel: Machine Gun (branch 2) clears packs faster.
        CompanionDecision machineGun = brain().decideTower(
                withThreats(30000, 50, 30, 8, 60,
                        EnumSet.of(CompanionThreat.SWARM),
                        tower(TowerType.ARCHER, 3), tower(TowerType.WITCH, 2)),
                new TestMarket());
        assertNotNull(machineGun.tower());
        assertEquals(2, machineGun.tower().prestige());
        assertTrue(machineGun.tower().isPrestige());
        assertFalse(machineGun.tower().isBaseTower());
    }

    @Test
    void buildPlanReachesEveryTowerTypeAcrossStages() {
        CompanionBrain brain = new CompanionBrain(CompanionDifficulty.NORMAL, new Random(42L));
        TestMarket market = new TestMarket();
        List<CompanionTowerState> owned = new ArrayList<>();
        List<TowerType> built = new ArrayList<>();
        for (int step = 0; step < 12; step++) {
            CompanionSituation lane = new CompanionSituation(
                    new LaneEconomyView(1_000_000, 100, 30, owned.size(), 60, true, false, 30),
                    List.copyOf(owned));
            CompanionDecision decision = brain.decideTower(lane, market);
            if (decision.tower() == null || !decision.tower().isBaseTower()) break;
            TowerType type = decision.tower().type();
            built.add(type);
            owned.add(tower(type, 1));
        }
        assertEquals(EnumSet.allOf(TowerType.class), EnumSet.copyOf(built));
        assertEquals(List.of(TowerType.ARCHER, TowerType.SLIME, TowerType.MAGMA),
                built.subList(0, 3));
    }

    @Test
    void sendsStrongestAffordableMonsterInsteadOfCheapest() {
        CompanionTowerState maxed = tower(TowerType.WITCH, 2);
        CompanionSituation rich = withTowers(200, 100, 30, 8, 60, maxed);
        CompanionDecision decision = brain().decideMob(rich, new TestMarket());
        assertNotNull(decision.mob(), "expected a monster purchase");
        assertEquals(MobType.ZOMBIE, decision.mob().type());
        assertEquals(75, decision.mob().cost());
    }

    @Test
    void prefersStrongerBasicWhenTheBiggestIsNotYetAffordable() {
        CompanionSituation lane = withTowers(100, 100, 30, 8, 60, tower(TowerType.WITCH, 2));
        CompanionDecision decision = brain().decideMob(lane, new TestMarket());
        assertNotNull(decision.mob());
        assertEquals(MobType.CHICKEN, decision.mob().type());
    }

    @Test
    void savesForAStrongerMonsterWhenNothingAffordableFits() {
        TestMarket market = new TestMarket().withOffers(
                new MobOffer(MobType.ZOMBIE, 75, 12, false));
        CompanionSituation lane = withTowers(100, 100, 30, 8, 60, tower(TowerType.WITCH, 2));
        CompanionDecision decision = brain().decideMob(lane, market);
        assertTrue(decision.mob() == null, "must keep saving instead of downgrading to a basic mob");
    }

    @Test
    void buysBossOnlyFromARichWarChest() {
        TestMarket market = new TestMarket().withOffers(
                new MobOffer(MobType.GHAST, 1000, 0, false),
                new MobOffer(MobType.ZOMBIE, 75, 12, false));
        CompanionTowerState maxed = tower(TowerType.WITCH, 2);
        CompanionDecision notRichYet = brain().decideMob(
                withTowers(2200, 100, 30, 8, 60, maxed), market);
        assertNotNull(notRichYet.mob());
        assertEquals(MobType.ZOMBIE, notRichYet.mob().type());

        CompanionDecision rich = brain().decideMob(
                withTowers(4000, 100, 30, 8, 60, maxed), market);
        assertNotNull(rich.mob());
        assertEquals(MobType.GHAST, rich.mob().type());
    }

    @Test
    void infiniteStockBossIgnoresEmptyStock() {
        TestMarket market = new TestMarket().withOffers(
                new MobOffer(MobType.DEATH_RIDER, 1000, 0, true),
                new MobOffer(MobType.SILVERFISH, 5, 1, false));
        CompanionDecision decision = brain().decideMob(
                withTowers(4000, 100, 0, 8, 60, tower(TowerType.WITCH, 2)), market);
        assertNotNull(decision.mob());
        assertEquals(MobType.DEATH_RIDER, decision.mob().type());
    }

    @Test
    void doesNotSummonDuringProtectionOrWithoutStock() {
        CompanionSituation protectedLane = new CompanionSituation(
                new LaneEconomyView(500, 100, 5, 8, 60, true, true, 30),
                List.of(tower(TowerType.WITCH, 2)));
        assertNull(brain().decideMob(protectedLane, new TestMarket()).mob());

        CompanionSituation noStock = new CompanionSituation(
                new LaneEconomyView(500, 100, 0, 8, 60, true, false, 30),
                List.of(tower(TowerType.WITCH, 2)));
        assertNull(brain().decideMob(noStock, new TestMarket()).mob());
    }

    @Test
    void deadLaneDoesNothing() {
        assertTrue(brain().decide(situation(5000, 50, 30, 5, 60, false, false, 0),
                new TestMarket()).isEmpty());
    }

    @Test
    void withoutTowersAllGoldIsKeptForBuilding() {
        CompanionSituation poor = situation(15, 5, 30, 1, 60, true, false, 30);
        CompanionDecision decision = brain().decide(poor, new TestMarket());
        assertNull(decision.mob());
        assertNotNull(decision.tower(), "gold is kept for towers");
    }

    @Test
    void upgradesArePreferredOnlyWhenTheTowerGoalIsMet() {
        CompanionSituation nearCap = new CompanionSituation(
                new LaneEconomyView(1000, 50, 30, 8, 60, true, false, 30),
                List.of(tower(TowerType.ARCHER, 1)));
        CompanionDecision decision = brain().decide(nearCap, new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.ARCHER, decision.tower().type());
        assertEquals(2, decision.tower().level());
        assertEquals(80, decision.tower().cost());
        assertFalse(decision.tower().isBaseTower());
    }

    @Test
    void neverBuysTowersAboveTheLaneLimit() {
        CompanionDecision decision = brain().decide(
                situation(5000, 5, 30, 60, 60, true, false, 30), new TestMarket());
        assertNull(decision.tower());
    }

    @Test
    void upgradePlanIsNotABaseTower() {
        assertTrue(new CompanionTowerPlan(TowerType.ARCHER, 1, 0, 10).isBaseTower());
        assertFalse(new CompanionTowerPlan(TowerType.ARCHER, 2, 0, 80).isBaseTower());
        assertFalse(new CompanionTowerPlan(TowerType.ARCHER, 3, 0, 1250).isBaseTower());
        assertFalse(new CompanionTowerPlan(TowerType.ARCHER, 4, 1, 20000).isBaseTower());
        assertTrue(new CompanionTowerPlan(TowerType.ARCHER, 4, 1, 20000).isPrestige());
    }

    @Test
    void strongerOfferHelperCoversNewUnlocksAndEvolvedForms() {
        MobOffer chicken = new MobOffer(MobType.CHICKEN, 10, 2, false);
        MobOffer zombie = new MobOffer(MobType.ZOMBIE, 75, 12, false);
        MobOffer evolvedChicken = new MobOffer(MobType.PIGGY_BANK, 1500, 150, false, MobType.CHICKEN);
        assertEquals(MobType.CHICKEN, chicken.baseType());
        assertEquals(MobType.CHICKEN, evolvedChicken.baseType());
        assertEquals(MobType.PIGGY_BANK, evolvedChicken.type());
        assertTrue(CompanionBrain.isStrongerOffer(zombie, chicken));
        assertFalse(CompanionBrain.isStrongerOffer(chicken, zombie));
        assertTrue(CompanionBrain.isStrongerOffer(evolvedChicken, zombie));
    }

    @Test
    void difficultyAndTimingAreTunedAndRandom() {
        assertTrue(CompanionDifficulty.EASY.towerCap() < CompanionDifficulty.HARD.towerCap());
        assertTrue(CompanionDifficulty.EASY.targetTowers() >= TowerType.values().length);
        assertEquals(CompanionDifficulty.EASY, CompanionDifficulty.parse("easy"));
        assertEquals(CompanionDifficulty.NORMAL, CompanionDifficulty.parse("garbage"));
        assertEquals(CompanionDifficulty.NORMAL, CompanionDifficulty.parse(null));

        assertEquals(50, CompanionDifficulty.NORMAL.mobBudget(120));
        assertEquals(0, CompanionDifficulty.NORMAL.mobBudget(20));
        assertTrue(CompanionDifficulty.EASY.mobBudget(120) < CompanionDifficulty.NORMAL.mobBudget(120));
        assertTrue(CompanionDifficulty.NORMAL.mobBudget(120) < CompanionDifficulty.HARD.mobBudget(120));
        // Savings lock: once half of the next tower goal is reached monster spending stops.
        assertEquals(0, CompanionDifficulty.NORMAL.mobBudget(60, 80));
        assertEquals(19, CompanionDifficulty.NORMAL.mobBudget(59, 80));
        assertEquals(3, CompanionDifficulty.NORMAL.earlyTowerFloor());

        for (CompanionDifficulty difficulty : CompanionDifficulty.values()) {
            Random random = new Random(1234L + difficulty.ordinal());
            Set<Integer> delays = new HashSet<>();
            for (int i = 0; i < 80; i++) {
                int delay = difficulty.rollManualSummonDelay(random);
                assertTrue(delay >= 1 && delay <= difficulty.manualSummonMaxDelay());
                delays.add(delay);
            }
            assertTrue(delays.size() > 1, difficulty + " manual summon cadence must be random");
        }

        Random hardRandom = new Random(7L);
        for (int i = 0; i < 20; i++) {
            assertTrue(CompanionDifficulty.HARD.rollAutoSummon(hardRandom));
        }
        Random easyRandom = new Random(7L);
        boolean sawAuto = false;
        boolean sawManual = false;
        for (int i = 0; i < 100; i++) {
            if (CompanionDifficulty.EASY.rollAutoSummon(easyRandom)) sawAuto = true;
            else sawManual = true;
        }
        assertTrue(sawAuto && sawManual);
    }
}
