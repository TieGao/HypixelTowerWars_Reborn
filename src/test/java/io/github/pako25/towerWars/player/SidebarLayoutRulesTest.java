package io.github.pako25.towerWars.player;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-JVM tests for the sidebar row layout rules. No Bukkit runtime is touched.
 */
class SidebarLayoutRulesTest {

    @Test
    void laneCountsOneToSixHaveExactCompactSectionOrder() {
        for (int count = 1; count <= 6; count++) {
            List<SidebarLayoutRules.Row> rows = SidebarLayoutRules.layout(count);
            assertEquals(count + 6, rows.size(), "total line count for " + count + " lanes");

            assertEquals(SidebarLayoutRules.RowKind.TIMER, rows.get(0).kind());
            assertEquals("timer", rows.get(0).key());
            assertEquals(-1, rows.get(0).laneIndex());

            assertEquals(SidebarLayoutRules.RowKind.SPACER, rows.get(1).kind());
            assertEquals("spacer_top", rows.get(1).key());

            for (int i = 0; i < count; i++) {
                SidebarLayoutRules.Row lane = rows.get(2 + i);
                assertEquals(SidebarLayoutRules.RowKind.LANE, lane.kind());
                assertEquals(i, lane.laneIndex(), "lane order must follow trackList order");
                assertEquals("lane_" + i, lane.key());
            }

            assertEquals(SidebarLayoutRules.RowKind.SPACER, rows.get(count + 2).kind());
            assertEquals("spacer_bottom", rows.get(count + 2).key());
            assertEquals(SidebarLayoutRules.RowKind.GOLD, rows.get(count + 3).kind());
            assertEquals(SidebarLayoutRules.RowKind.INCOME, rows.get(count + 4).kind());
            assertEquals(SidebarLayoutRules.RowKind.NEXT_INCOME, rows.get(count + 5).kind());
        }
    }

    @Test
    void adjacentLinesHaveAdjacentScoresAndEachSeparatorIsExactlyOneLine() {
        for (int count = 1; count <= 6; count++) {
            List<SidebarLayoutRules.Row> rows = SidebarLayoutRules.layout(count);
            // Sorted by score descending (client render order), no score gaps.
            Map<Integer, SidebarLayoutRules.Row> byScore = new TreeMap<>(java.util.Comparator.reverseOrder());
            for (SidebarLayoutRules.Row row : rows) {
                assertEquals(null, byScore.put(row.score(), row), "duplicate score " + row.score());
            }
            List<SidebarLayoutRules.Row> rendered = new ArrayList<>(byScore.values());
            assertEquals(rows.size(), rendered.size());
            for (int i = 0; i < rendered.size(); i++) {
                assertEquals(rendered.size() - 1 - i, rendered.get(i).score(),
                        "contiguous descending scores, no unused score gaps");
                assertEquals(rows.get(i).key(), rendered.get(i).key(), "render order matches layout order");
            }

            // Client only renders entries that have a score: rows separated by
            // one spacer have score difference 2, directly adjacent rows diff 1.
            int timer = scoreOf(rows, SidebarLayoutRules.RowKind.TIMER, -1);
            int firstLane = scoreOf(rows, SidebarLayoutRules.RowKind.LANE, 0);
            int lastLane = scoreOf(rows, SidebarLayoutRules.RowKind.LANE, count - 1);
            int gold = scoreOf(rows, SidebarLayoutRules.RowKind.GOLD, -1);
            int income = scoreOf(rows, SidebarLayoutRules.RowKind.INCOME, -1);
            int next = scoreOf(rows, SidebarLayoutRules.RowKind.NEXT_INCOME, -1);

            assertEquals(2, timer - firstLane, "exactly 1 blank line between timer and first lane");
            for (int i = 0; i < count - 1; i++) {
                assertEquals(1, scoreOf(rows, SidebarLayoutRules.RowKind.LANE, i)
                        - scoreOf(rows, SidebarLayoutRules.RowKind.LANE, i + 1), "lanes are adjacent");
            }
            assertEquals(2, lastLane - gold, "exactly 1 blank line between last lane and gold");
            assertEquals(1, gold - income, "gold and income adjacent");
            assertEquals(1, income - next, "income and next income adjacent");
        }
    }

    @Test
    void bottomScoresAreConstantAndSixLaneTimerNeverCollides() {
        for (int count = 0; count <= 6; count++) {
            List<SidebarLayoutRules.Row> rows = SidebarLayoutRules.layout(count);
            assertEquals(SidebarLayoutRules.NEXT_INCOME_SCORE,
                    scoreOf(rows, SidebarLayoutRules.RowKind.NEXT_INCOME, -1));
            assertEquals(SidebarLayoutRules.INCOME_SCORE,
                    scoreOf(rows, SidebarLayoutRules.RowKind.INCOME, -1));
            assertEquals(SidebarLayoutRules.GOLD_SCORE,
                    scoreOf(rows, SidebarLayoutRules.RowKind.GOLD, -1));

            Set<Integer> scores = new HashSet<>();
            for (SidebarLayoutRules.Row row : rows) {
                assertTrue(scores.add(row.score()), "all scores unique for laneCount=" + count);
            }
        }

        List<SidebarLayoutRules.Row> full = SidebarLayoutRules.layout(6);
        int timerScore = scoreOf(full, SidebarLayoutRules.RowKind.TIMER, -1);
        int topSpacerScore = full.get(1).score();
        assertEquals(11, timerScore);
        assertEquals(10, topSpacerScore);
        assertNotEquals(timerScore, SidebarLayoutRules.BOTTOM_SPACER_SCORE);
        assertNotEquals(topSpacerScore, SidebarLayoutRules.BOTTOM_SPACER_SCORE);
        // Highest score means timer is always the top line.
        assertEquals(full.size() - 1, timerScore);
    }

