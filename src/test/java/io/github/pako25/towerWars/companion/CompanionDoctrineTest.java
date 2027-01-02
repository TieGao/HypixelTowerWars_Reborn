package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.tower.TowerType;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies the explicit per-tower cost/function/counter/stage metadata. */
class CompanionDoctrineTest {

    @Test
    void everyTowerHasEfficiencyFunctionsCountersAndStages() {
        for (TowerType type : TowerType.values()) {
            CompanionTowerDoctrine.Entry entry = CompanionTowerDoctrine.entry(type);
            assertNotNull(entry, "missing doctrine for " + type);
            for (CompanionStage stage : CompanionStage.values()) {
                int efficiency = entry.efficiency(stage);
                assertTrue(efficiency >= 1 && efficiency <= 5,
                        type + " efficiency in " + stage + " = " + efficiency);
            }
            assertFalse(entry.functions().isEmpty(), type + " needs function tags");
            assertFalse(entry.counters().isEmpty(), type + " needs counter cards");
            assertFalse(entry.preferredStages().isEmpty(), type + " needs preferred stages");
            assertFalse(entry.counterCard().isBlank(), type + " needs a counter-card note");
        }
    }

    @Test
    void towerCounterCardsAnswerTheirThreats() {
        assertTrue(CompanionTowerDoctrine.entry(TowerType.ARCHER).counters()
                .containsAll(EnumSet.of(CompanionThreat.DODGER, CompanionThreat.FAST)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.SLIME).counters()
                .containsAll(EnumSet.of(CompanionThreat.SWARM, CompanionThreat.FAST, CompanionThreat.SPLITTER)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.MAGMA).counters()
                .containsAll(EnumSet.of(CompanionThreat.SWARM, CompanionThreat.TANK)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.WITCH).counters()
                .containsAll(EnumSet.of(CompanionThreat.ARMORED, CompanionThreat.TANK, CompanionThreat.BOSS)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.GUARDIAN).counters()
                .containsAll(EnumSet.of(CompanionThreat.HEALER, CompanionThreat.ABILITY_CASTER)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.TESLA).counters()
                .containsAll(EnumSet.of(CompanionThreat.BOSS, CompanionThreat.TANK, CompanionThreat.DODGER)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.VILLAGER).counters()
                .contains(CompanionThreat.ABILITY_CASTER));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.ENDERMAN).counters()
                .containsAll(EnumSet.of(CompanionThreat.FAST, CompanionThreat.BOSS)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.VILLAGER).preferredStages()
                .equals(Set.of(CompanionStage.LATE)));
        assertTrue(CompanionTowerDoctrine.entry(TowerType.TESLA).functions()
                .contains(CompanionTowerDoctrine.Function.BOSS_KILLER));
    }

    @Test
    void mobTypesMapToThreatTags() {
        assertTrue(CompanionThreat.of(MobType.ZOMBIE).contains(CompanionThreat.SPLITTER));
        assertTrue(CompanionThreat.of(MobType.PRIEST).contains(CompanionThreat.HEALER));
        assertTrue(CompanionThreat.of(MobType.HIGH_PRIEST).contains(CompanionThreat.HEALER));
        assertTrue(CompanionThreat.of(MobType.GHAST).containsAll(
                EnumSet.of(CompanionThreat.BOSS, CompanionThreat.ARMORED, CompanionThreat.TANK)));
        assertTrue(CompanionThreat.of(MobType.DEATH_RIDER).containsAll(
                EnumSet.of(CompanionThreat.BOSS, CompanionThreat.FAST)));
        assertTrue(CompanionThreat.of(MobType.BLACK_SPIDER).containsAll(
                EnumSet.of(CompanionThreat.FAST, CompanionThreat.ABILITY_CASTER)));
        assertTrue(CompanionThreat.of(MobType.WOLF).containsAll(
                EnumSet.of(CompanionThreat.DODGER, CompanionThreat.FAST)));
        assertTrue(CompanionThreat.of(MobType.LEATHER_ZOMBIE).contains(CompanionThreat.ARMORED));
        assertTrue(CompanionThreat.of(null).isEmpty());
    }

    @Test
    void stageClassificationMovesFromEarlyToMidToLate() {
        CompanionDifficulty normal = CompanionDifficulty.NORMAL;
        CompanionSituation early = new CompanionSituation(
                new LaneEconomyView(20, 100, 30, 2, 60, true, false, 30),
                List.of(new CompanionTowerState(TowerType.ARCHER, 1, 0),
                        new CompanionTowerState(TowerType.SLIME, 1, 0)));
        assertEquals(CompanionStage.EARLY, CompanionStage.of(early, normal));

        CompanionSituation mid = new CompanionSituation(
                new LaneEconomyView(100, 5, 30, 3, 60, true, false, 30),
                List.of(new CompanionTowerState(TowerType.ARCHER, 1, 0),
                        new CompanionTowerState(TowerType.SLIME, 1, 0),
                        new CompanionTowerState(TowerType.ARCHER, 1, 0)));
        assertEquals(CompanionStage.MID, CompanionStage.of(mid, normal));

        List<CompanionTowerState> coreLvl1 = List.of(
                new CompanionTowerState(TowerType.ARCHER, 1, 0),
                new CompanionTowerState(TowerType.SLIME, 1, 0),
                new CompanionTowerState(TowerType.MAGMA, 1, 0),
                new CompanionTowerState(TowerType.GUARDIAN, 1, 0),
                new CompanionTowerState(TowerType.TESLA, 1, 0),
                new CompanionTowerState(TowerType.WITCH, 1, 0));
        assertEquals(CompanionStage.MID, CompanionStage.of(
                new CompanionSituation(new LaneEconomyView(1000, 5, 30, 6, 60, true, false, 30), coreLvl1),
                normal));
        assertEquals(CompanionStage.LATE, CompanionStage.of(
                new CompanionSituation(new LaneEconomyView(1000, 100, 30, 6, 60, true, false, 30), coreLvl1),
                normal));

        List<CompanionTowerState> coreLvl2 = List.of(
                new CompanionTowerState(TowerType.ARCHER, 2, 0),
                new CompanionTowerState(TowerType.SLIME, 2, 0),
                new CompanionTowerState(TowerType.MAGMA, 2, 0),
                new CompanionTowerState(TowerType.GUARDIAN, 2, 0),
                new CompanionTowerState(TowerType.TESLA, 2, 0),
                new CompanionTowerState(TowerType.WITCH, 2, 0));
        assertEquals(CompanionStage.LATE, CompanionStage.of(
                new CompanionSituation(new LaneEconomyView(3000, 5, 30, 6, 60, true, false, 30), coreLvl2),
                normal));
    }

    @Test
    void prestigeBranchPreferencesFollowCounterCards() {
        Set<CompanionThreat> none = Set.of();
        assertEquals(1, CompanionTowerDoctrine.preferredPrestigeBranch(
                TowerType.ARCHER, EnumSet.of(CompanionThreat.BOSS)));
        assertEquals(2, CompanionTowerDoctrine.preferredPrestigeBranch(TowerType.ARCHER, none));
        assertEquals(1, CompanionTowerDoctrine.preferredPrestigeBranch(
                TowerType.SLIME, EnumSet.of(CompanionThreat.FAST)));
        assertEquals(2, CompanionTowerDoctrine.preferredPrestigeBranch(TowerType.SLIME, none));
        assertEquals(1, CompanionTowerDoctrine.preferredPrestigeBranch(
                TowerType.MAGMA, EnumSet.of(CompanionThreat.TANK)));
        assertEquals(2, CompanionTowerDoctrine.preferredPrestigeBranch(TowerType.MAGMA, none));
        assertEquals(2, CompanionTowerDoctrine.preferredPrestigeBranch(
                TowerType.GUARDIAN, EnumSet.of(CompanionThreat.HEALER)));
        assertEquals(1, CompanionTowerDoctrine.preferredPrestigeBranch(TowerType.GUARDIAN, none));
        assertEquals(1, CompanionTowerDoctrine.preferredPrestigeBranch(
                TowerType.TESLA, EnumSet.of(CompanionThreat.BOSS)));
        assertEquals(2, CompanionTowerDoctrine.preferredPrestigeBranch(TowerType.TESLA, none));
    }

    @Test
    void companionOnlyMatchClosesOnceNoHumanIsPlaying() {
        assertTrue(CompanionMatchRules.shouldCloseMatch(true, false, false, false));
        assertFalse(CompanionMatchRules.shouldCloseMatch(true, true, false, false),
                "a still-playing human keeps the match alive");
        assertFalse(CompanionMatchRules.shouldCloseMatch(false, false, false, false),
                "a match without companion lanes keeps the normal timeout/grace rules");
        assertFalse(CompanionMatchRules.shouldCloseMatch(true, false, true, false));
        assertFalse(CompanionMatchRules.shouldCloseMatch(true, false, false, true));
    }
}
