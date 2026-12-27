package io.github.pako25.towerWars.Player;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Per-match sidebar with stable row identities and original scoreboard restore.
 *
 * <p>Each row is a fixed unique, invisible entry whose visible text lives in
 * its Team prefix, so lane updates, language switches and 6-lane matches can
 * never collide on old string keys or score values. The entry itself must not
 * render: Minecraft displays prefix + entry + suffix, so a readable entry like
 * {@code tw-row-0} would leak into every line. The player's pre-match
 * scoreboard is saved once and restored on {@link #delete()}.</p>
 */
public class Sidebar {

    private static final int TIMER_SLOT = 14;
    private static final int GOLD_SLOT = 5;
    private static final int INCOME_SLOT = 4;
    private static final int NEXT_INCOME_SLOT = 3;
    private static final int LANE_BASE_SLOT = 7;
    private static final int MAX_LANES = 6;
    private static final int ROW_COUNT = 16;

    private final Game game;
    private final TWPlayer twPlayer;
    private final Scoreboard originalScoreboard;
    private Scoreboard scoreboard;
    private Team[] rowTeams;
    private int lastCoin;
    private int lastIncome;
    private int lastNextIncome;
    private int lastTimer = 0;

    public Sidebar(Game game, TWPlayer twPlayer) {
        this.game = game;
        this.twPlayer = twPlayer;
        this.originalScoreboard = twPlayer.getPlayer().getScoreboard();
        this.lastCoin = twPlayer.getCoin();
        this.lastIncome = twPlayer.getIncome();
        this.lastNextIncome = twPlayer.getIncome();
        showSidebar();
    }

    public void showSidebar() {
        Player player = twPlayer.getPlayer();
        ScoreboardManagerHolder holder = new ScoreboardManagerHolder();
        scoreboard = holder.newScoreboard();

        Objective objective = scoreboard.registerNewObjective(
                "tw_sb_" + player.getUniqueId().toString().substring(0, 8),
                Criteria.DUMMY,
                Lang.c(player, "sidebar.title"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        rowTeams = new Team[ROW_COUNT];
        for (int i = 0; i < ROW_COUNT; i++) {
            String entry = invisibleEntry(i);
            Team team = scoreboard.registerNewTeam("tw-team-" + i);
            team.addEntry(entry);
            team.suffix(Component.empty());
            rowTeams[i] = team;
            objective.getScore(entry).setScore(ROW_COUNT - 1 - i);
        }
        // Assign fixed score slots to logical rows without string collisions.
        setRow(TIMER_SLOT, timerBuilder(lastTimer));
        setRow(6, Component.empty());
        List<Track> trackList = game.getTrackList();
        for (int i = 0; i < Math.min(trackList.size(), MAX_LANES); i++) {
            setRow(LANE_BASE_SLOT + i, trackBuilder(trackList.get(i)));
        }
        setRow(8 + Math.min(trackList.size(), MAX_LANES), Component.empty());
        setRow(GOLD_SLOT, goldBuilder(lastCoin));
        setRow(INCOME_SLOT, incomeBuilder(lastIncome));
        setRow(NEXT_INCOME_SLOT, nextIncomeBuilder(lastNextIncome));

        player.setScoreboard(scoreboard);
    }

    public void updateSidebar(int coin, int income, int nextIncome, int timer, boolean tracksChanged) {
        if (scoreboard == null || rowTeams == null) return;
        Player player = twPlayer.getPlayer();
        if (tracksChanged) {
            List<Track> trackList = game.getTrackList();
            for (int i = 0; i < Math.min(trackList.size(), MAX_LANES); i++) {
                setRow(LANE_BASE_SLOT + i, trackBuilder(trackList.get(i)));
            }
            return;
        }
        if (coin != lastCoin) {
            setRow(GOLD_SLOT, goldBuilder(coin));
            lastCoin = coin;
        }
        if (income != lastIncome) {
            setRow(INCOME_SLOT, incomeBuilder(income));
            lastIncome = income;
        }
        if (nextIncome != lastNextIncome) {
            setRow(NEXT_INCOME_SLOT, nextIncomeBuilder(nextIncome));
            lastNextIncome = nextIncome;
        }
        if (timer != lastTimer) {
            setRow(TIMER_SLOT, timerBuilder(timer));
            lastTimer = timer;
        }
    }

    /** Restores the player's original scoreboard (if still active) and clears state. */
    public void delete() {
        if (scoreboard == null) return;
        Player player = twPlayer.getPlayer();
        scoreboard.clearSlot(DisplaySlot.SIDEBAR);
        if (player != null && player.getScoreboard() == scoreboard
                && originalScoreboard != null && originalScoreboard != scoreboard) {
            player.setScoreboard(originalScoreboard);
        }
        this.scoreboard = null;
        this.rowTeams = null;
    }

    /** Maps a logical scoreboard score (0..15) onto its stable team prefix. */
    private void setRow(int score, Component text) {
        int index = ROW_COUNT - 1 - score;
        if (index < 0 || index >= ROW_COUNT || rowTeams[index] == null) return;
        rowTeams[index].prefix(text);
    }

    /**
     * A unique scoreboard entry that renders no glyphs. Legacy formatting
     * codes are invisible but still count as distinct entry strings, which is
     * what lets all 16 rows keep stable score values.
     */
    private static String invisibleEntry(int index) {
        return String.format(Locale.ROOT, "§%x§r", index & 0xF);
    }

    private Component goldBuilder(int gold) {
        return Lang.c(twPlayer.getPlayer(), "sidebar.gold", Component.text(gold, NamedTextColor.YELLOW));
    }

    private Component incomeBuilder(int income) {
        return Lang.c(twPlayer.getPlayer(), "sidebar.income", Component.text(income, NamedTextColor.YELLOW));
    }

    private Component nextIncomeBuilder(int nextIncome) {
        return Lang.c(twPlayer.getPlayer(), "sidebar.next_income", Component.text(nextIncome, NamedTextColor.YELLOW));
    }

    private Component timerBuilder(int totalSeconds) {
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return Lang.c(twPlayer.getPlayer(), "sidebar.timer",
                Component.text(minutes + ":" + (seconds >= 10 ? seconds : "0" + seconds), NamedTextColor.GREEN));
    }

    private Component trackBuilder(Track track) {
        Player player = twPlayer.getPlayer();
        NamedTextColor color = track.getColor();
        Component name = colorNameComponent(player, color);
        Component line = Lang.c(player, "sidebar.track_line", name, track.getLives());
        if (twPlayer.getTrack() != null && track.getUUID().equals(twPlayer.getTrack().getUUID())) {
            line = line.append(Lang.c(player, "sidebar.you"));
        }
        return line;
    }

    /** Localized lane colour as a Component (GOLD is displayed as ORANGE). */
    public static Component colorNameComponent(Player player, NamedTextColor color) {
        if (color == null) return Lang.c(player, "sidebar.color.unknown");
        String name = color.toString().toLowerCase(Locale.ROOT);
        if (name.equals("gold")) name = "orange";
        return Lang.c(player, "sidebar.color." + name);
    }

    /** @deprecated use {@link #colorNameComponent(Player, NamedTextColor)}. */
    @Deprecated
    public static String colorName(Player player, NamedTextColor color) {
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                .serialize(colorNameComponent(player, color));
    }

    private static final class ScoreboardManagerHolder {
        private Scoreboard newScoreboard() {
            return Bukkit.getScoreboardManager().getNewScoreboard();
        }
    }
}
