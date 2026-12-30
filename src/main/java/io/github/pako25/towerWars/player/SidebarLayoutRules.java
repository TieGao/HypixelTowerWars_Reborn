package io.github.pako25.towerWars.player;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure layout rules for the per-player sidebar (no Bukkit or Adventure types).
 *
 * <p>Minecraft only renders entries that currently have a score, ordered by
 * score descending, and missing score values take up no space. Emitting one row
 * per intended line with contiguous scores {@code size - 1 ... 0} therefore
 * guarantees the client renders exactly these lines and no hidden gap rows.</p>
 *
 * <p>Top-to-bottom order for 1..6 lanes is: timer, one spacer, lanes in
 * {@code game.getTrackList()} order, one spacer, gold, income, next income.
 * The bottom four lines (bottom spacer, gold, income, next income) always keep
 * scores 3, 2, 1, 0, lanes occupy {@code 4 .. count + 3} with lane 0 highest, and
 * timer sits at {@code count + 5} (6 for 1 lane, 11 for 6 lanes). Separators can
 * never collide with the timer even at 6 lanes.</p>
 */
final class SidebarLayoutRules {

    static final int MAX_LANES = 6;

    static final int NEXT_INCOME_SCORE = 0;
    static final int INCOME_SCORE = 1;
    static final int GOLD_SCORE = 2;
    static final int BOTTOM_SPACER_SCORE = 3;

    enum RowKind {
        TIMER,
        SPACER,
        LANE,
        GOLD,
        INCOME,
        NEXT_INCOME
    }

    /**
     * One visible line in top-to-bottom render order.
     *
     * @param kind      row category
     * @param key       stable logical identity of this slot
     * @param score     score value; contiguous and unique across the list
     * @param laneIndex index into {@code game.getTrackList()} for LANE rows, -1 otherwise
     */
    record Row(RowKind kind, String key, int score, int laneIndex) {
    }

    private SidebarLayoutRules() {
    }

    /** Clamps a raw track count into {@code 0..MAX_LANES}. */
    static int clampLaneCount(int laneCount) {
        return Math.max(0, Math.min(laneCount, MAX_LANES));
    }

    /**
     * Computes the exact ordered row set and contiguous scores for a lane count.
     * Lane counts outside {@code 0..MAX_LANES} are clamped. A degenerate 0-lane
     * state renders a single spacer between timer and gold so no two spacer
     * lines ever appear back to back.
     */
    static List<Row> layout(int laneCount) {
        int count = clampLaneCount(laneCount);
        List<Row> rows = new ArrayList<>(count + 6);
        rows.add(new Row(RowKind.TIMER, "timer", 0, -1));
        if (count > 0) {
            rows.add(new Row(RowKind.SPACER, "spacer_top", 0, -1));
            for (int i = 0; i < count; i++) {
                rows.add(new Row(RowKind.LANE, "lane_" + i, 0, i));
            }
            rows.add(new Row(RowKind.SPACER, "spacer_bottom", 0, -1));
        } else {
            rows.add(new Row(RowKind.SPACER, "spacer_bottom", 0, -1));
        }
        rows.add(new Row(RowKind.GOLD, "gold", 0, -1));
        rows.add(new Row(RowKind.INCOME, "income", 0, -1));
        rows.add(new Row(RowKind.NEXT_INCOME, "next_income", 0, -1));

        int size = rows.size();
        List<Row> scored = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            Row row = rows.get(i);
            scored.add(new Row(row.kind(), row.key(), size - 1 - i, row.laneIndex()));
        }
        return List.copyOf(scored);
    }

    /**
     * Stable String entry backing a logical row key. The entry text itself is
     * never rendered because every score always has a non-null
     * {@code customName}. Entries deliberately do not start with {@code '#'}
     * (vanilla treats {@code '#'} owners as hidden internal scores) or equal
     * {@code '*'}, and stay well within legacy length limits.
     */
    static String entryFor(String key) {
        return "tw_" + key;
    }
}
