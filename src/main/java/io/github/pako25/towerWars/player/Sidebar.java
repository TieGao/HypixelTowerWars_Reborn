package io.github.pako25.towerWars.player;

import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.game.Game;
import io.github.pako25.towerWars.lang.Lang;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Per-match sidebar with compact contiguous rows and original scoreboard restore.
 *
 * <p>Only rows returned by {@link SidebarLayoutRules#layout(int)} are registered
 * on the scoreboard, with contiguous scores so the client never inserts extra
 * blank lines for unused score values. Each row uses a stable, non-{@code '#'}
 * String entry (never added to a Team) and puts all visible text in
 * {@link Score#customName(Component)} (sent as the packet's {@code display}
 * component). Because {@code customName} is always non-null — empty component on
 * spacer lines — the entry string itself never renders and no Team
 * prefix/suffix packets are needed. Numbers are hidden on both the objective
 * and every score via {@link NumberFormat#blank()}. The player's pre-match
 * scoreboard is saved once and restored on {@link #delete()}.</p>
 */
public class Sidebar {

    private final Game game;
    private final TWPlayer twPlayer;
    private final Scoreboard originalScoreboard;
    private Scoreboard scoreboard;
    private Objective objective;
    /** Active logical row key -> last state applied to the scoreboard. */
    private final Map<String, RowView> activeRows = new HashMap<>();
    private int lastCoin;
    private int lastIncome;
    private int lastNextIncome;
    private int lastTimer;

    public Sidebar(Game game, TWPlayer twPlayer) {
        this.game = game;
        this.twPlayer = twPlayer;
        this.originalScoreboard = twPlayer.getPlayer().getScoreboard();
        this.lastCoin = twPlayer.getCoin();
        this.lastIncome = twPlayer.getIncome();
        // Match TWPlayer.updateSidebar: next income is the income timer, timer is game timer.
        // gameStart does not call updateSidebar right after constructing Sidebar.
        this.lastNextIncome = game.getIncomeTimer();
        this.lastTimer = game.getGameTimer();
        showSidebar();
    }

    public void showSidebar() {
        Player player = twPlayer.getPlayer();
        ScoreboardManagerHolder holder = new ScoreboardManagerHolder();
        Scoreboard newScoreboard = holder.newScoreboard();
        // Carry ArcadeCore's rank teams onto TowerWars' private board so rank
        // prefixes/colours decorate overhead name tags and Tab entries immediately.
        if (Bukkit.getScoreboardManager() != null) {
            PlayerNameTags.copyRankTeams(Bukkit.getScoreboardManager().getMainScoreboard(), newScoreboard);
        }

        Objective newObjective = newScoreboard.registerNewObjective(
                "tw_sb_" + player.getUniqueId().toString().substring(0, 8),
                Criteria.DUMMY,
                Lang.c(player, "sidebar.title"));
        newObjective.numberFormat(NumberFormat.blank());
        newObjective.setDisplaySlot(DisplaySlot.SIDEBAR);

        this.scoreboard = newScoreboard;
        this.objective = newObjective;
        activeRows.clear();

        List<Track> trackList = game.getTrackList();
        int laneCount = trackList == null ? 0 : trackList.size();
        syncRows(laneCount, lastCoin, lastIncome, lastNextIncome, lastTimer);

        player.setScoreboard(newScoreboard);
    }

    /**
     * Reconciles the scoreboard to the current economy, timer, and lane list.
     *
     * <p>{@code tracksChanged} is only a hint and is intentionally not used to
     * skip other sections: callers pass {@code true} for life changes and
     * round resets (where gold/income/timer may also have changed) and pass
     * {@code false} on periodic refreshes even right after lane eliminations.
     * Synchronizing every row from live values with per-row diffing handles
     * both paths and emits no packets for rows whose score and text are
     * unchanged.</p>
     */
    public void updateSidebar(int coin, int income, int nextIncome, int timer, boolean tracksChanged) {
        if (scoreboard == null || objective == null) return;
        lastCoin = coin;
        lastIncome = income;
        lastNextIncome = nextIncome;
        lastTimer = timer;
        List<Track> trackList = game.getTrackList();
        int laneCount = trackList == null ? 0 : trackList.size();
        syncRows(laneCount, coin, income, nextIncome, timer);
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
        this.objective = null;
        activeRows.clear();
    }

    /**
     * Applies the desired layout to the objective: removes stale rows first
     * (sends {@code ClientboundResetScorePacket}), then adds new rows and updates
     * only scores or custom names that actually changed.
     */
    private void syncRows(int laneCount, int coin, int income, int nextIncome, int timer) {
        List<SidebarLayoutRules.Row> rows = SidebarLayoutRules.layout(laneCount);
        List<Track> trackList = game.getTrackList();

        Set<String> desiredKeys = new HashSet<>(rows.size() * 2);
        for (SidebarLayoutRules.Row row : rows) {
            desiredKeys.add(row.key());
        }
        Iterator<Map.Entry<String, RowView>> iterator = activeRows.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, RowView> active = iterator.next();
            if (!desiredKeys.contains(active.getKey())) {
                objective.getScore(active.getValue().entry).resetScore();
                iterator.remove();
            }
        }

        for (SidebarLayoutRules.Row row : rows) {
            Component rendered = rowText(row, trackList, coin, income, nextIncome, timer);
            // customName must stay non-null so the backing entry string never renders.
            Component text = rendered != null ? rendered : Component.empty();
            RowView current = activeRows.get(row.key());
            if (current == null) {
                String entry = SidebarLayoutRules.entryFor(row.key());
                Score score = objective.getScore(entry);
                score.setScore(row.score());
                score.numberFormat(NumberFormat.blank());
                score.customName(text);
                activeRows.put(row.key(), new RowView(entry, row.score(), text));
                continue;
            }
            if (current.score != row.score() || !text.equals(current.text)) {
                Score score = objective.getScore(current.entry);
                if (current.score != row.score()) {
                    score.setScore(row.score());
                    current.score = row.score();
                }
                if (!text.equals(current.text)) {
                    score.customName(text);
                    current.text = text;
                }
            }
        }
    }

    private Component rowText(SidebarLayoutRules.Row row, List<Track> trackList,
                              int coin, int income, int nextIncome, int timer) {
        switch (row.kind()) {
            case TIMER:
                return timerBuilder(timer);
            case SPACER:
                return Component.empty();
            case LANE:
                int index = row.laneIndex();
                if (trackList != null && index >= 0 && index < trackList.size()
                        && trackList.get(index) != null) {
                    return trackBuilder(trackList.get(index));
                }
                return Component.empty();
            case GOLD:
                return goldBuilder(coin);
            case INCOME:
                return incomeBuilder(income);
            case NEXT_INCOME:
                return nextIncomeBuilder(nextIncome);
            default:
                return Component.empty();
        }
    }

    /** Cached state of one row currently registered on our objective. */
    private static final class RowView {
        final String entry;
        int score;
        Component text;

        RowView(String entry, int score, Component text) {
            this.entry = entry;
            this.score = score;
            this.text = text;
        }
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
        Component members = memberNameTags(player, track);
        if (members != null) {
            line = line.append(Lang.c(player, "sidebar.track_members", members));
        } else if (track.getMembers().isEmpty()) {
            // A companion lane has no player name: show its configured bot name
            // so the sidebar still tells the viewer who is on that lane.
            Component botName = Component.text(companionNameFor(track), NamedTextColor.GRAY);
            line = line.append(Lang.c(player, "sidebar.track_members", botName));
        }
        if (twPlayer.getTrack() != null && track.getUUID().equals(twPlayer.getTrack().getUUID())) {
            line = line.append(Lang.c(player, "sidebar.you"));
        }
        return line;
    }

    /** Configured display name of the companion lane, falling back to a generic label. */
    private static String companionNameFor(Track track) {
        io.github.pako25.towerWars.companion.CompanionManager manager =
                track.getGame() == null ? null : track.getGame().getCompanions();
        if (manager != null) {
            io.github.pako25.towerWars.companion.CompanionLane lane = manager.get(track.getTrackIndex());
            if (lane != null) return lane.getName();
        }
        return "Bot";
    }

    /**
     * Rank-colored name tags of this lane's members for the right-hand sidebar.
     * Rank prefix/colour come from ArcadeCore's mirrored rank team; unranked
     * players keep their plain white name.
     */
    private static Component memberNameTags(Player viewer, Track track) {
        List<TWPlayer> members = track.getMembers();
        if (members == null || members.isEmpty()) return null;
        Component result = Component.empty();
        boolean first = true;
        for (TWPlayer member : members) {
            if (member == null || member.getPlayer() == null) continue;
            String memberName = member.getPlayer().getName();
            if (memberName == null || memberName.isEmpty()) continue;
            if (!first) result = result.append(Component.text(", ", NamedTextColor.GRAY));
            result = result.append(PlayerNameTags.nameTag(viewer.getScoreboard(), memberName));
            first = false;
        }
        return first ? null : result;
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