    @Test
    void neverProducesAdjacentSpacerRowsEvenForZeroOrClampedCounts() {
        for (int rawCount = -5; rawCount <= 20; rawCount++) {
            List<SidebarLayoutRules.Row> rows = SidebarLayoutRules.layout(rawCount);
            int spacers = 0;
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).kind() == SidebarLayoutRules.RowKind.SPACER) {
                    spacers++;
                    if (i + 1 < rows.size()) {
                        assertNotEquals(SidebarLayoutRules.RowKind.SPACER, rows.get(i + 1).kind(),
                                "no two adjacent spacer lines");
                    }
                }
            }
            int expectedCount = SidebarLayoutRules.clampLaneCount(rawCount);
            assertEquals(expectedCount == 0 ? 1 : 2, spacers);
        }
    }

    @Test
    void laneCountClampsToSupportedBounds() {
        assertEquals(6, SidebarLayoutRules.MAX_LANES);
        assertEquals(SidebarLayoutRules.layout(0), SidebarLayoutRules.layout(-3));
        assertEquals(SidebarLayoutRules.layout(6), SidebarLayoutRules.layout(99));
        assertEquals(0, SidebarLayoutRules.clampLaneCount(Integer.MIN_VALUE));
        assertEquals(6, SidebarLayoutRules.clampLaneCount(Integer.MAX_VALUE));
    }

    @Test
    void shrinkingGrowingAndRevivingReconcilesToExactKeySetWithNoStaleLanes() {
        // Mirrors Sidebar.syncRows reconciliation against a simulated client map.
        Map<String, Integer> clientScoresByEntry = new HashMap<>();
        int[] sequence = {6, 4, 2, 1, 6, 3, 5, 0, 2, 6, 1};
        for (int rawCount : sequence) {
            List<SidebarLayoutRules.Row> desired = SidebarLayoutRules.layout(rawCount);
            Set<String> desiredKeys = new HashSet<>();
            for (SidebarLayoutRules.Row row : desired) desiredKeys.add(row.key());

            clientScoresByEntry.keySet().removeIf(key -> !desiredKeys.contains(key));
            for (SidebarLayoutRules.Row row : desired) {
                clientScoresByEntry.put(row.key(), row.score());
            }

            assertEquals(desired.size(), clientScoresByEntry.size(),
                    "no leftover rows after laneCount=" + rawCount);
            assertEquals(desired.size(), new HashSet<>(clientScoresByEntry.values()).size(),
                    "no two live entries share a score after laneCount=" + rawCount);
            for (SidebarLayoutRules.Row row : desired) {
                assertEquals(Integer.valueOf(row.score()), clientScoresByEntry.get(row.key()));
            }

            int expectedLanes = SidebarLayoutRules.clampLaneCount(rawCount);
            long laneEntries = clientScoresByEntry.keySet().stream()
                    .filter(k -> k.startsWith("lane_")).count();
            assertEquals(expectedLanes, laneEntries);
            assertTrue(desiredKeys.contains("timer"));
            assertTrue(desiredKeys.contains("gold"));
        }
    }

    @Test
    void shrinkingRemovesOnlyExcessLaneSlotsAndKeepsFixedSections() {
        Set<String> sixKeys = keysOf(SidebarLayoutRules.layout(6));
        Set<String> twoKeys = keysOf(SidebarLayoutRules.layout(2));

        Set<String> removed = new HashSet<>(sixKeys);
        removed.removeAll(twoKeys);
        assertEquals(Set.of("lane_2", "lane_3", "lane_4", "lane_5"), removed);

        Set<String> added = new HashSet<>(twoKeys);
        added.removeAll(sixKeys);
        assertTrue(added.isEmpty());
    }

    @Test
    void backingEntriesAreSafeUniqueAndNeverHiddenOrWildcard() {
        for (int count = 0; count <= 6; count++) {
            Set<String> entries = new HashSet<>();
            for (SidebarLayoutRules.Row row : SidebarLayoutRules.layout(count)) {
                String entry = SidebarLayoutRules.entryFor(row.key());
                assertTrue(entries.add(entry), "distinct entry within layout for " + row.key());
                assertFalse(entry.isEmpty());
                assertFalse(entry.startsWith("#"), "'#' owners are isHidden() in PlayerScoreEntry");
                assertNotEquals("*", entry);
                assertTrue(entry.length() <= 40, "short ASCII entry, well under protocol limits");
                for (int i = 0; i < entry.length(); i++) {
                    char c = entry.charAt(i);
                    assertTrue(c >= 32 && c < 127, "printable ASCII only");
                }
            }
        }
    }

    private static int scoreOf(List<SidebarLayoutRules.Row> rows,
                               SidebarLayoutRules.RowKind kind, int laneIndex) {
        for (SidebarLayoutRules.Row row : rows) {
            if (row.kind() == kind && row.laneIndex() == laneIndex) return row.score();
        }
        throw new AssertionError("row not found: " + kind + " lane=" + laneIndex);
    }

    private static Set<String> keysOf(List<SidebarLayoutRules.Row> rows) {
        Set<String> keys = new HashSet<>();
        for (SidebarLayoutRules.Row row : rows) keys.add(row.key());
        return keys;
    }
}
