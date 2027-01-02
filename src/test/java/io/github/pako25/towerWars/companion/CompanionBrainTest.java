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
 * Behaviour tests for the companion decision core.
 *
 * <p>The brain is pure Java, so every rule (reserve, target towers, real max
 * levels, prestige branches, strongest-monster choice, boss war chest, random
 * manual cadence and auto-summon probability) can be checked without a server.</p>
 */
class CompanionBrainTest {

    /** Market with prices mirroring the shipped towerConfig.yml / mobConfig shop. */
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
        return new CompanionSituation(
                new LaneEconomyView(gold, income, stock, towerCount, maxTowers, true, false, 30),
                List.of(towers));
    }

    private static CompanionBrain brain() {
        return new CompanionBrain(CompanionDifficulty.NORMAL, new Random(42L));
    }

    @Test
    void buildsFirstTowerEvenBelowTheReserve() {
        CompanionDecision decision = brain().decide(situation(10, 5, 30, 0, 60, true, false, 30),
                new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.ARCHER, decision.tower().type());
        assertEquals(10, decision.tower().cost());
        assertEquals(1, decision.tower().level());
        assertTrue(decision.tower().isBaseTower());
    }

    @Test
    void respectsTheGoldReserveAfterTheFirstTower() {
        // 10 gold is below the normal reserve (20): no purchase.
        CompanionDecision decision = brain().decide(situation(10, 5, 30, 1, 60, true, false, 30),
                new TestMarket());
        assertTrue(decision.isEmpty());
    }

    @Test
    void buysTheNextRotatedTowerOnceItIsAffordable() {
        // One Archer stands (10 gold); the next rotation slot is a 50-gold Slime.
        // With 90 gold the 70-gold budget above the 20 reserve covers it.
        CompanionDecision decision = brain().decideTower(
                withTowers(90, 5, 30, 1, 60, new CompanionTowerState(TowerType.ARCHER, 1, 0)),
                new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.SLIME, decision.tower().type());
        assertEquals(50, decision.tower().cost());
        assertTrue(decision.tower().isBaseTower());
    }

    @Test
    void savesForTheNextRotatedTowerInsteadOfSpammingCheapOnes() {
        // Only 20 gold above the reserve: 10-gold Archer is affordable, but the
        // lane must save for the next rotation type (Slime 50) so the arena does
        // not fill up with skeleton (Archer) towers only.
        CompanionDecision decision = brain().decideTower(
                withTowers(40, 5, 30, 1, 60, new CompanionTowerState(TowerType.ARCHER, 1, 0)),
                new TestMarket());
        assertNull(decision.tower(), "must not buy another Archer while saving for Slime");
    }

    @Test
    void savesForExpensiveLaterRotationTypes() {
        // Six towers built: next slot is the 1000-gold Villager, then Enderman 2500.
        CompanionTowerState[] six = new CompanionTowerState[6];
        for (int i = 0; i < six.length; i++) {
            six[i] = new CompanionTowerState(TowerType.ARCHER, 1, 0);
        }
        assertNull(brain().decideTower(withTowers(500, 5, 30, 6, 60, six), new TestMarket()).tower());
        CompanionDecision villager = brain().decideTower(
                withTowers(1100, 5, 30, 6, 60, six), new TestMarket());
        assertNotNull(villager.tower());
        assertEquals(TowerType.VILLAGER, villager.tower().type());
        assertEquals(1000, villager.tower().cost());

        CompanionTowerState[] seven = new CompanionTowerState[7];
        for (int i = 0; i < seven.length; i++) {
            seven[i] = new CompanionTowerState(TowerType.ARCHER, 1, 0);
        }
        assertNull(brain().decideTower(withTowers(2000, 5, 30, 7, 60, seven), new TestMarket()).tower());
        CompanionDecision enderman = brain().decideTower(
                withTowers(2600, 5, 30, 7, 60, seven), new TestMarket());
        assertNotNull(enderman.tower());
        assertEquals(TowerType.ENDERMAN, enderman.tower().type());
        assertEquals(2500, enderman.tower().cost());

        // At target with maxed, non-prestige towers there is no upgrade to buy and
        // the lane must not add a 9th tower beyond its target.
        CompanionTowerState[] eightMaxed = new CompanionTowerState[8];
        for (int i = 0; i < eightMaxed.length; i++) {
            eightMaxed[i] = new CompanionTowerState(TowerType.WITCH, 2, 0);
        }
        assertNull(brain().decideTower(withTowers(2000, 5, 30, 8, 60, eightMaxed), new TestMarket()).tower());
    }

    @Test
    void neverBuysTowersAboveTheLaneLimit() {
        CompanionDecision decision = brain().decide(situation(5000, 5, 30, 60, 60, true, false, 30),
                new TestMarket());
        assertNull(decision.tower());
    }

    @Test
    void sendsStrongestAffordableMonsterInsteadOfCheapest() {
        CompanionSituation rich = withTowers(200, 100, 30, 8, 60,
                new CompanionTowerState(TowerType.ARCHER, 1, 0));
        CompanionDecision decision = brain().decideMob(rich, new TestMarket());
        assertNotNull(decision.mob(), "expected a monster purchase");
        // Income share budget = (200 - 20) * 50% = 90: Zombie (75, +12) is the
        // strongest affordable monster, not the 5-gold Silverfish.
        assertEquals(MobType.ZOMBIE, decision.mob().type());
        assertEquals(75, decision.mob().cost());
    }

    @Test
    void prefersStrongerBasicWhenTheBiggestIsNotYetAffordable() {
        // Budget = (100 - 20) * 50% = 40: Zombie (75) is out, Chicken (10, +2)
        // beats Silverfish (5, +1).
        CompanionSituation lane = withTowers(100, 100, 30, 8, 60,
                new CompanionTowerState(TowerType.ARCHER, 1, 0));
        CompanionDecision decision = brain().decideMob(lane, new TestMarket());
        assertNotNull(decision.mob());
        assertEquals(MobType.CHICKEN, decision.mob().type());
    }

    @Test
    void savesForAStrongerMonsterWhenNothingAffordableFits() {
        TestMarket market = new TestMarket().withOffers(
                new MobOffer(MobType.ZOMBIE, 75, 12, false));
        CompanionSituation lane = withTowers(100, 100, 30, 8, 60,
                new CompanionTowerState(TowerType.ARCHER, 1, 0));
        CompanionDecision decision = brain().decideMob(lane, market);
        assertTrue(decision.mob() == null, "must keep saving instead of downgrading to a basic mob");
    }

    @Test
    void buysBossOnlyFromARichWarChest() {
        TestMarket market = new TestMarket().withOffers(
                new MobOffer(MobType.GHAST, 1000, 0, false),
                new MobOffer(MobType.ZOMBIE, 75, 12, false));
        CompanionTowerState archer = new CompanionTowerState(TowerType.ARCHER, 1, 0);

        // Rich enough to afford the Ghast budget-wise, but not 3x cost: economy mob wins.
        CompanionDecision notRichYet = brain().decideMob(
                withTowers(2200, 100, 30, 8, 60, archer), market);
        assertNotNull(notRichYet.mob());
        assertEquals(MobType.ZOMBIE, notRichYet.mob().type());

        // 3x cost in the bank: convert part of the war chest into boss pressure.
        CompanionDecision rich = brain().decideMob(
                withTowers(4000, 100, 30, 8, 60, archer), market);
        assertNotNull(rich.mob());
        assertEquals(MobType.GHAST, rich.mob().type());
    }

    @Test
    void infiniteStockBossIgnoresEmptyStock() {
        TestMarket market = new TestMarket().withOffers(
                new MobOffer(MobType.DEATH_RIDER, 1000, 0, true),
                new MobOffer(MobType.SILVERFISH, 5, 1, false));
        CompanionDecision decision = brain().decideMob(
                withTowers(4000, 100, 0, 8, 60, new CompanionTowerState(TowerType.ARCHER, 1, 0)),
                market);
        assertNotNull(decision.mob());
        assertEquals(MobType.DEATH_RIDER, decision.mob().type());
    }

    @Test
    void doesNotSummonDuringProtectionOrWithoutStock() {
        CompanionSituation protectedLane = new CompanionSituation(
                new LaneEconomyView(500, 100, 5, 8, 60, true, true, 30),
                List.of(new CompanionTowerState(TowerType.ARCHER, 1, 0)));
        assertNull(brain().decide(protectedLane, new TestMarket()).mob());

        CompanionSituation noStock = new CompanionSituation(
                new LaneEconomyView(500, 100, 0, 8, 60, true, false, 30),
                List.of(new CompanionTowerState(TowerType.ARCHER, 1, 0)));
        assertNull(brain().decide(noStock, new TestMarket()).mob());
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
    }

    @Test
    void upgradesArePreferredOnlyWhenTheTowerGoalIsMet() {
        CompanionSituation nearCap = new CompanionSituation(
                new LaneEconomyView(1000, 50, 30, 8, 60, true, false, 30),
                List.of(new CompanionTowerState(TowerType.ARCHER, 1, 0)));
        CompanionDecision decision = brain().decide(nearCap, new TestMarket());
        // 8 towers is at the normal target: upgrade the level-1 Archer.
        assertNotNull(decision.tower());
        assertEquals(TowerType.ARCHER, decision.tower().type());
        assertEquals(2, decision.tower().level());
        assertEquals(80, decision.tower().cost());
        assertFalse(decision.tower().isBaseTower(), "an upgrade is not a new base tower");
    }

    @Test
    void towerUpgradeRespectsEachTowersConfiguredMaxLevel() {
        // Witch has only two normal levels (250 -> 5250).
        CompanionDecision witchUpgrade = brain().decideTower(
                withTowers(10000, 50, 30, 8, 60, new CompanionTowerState(TowerType.WITCH, 1, 0)),
                new TestMarket());
        assertNotNull(witchUpgrade.tower());
        assertEquals(TowerType.WITCH, witchUpgrade.tower().type());
        assertEquals(2, witchUpgrade.tower().level());
        assertEquals(5000, witchUpgrade.tower().cost());

        // At level 2 the Witch is maxed and has no prestige branch: nothing to upgrade.
        CompanionDecision witchMaxed = brain().decideTower(
                withTowers(100000, 50, 30, 8, 60, new CompanionTowerState(TowerType.WITCH, 2, 0)),
                new TestMarket());
        assertNull(witchMaxed.tower());
    }

    @Test
    void prestigesMaxedTowerIntoARealBranch() {
        CompanionSituation lane = withTowers(30000, 50, 30, 8, 60,
                new CompanionTowerState(TowerType.ARCHER, 3, 0),
                new CompanionTowerState(TowerType.WITCH, 2, 0));
        CompanionDecision decision = brain().decideTower(lane, new TestMarket());
        assertNotNull(decision.tower());
        assertEquals(TowerType.ARCHER, decision.tower().type());
        assertEquals(4, decision.tower().level());
        assertTrue(decision.tower().prestige() == 1 || decision.tower().prestige() == 2);
        assertEquals(20000, decision.tower().cost());
        assertTrue(decision.tower().isPrestige());
        assertFalse(decision.tower().isBaseTower());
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
    void buildRotationCoversEveryTowerTypeInProgressionOrder() {
        CompanionBrain brain = new CompanionBrain(CompanionDifficulty.NORMAL, new Random(42L));
        TestMarket market = new TestMarket();
        List<TowerType> built = new ArrayList<>();
        for (int owned = 0; owned < TowerType.values().length; owned++) {
            CompanionTowerState[] states = new CompanionTowerState[owned];
            for (int i = 0; i < owned; i++) {
                states[i] = new CompanionTowerState(TowerType.ARCHER, 1, 0);
            }
            CompanionSituation lane = withTowers(1_000_000, 100, 30, owned, 60, states);
            CompanionDecision decision = brain.decideTower(lane, market);
            assertNotNull(decision.tower(), "expected a tower at owned=" + owned);
            assertTrue(decision.tower().isBaseTower());
            built.add(decision.tower().type());
        }
        assertEquals(List.of(TowerType.ARCHER, TowerType.SLIME, TowerType.MAGMA, TowerType.GUARDIAN,
                TowerType.TESLA, TowerType.WITCH, TowerType.VILLAGER, TowerType.ENDERMAN), built);
        assertEquals(EnumSet.allOf(TowerType.class), EnumSet.copyOf(built));
    }

    @Test
    void strongerOfferHelperCoversNewUnlocksAndEvolvedForms() {
        MobOffer chicken = new MobOffer(MobType.CHICKEN, 10, 2, false);
        MobOffer zombie = new MobOffer(MobType.ZOMBIE, 75, 12, false);
        MobOffer evolvedChicken = new MobOffer(MobType.PIGGY_BANK, 1500, 150, false, MobType.CHICKEN);
        assertEquals(MobType.CHICKEN, chicken.baseType());
        assertEquals(MobType.CHICKEN, evolvedChicken.baseType());
        assertEquals(MobType.PIGGY_BANK, evolvedChicken.type());
        assertTrue(CompanionBrain.isStrongerOffer(zombie, chicken), "newly unlocked monster is stronger");
        assertFalse(CompanionBrain.isStrongerOffer(chicken, zombie));
        assertTrue(CompanionBrain.isStrongerOffer(evolvedChicken, zombie), "evolved form is stronger");
    }

    @Test
    void difficultyAndTimingAreTunedAndRandom() {
        assertTrue(CompanionDifficulty.EASY.towerCap() < CompanionDifficulty.HARD.towerCap());
        assertTrue(CompanionDifficulty.EASY.targetTowers() >= TowerType.values().length,
                "all difficulties should be able to show every tower type");
        assertEquals(CompanionDifficulty.EASY, CompanionDifficulty.parse("easy"));
        assertEquals(CompanionDifficulty.NORMAL, CompanionDifficulty.parse("garbage"));
        assertEquals(CompanionDifficulty.NORMAL, CompanionDifficulty.parse(null));

        // Monster budgets keep part of the surplus for tower upgrades/prestige.
        assertEquals(50, CompanionDifficulty.NORMAL.mobBudget(120));
        assertEquals(0, CompanionDifficulty.NORMAL.mobBudget(20));
        assertTrue(CompanionDifficulty.EASY.mobBudget(120) < CompanionDifficulty.NORMAL.mobBudget(120));
        assertTrue(CompanionDifficulty.NORMAL.mobBudget(120) < CompanionDifficulty.HARD.mobBudget(120));

        // Manual clicks use a random pause inside each difficulty's range.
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

        // HARD always chooses auto-summon; EASY mixes manual clicks and auto-summon.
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
