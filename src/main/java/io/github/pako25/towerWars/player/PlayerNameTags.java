package io.github.pako25.towerWars.player;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Reads the rank prefix/colour that ArcadeCore mirrors onto scoreboard teams
 * (team names {@code acrp*} / {@code acr_*}) and formats player name tags with
 * it. TowerWars only reads the mirrored rank teams; Core remains the source of
 * truth for every rank profile and keeps refreshing the teams.
 */
public final class PlayerNameTags {

    private PlayerNameTags() {
    }

    private static boolean isRankTeam(Team team) {
        if (team == null) return false;
        String name = team.getName();
        return name != null && (name.startsWith("acrp") || name.startsWith("acr_"));
    }

    private static Team rankTeamOn(Scoreboard board, String playerName) {
        if (board == null || playerName == null) return null;
        Team team = board.getEntryTeam(playerName);
        return isRankTeam(team) ? team : null;
    }

    /** Rank team visible to a viewer: the viewer's current board first, then the main board. */
    public static Team rankTeam(Scoreboard viewerBoard, String playerName) {
        Team team = rankTeamOn(viewerBoard, playerName);
        if (team != null) return team;
        if (Bukkit.getScoreboardManager() == null) return null;
        return rankTeamOn(Bukkit.getScoreboardManager().getMainScoreboard(), playerName);
    }

    /**
     * Core-style NameTag ({@code [Rank] Name}, rank prefix and name colour).
     * Players without a rank team keep a plain white name.
     */
    public static Component nameTag(Scoreboard viewerBoard, String playerName) {
        String safeName = playerName == null ? "" : playerName;
        Team team = rankTeam(viewerBoard, safeName);
        if (team == null) return Component.text(safeName, NamedTextColor.WHITE);
        Component prefix = team.prefix() == null ? Component.empty() : team.prefix();
        NamedTextColor color = team.hasColor() && team.color() instanceof NamedTextColor named
                ? named : NamedTextColor.WHITE;
        return prefix.append(Component.text(safeName, color));
    }

    /** Applies the rank NameTag to one online player's Tab list entry. */
    public static void applyTabName(Player player) {
        if (player == null || !player.isOnline()) return;
        Component desired = nameTag(player.getScoreboard(), player.getName());
        if (!desired.equals(player.playerListName())) {
            player.playerListName(desired);
        }
    }

    /**
     * Copies Core's rank teams from the source board (normally the main board)
     * onto a freshly created per-player board so overhead name tags and Tab
     * entries carry the rank prefix/colour immediately instead of waiting for
     * Core's next periodic sync.
     */
    public static void copyRankTeams(Scoreboard from, Scoreboard to) {
        if (from == null || to == null) return;
        for (Team source : from.getTeams()) {
            if (!isRankTeam(source)) continue;
            Team target = to.getTeam(source.getName());
            if (target == null) target = to.registerNewTeam(source.getName());
            Component prefix = source.prefix();
            if (prefix != null) target.prefix(prefix);
            if (source.hasColor() && source.color() instanceof NamedTextColor namedColor) {
                target.color(namedColor);
            }
            Component suffix = source.suffix();
            if (suffix != null) target.suffix(suffix);
            target.setOption(Team.Option.NAME_TAG_VISIBILITY, source.getOption(Team.Option.NAME_TAG_VISIBILITY));
            for (String entry : source.getEntries()) {
                if (!target.hasEntry(entry)) target.addEntry(entry);
            }
        }
    }
}
