package io.github.pako25.towerWars.Player;

import io.github.pako25.towerWars.Arena.Track;
import io.github.pako25.towerWars.GameManagment.Game;
import io.github.pako25.towerWars.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class Sidebar {
    private final Game game;
    private final TWPlayer twPlayer;
    private Scoreboard scoreboard;
    private int lastCoin;
    private int lastIncome;
    private int lastNextIncome;
    private int lastTimer = 0;

    private final HashMap<Location, TrackLivesAndScoreboardIndexHolder> lastTrackLivesAndIndexes = new HashMap<>();

    public Sidebar(Game game, TWPlayer twPlayer) {
        this.game = game;
        this.twPlayer = twPlayer;
        // Start from the team's actual pool (solo 75/5, team 50/5) rather than
        // hard-coded solo defaults. TWPlayer.gameStart attaches the shared
        // TeamState before constructing the sidebar, so both team members show
        // the same starting values.
        this.lastCoin = twPlayer.getCoin();
        this.lastIncome = twPlayer.getIncome();
        this.lastNextIncome = twPlayer.getIncome();
        showSidebar();
    }

    public void showSidebar() {
        Player player = twPlayer.getPlayer();

        ScoreboardManager manager = Bukkit.getScoreboardManager();
        scoreboard = manager.getNewScoreboard();

        Objective objective = scoreboard.registerNewObjective(
                String.valueOf(player.getUniqueId()),
                Criteria.DUMMY,
                Lang.c(player, "sidebar.title")
        );
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        objective.getScore(timerBuilder(lastTimer)).setScore(14);
        objective.getScore(goldBuilder(lastCoin)).setScore(5);
        objective.getScore(incomeBuilder(lastIncome)).setScore(4);
        objective.getScore(nextIncomeBuilder(lastNextIncome)).setScore(3);

        objective.getScore("").setScore(6);
        List<Track> trackList = game.getTrackList();
        for (int i = 0; i < trackList.size(); i++) {
            Track track = trackList.get(i);
            int index = 7 + i;
            objective.getScore(trackBuilder(track, track.getLives())).setScore(index);
            lastTrackLivesAndIndexes.put(track.getTrackSpawn(), new TrackLivesAndScoreboardIndexHolder(track.getLives(), index));
        }
        objective.getScore(" ").setScore(8 + trackList.size());

        player.setScoreboard(scoreboard);
    }

    public void updateSidebar(int coin, int income, int nextIncome, int timer, boolean tracksChanged) {
        if (scoreboard == null) return;

        Objective objective = scoreboard.getObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return;

        if (tracksChanged) {
            List<Track> trackList = game.getTrackList();
            for (Track track : trackList) {
                TrackLivesAndScoreboardIndexHolder record = lastTrackLivesAndIndexes.get(track.getTrackSpawn());
                if (record == null) continue;
                if (track.getLives() != record.lives) {
                    scoreboard.resetScores(trackBuilder(track, record.lives));
                    objective.getScore(trackBuilder(track, track.getLives())).setScore(record.index);
                    record.lives = track.getLives();
                }
            }
            return;
        }

        if (coin != lastCoin) {
            scoreboard.resetScores(goldBuilder(lastCoin));
            objective.getScore(goldBuilder(coin)).setScore(5);
            lastCoin = coin;
        }
        if (income != lastIncome) {
            scoreboard.resetScores(incomeBuilder(lastIncome));
            objective.getScore(incomeBuilder(income)).setScore(4);
            lastIncome = income;
        }
        if (nextIncome != lastNextIncome) {
            scoreboard.resetScores(nextIncomeBuilder(lastNextIncome));
            objective.getScore(nextIncomeBuilder(nextIncome)).setScore(3);
            lastNextIncome = nextIncome;
        }
        if (timer != lastTimer) {
            scoreboard.resetScores(timerBuilder(lastTimer));
            objective.getScore(timerBuilder(timer)).setScore(14);
            lastTimer = timer;
        }
    }

    public void delete() {
        if (scoreboard == null) return;
        scoreboard.clearSlot(DisplaySlot.SIDEBAR);
        this.scoreboard = null;
    }

    private String goldBuilder(int gold) {
        return Lang.legacy(twPlayer.getPlayer(), "sidebar.gold", Component.text(gold, NamedTextColor.YELLOW));
    }

    private String incomeBuilder(int income) {
        return Lang.legacy(twPlayer.getPlayer(), "sidebar.income", Component.text(income, NamedTextColor.YELLOW));
    }

    private String nextIncomeBuilder(int nextIncome) {
        return Lang.legacy(twPlayer.getPlayer(), "sidebar.next_income", Component.text(nextIncome, NamedTextColor.YELLOW));
    }

    private String timerBuilder(int totalSeconds) {
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return Lang.legacy(twPlayer.getPlayer(), "sidebar.timer",
                Component.text(minutes + ":" + (seconds >= 10 ? seconds : "0" + seconds), NamedTextColor.GREEN));
    }

    private String trackBuilder(Track track, int lives) {
        Player player = twPlayer.getPlayer();
        NamedTextColor color = track.getColor();
        String name = colorName(player, color);
        String line = Lang.legacy(player, "sidebar.track_line", Component.text(name, color), lives);
        if (track.getUUID().equals(twPlayer.getTrack().getUUID())) {
            line = line + Lang.legacy(player, "sidebar.you");
        }
        return line;
    }

    /**
     * Localized display name for a lane colour (e.g. {@code RED} -> {@code 红色}).
     * GOLD is shown as ORANGE, matching the original sidebar/track messages.
     */
    public static String colorName(Player player, NamedTextColor color) {
        if (color == null) return Lang.legacy(player, "sidebar.color.unknown");
        String name = color.toString().toLowerCase(Locale.ROOT);
        if (name.equals("gold")) name = "orange";
        return Lang.legacy(player, "sidebar.color." + name);
    }
}

class TrackLivesAndScoreboardIndexHolder {
    public int lives;
    public int index;

    public TrackLivesAndScoreboardIndexHolder(int lives, int index) {
        this.lives = lives;
        this.index = index;
    }
}
