package io.github.pako25.towerWars.team;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure rules for the solo/team queues: lane capacity, startability, force-start
 * and in-order pairing. No Bukkit types, so everything here is unit tested.
 *
 * <p>Model: a game has one {@code Track} per lane; a track holds a list of
 * {@code TWPlayer} members. Solo mode is simply a team of size 1, so both modes
 * go through the same code path.</p>
 *
 * <p>TODO: team members are paired purely in queue order (players 1+2, 3+4,
 * ...). Party invites / free team selection are not implemented.</p>
 */
public final class TeamRules {

    /** Original team size (6 teams x 2 players). Configured values below this are ignored. */
    public static final int MIN_TEAM_SIZE = 2;

    private TeamRules() {
    }

    /**
     * Validates {@code teams.team_size}. The original mode is 2 players per
     * team; a non-positive/1 value is treated as 2 so the mode never silently
     * degrades into solo tracks with team sharing.
     */
    public static int effectiveTeamSize(int configured) {
        return configured < MIN_TEAM_SIZE ? MIN_TEAM_SIZE : configured;
    }

    /** Effective number of players per lane: 1 in solo, the validated team size in team mode. */
    public static int teamSize(TeamMode mode, int configuredTeamSize) {
        return mode == TeamMode.TEAM ? effectiveTeamSize(configuredTeamSize) : 1;
    }

    /** {@code lanes * teamSize}: 6 in solo (6 lanes), 12 in team mode (6 x 2). */
    public static int maxPlayers(int lanes, TeamMode mode, int configuredTeamSize) {
        return Math.max(0, lanes) * teamSize(mode, configuredTeamSize);
    }

    /** Solo uses {@code queue.min_players}; team uses {@code teams.min_players}. */
    public static int minPlayers(TeamMode mode, int queueMinPlayers, int teamsMinPlayers) {
        int raw = mode == TeamMode.TEAM ? teamsMinPlayers : queueMinPlayers;
        return Math.max(1, raw);
    }

    /**
     * A solo queue is startable with {@code >= minPlayers} players. A team
     * queue additionally needs at least one full team and an exact multiple of
     * the team size (players are paired in join order, so an odd player has no
     * lane to play on).
     */
    public static boolean isStartable(int playerCount, TeamMode mode, int configuredTeamSize, int minPlayers) {
        if (playerCount < minPlayers) return false;
        if (mode == TeamMode.SOLO) return true;
        int size = effectiveTeamSize(configuredTeamSize);
        return playerCount >= size && playerCount % size == 0;
    }

    /** A queue is full once it reaches {@code lanes * teamSize}. */
    public static boolean isFull(int playerCount, int lanes, TeamMode mode, int configuredTeamSize) {
        return playerCount >= maxPlayers(lanes, mode, configuredTeamSize);
    }

    /**
     * {@code /towerwars forcestart}:
     * <ul>
     *   <li>solo: any non-empty queue, or {@code >= minPlayers} when
     *       {@code force_start_requires_min_players} is true;</li>
     *   <li>team: an even number of players forming at least one full team
     *       ({@code >= teamSize}); if {@code requiresMinPlayers} is true the
     *       configured team minimum must also be met.</li>
     * </ul>
     */
    public static boolean canForceStart(int playerCount, TeamMode mode, int configuredTeamSize,
                                        int minPlayers, boolean requiresMinPlayers) {
        if (mode == TeamMode.SOLO) {
            return playerCount >= 1 && (!requiresMinPlayers || playerCount >= minPlayers);
        }
        int size = effectiveTeamSize(configuredTeamSize);
        if (playerCount < size || playerCount % size != 0) return false;
        return !requiresMinPlayers || playerCount >= minPlayers;
    }

    /**
     * Splits players into teams in queue order: players 1+2 form team/lane 0,
     * 3+4 form team/lane 1, and so on. Solo mode returns one singleton group
     * per player.
     *
     * @throws IllegalArgumentException when a team queue has a player count
     *         that is not a multiple of the team size
     */
    public static <T> List<List<T>> partition(List<T> players, TeamMode mode, int configuredTeamSize) {
        List<List<T>> teams = new ArrayList<>();
        if (players == null || players.isEmpty()) return teams;
        if (mode == TeamMode.SOLO) {
            for (T player : players) {
                List<T> single = new ArrayList<>(1);
                single.add(player);
                teams.add(single);
            }
            return teams;
        }
        int size = effectiveTeamSize(configuredTeamSize);
        if (players.size() % size != 0) {
            throw new IllegalArgumentException("Team mode needs a multiple of " + size
                    + " players to pair up, got " + players.size());
        }
        for (int i = 0; i < players.size(); i += size) {
            teams.add(new ArrayList<>(players.subList(i, i + size)));
        }
        return teams;
    }

    /** Shared team starting gold: solo keeps the old value, team uses {@code teams.starting_gold}. */
    public static int startingGold(TeamMode mode, int soloGold, int teamGold) {
        return mode == TeamMode.TEAM ? teamGold : soloGold;
    }

    /** Shared team starting income: solo keeps the old value, team uses {@code teams.starting_income}. */
    public static int startingIncome(TeamMode mode, int soloIncome, int teamIncome) {
        return mode == TeamMode.TEAM ? teamIncome : soloIncome;
    }

    /** Personal starting monster stock: solo keeps the old value, team uses {@code teams.starting_stock}. */
    public static int startingStock(TeamMode mode, int soloStock, int teamStock) {
        return mode == TeamMode.TEAM ? teamStock : soloStock;
    }
}
