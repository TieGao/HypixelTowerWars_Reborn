package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobData.MobState;
import io.github.pako25.towerWars.arena.MobData.MobStates;
import io.github.pako25.towerWars.arena.MobSummoner;
import io.github.pako25.towerWars.arena.MobType;
import io.github.pako25.towerWars.arena.TWMob;
import io.github.pako25.towerWars.arena.Track;
import io.github.pako25.towerWars.game.AutoSummonRules;
import io.github.pako25.towerWars.player.TWPlayer;
import io.github.pako25.towerWars.tower.Tower;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * One headless companion occupying a whole lane.
 *
 * <p>It owns no {@code Player}, never moves and never fights: it only spends its
 * lane's shared gold on towers and monsters. A companion is therefore a pure
 * economy actor, which is what "不要求能动" asks for while still giving the
 * player real opponents.</p>
 *
 * <p>All state lives here; the {@link CompanionManager} drives {@link #tick()}
 * once per game-second.</p>
 *
 * <p>Monster pacing mirrors the two player paths: manual clicks happen after a
 * random pause, and once the lane switches a monster to auto-summon it repeats
 * on the real {@code summon.auto_summon_interval_seconds} interval with the same
 * unlock / evolution / disable-on-evolution rules as {@code AutoSummonManager}.
 * </p>
 */
public final class CompanionLane implements MobSummoner {

    private final UUID id = UUID.randomUUID();
    private final String name;
    private final Track track;
    private final CompanionBrain brain;
    private final LiveCompanionMarket market;
    private final CompanionDifficulty difficulty;
    private final RandomGenerator random;
    private final int decisionIntervalSeconds;
    private int secondsUntilDecision;
    private int secondsUntilManualSummon;

    // Auto-summon state, keyed on the base (shop) type exactly like a player's.
    private MobType autoSummonBaseType;
    private boolean autoSummonStartedEvolved;
    private int autoSummonElapsedSeconds;

    CompanionLane(String name, Track track, CompanionDifficulty difficulty, RandomGenerator random) {
        this.name = name == null || name.isBlank() ? "Bot" : name;
        this.track = track;
        this.difficulty = difficulty == null ? CompanionDifficulty.NORMAL : difficulty;
        this.random = random == null ? RandomGenerator.getDefault() : random;
        this.brain = new CompanionBrain(this.difficulty, this.random);
        this.market = new LiveCompanionMarket(track.getMobStates());
        this.decisionIntervalSeconds = Math.max(1, this.difficulty.decisionIntervalSeconds());
        this.secondsUntilDecision = 1 + this.random.nextInt(decisionIntervalSeconds);
        this.secondsUntilManualSummon = this.difficulty.rollManualSummonDelay(this.random);
    }

    public String getName() {
        return name;
    }

    public Track getTrack() {
        return track;
    }

    /** Number of towers this companion currently owns. */
    public int towerCount() {
        return track.getTowers().size();
    }

    /** Seconds until this lane acts on towers again (diagnostics). */
    public int getSecondsUntilDecision() {
        return Math.max(0, secondsUntilDecision);
    }

    /** True while this lane has an auto-summon selection active. */
    public boolean isAutoSummoning() {
        return autoSummonBaseType != null;
    }

    /** Base monster type currently auto-summoned, or null. */
    public MobType getAutoSummonType() {
        return autoSummonBaseType;
    }

    /**
     * One game-second of companion behaviour: tower/upgrade decisions, the
     * auto-summon timer (exact configured interval) and, while not
     * auto-summoning, random manual summon opportunities.
     */
    public void tick() {
        if (track == null || !track.isAlive()) return;
        tickTowerDecision();
        tickAutoSummon();
        tickManualSummon();
    }

    private void tickTowerDecision() {
        if (secondsUntilDecision > 0) secondsUntilDecision--;
        if (secondsUntilDecision > 0) return;
        secondsUntilDecision = decisionIntervalSeconds;
        CompanionDecision decision = brain.decideTower(situation(), market);
        if (decision.tower() != null) applyTower(decision.tower());
    }

    private void tickManualSummon() {
        if (isAutoSummoning()) return;
        if (secondsUntilManualSummon > 0) secondsUntilManualSummon--;
        if (secondsUntilManualSummon > 0) return;
        secondsUntilManualSummon = difficulty.rollManualSummonDelay(random);
        CompanionDecision decision = brain.decideMob(situation(), market);
        if (decision.mob() == null) return;
        CompanionMobPlan plan = decision.mob();
        MobType baseType = market.baseTypeFor(plan.type());
        if (baseType != null && CompanionSettings.autoSummonEnabled()
                && difficulty.rollAutoSummon(random)) {
            if (enableAutoSummon(baseType)) return;
        }
        applyMob(plan);
    }

    // ------------------------------------------------------------------
    // Auto-summon (same rules as the player auto-summon manager)
    // ------------------------------------------------------------------

    private boolean enableAutoSummon(MobType baseType) {
        MobStates mobStates = track.getMobStates();
        MobState baseState = mobStates == null ? null : mobStates.getMobState(baseType);
        if (baseState == null || baseState.isAdvanced() || !baseState.isSummonable()) return false;
        if (!pastEarlyTowerFloor()) return false;
        int income = track.getTeamState().getIncome();
        if (income < baseState.getIncomeToUnlock()) return false;
        autoSummonBaseType = baseType;
        autoSummonStartedEvolved = AutoSummonRules.alreadyEvolvedAtEnable(
                income, baseState.getIncomeToPrestige());
        autoSummonElapsedSeconds = 0;
        secondsUntilManualSummon = difficulty.rollManualSummonDelay(random);
        return true;
    }

    private void clearAutoSummon() {
        autoSummonBaseType = null;
        autoSummonStartedEvolved = false;
        autoSummonElapsedSeconds = 0;
        secondsUntilManualSummon = difficulty.rollManualSummonDelay(random);
    }

    private void tickAutoSummon() {
        if (autoSummonBaseType == null) return;
        if (!CompanionSettings.autoSummonEnabled()) {
            clearAutoSummon();
            return;
        }
        if (autoSummonElapsedSeconds == 0) {
            maybeSwitchAutoSummonTarget();
            if (autoSummonBaseType == null) return;
        }
        MobStates mobStates = track.getMobStates();
        if (mobStates == null) {
            clearAutoSummon();
            return;
        }
        MobState baseState = mobStates.getMobState(autoSummonBaseType);
        if (baseState == null || baseState.isAdvanced() || !baseState.isSummonable()) {
            clearAutoSummon();
            return;
        }
        int income = track.getTeamState().getIncome();
        if (income < baseState.getIncomeToUnlock()) return;

        autoSummonElapsedSeconds++;
        int interval = CompanionSettings.autoSummonIntervalSeconds();
        if (autoSummonElapsedSeconds < interval) return;
        autoSummonElapsedSeconds = 0;

        MobType typeToSummon = baseState.getMobType();
        MobState stateToSummon = baseState;
        if (income > baseState.getIncomeToPrestige()) {
            MobType advancedType = baseState.getAdvancedForm();
            MobState advancedState = advancedType == null ? null : mobStates.getMobState(advancedType);
            if (AutoSummonRules.mustDisableOnEvolution(
                    CompanionSettings.autoSummonDisableOnEvolution(),
                    autoSummonStartedEvolved,
                    advancedState != null)) {
                // Original rule: auto mode switches off on evolution; the next
                // manual opportunity may switch it back on for the evolved form.
                clearAutoSummon();
                return;
            }
            if (advancedState != null && advancedState.isSummonable()) {
                typeToSummon = advancedType;
                stateToSummon = advancedState;
            }
        }
        int cost = stateToSummon.getCost(income);
        int gain = stateToSummon.getIncome(income);
        if (cost <= 0 || cost > mobBudgetNow()) return;
        track.summonMobForLane(typeToSummon, this, cost, gain);
    }

    /**
     * Auto-summon target is keyed on the base type, so without this a lane that
     * enabled Chicken early would keep that selection forever even after new
     * monsters unlock or a stronger evolved form becomes affordable. Whenever
     * the auto timer is due we ask the brain for its current best affordable
     * offer and switch to it when it is strictly stronger than the current
     * target (the same as a player right-clicking a different monster).
     */
    private void maybeSwitchAutoSummonTarget() {
        if (autoSummonBaseType == null) return;
        int income = track.getTeamState().getIncome();
        List<MobOffer> offers = market.mobOffers(income);
        MobOffer current = null;
        for (MobOffer offer : offers) {
            if (offer.baseType() == autoSummonBaseType) {
                current = offer;
                break;
            }
        }
        if (current == null) return;
        CompanionDecision decision = brain.decideMob(situation(), market);
        if (decision.mob() == null) return;
        MobType candidateBase = market.baseTypeFor(decision.mob().type());
        if (candidateBase == null || candidateBase == autoSummonBaseType) return;
        MobOffer candidate = null;
        for (MobOffer offer : offers) {
            if (offer.baseType() == candidateBase) {
                candidate = offer;
                break;
            }
        }
        if (candidate == null) return;
        if (!CompanionBrain.isStrongerOffer(candidate, current)) return;
        enableAutoSummon(candidateBase);
    }

    // ------------------------------------------------------------------
    // Situation / purchases
    // ------------------------------------------------------------------

    /** True once the lane has rushed enough towers for monster spending to start. */
    private boolean pastEarlyTowerFloor() {
        int target = Math.min(difficulty.targetTowers(),
                Math.min(difficulty.towerCap(), track.getMaxTowers()));
        int earlyFloor = Math.min(difficulty.earlyTowerFloor(), target);
        return track.getTowers().size() >= earlyFloor;
    }

    /** Monster budget including the tower-savings lock and early rush gate. */
    private int mobBudgetNow() {
        if (!pastEarlyTowerFloor()) return 0;
        CompanionSituation current = situation();
        int goal = brain.nextTowerGoalCost(current, market);
        return difficulty.mobBudget(track.getTeamState().getCoin(), goal);
    }

    private CompanionSituation situation() {
        LaneEconomyView view = new LaneEconomyView(
                track.getTeamState().getCoin(),
                track.getTeamState().getIncome(),
                track.getTeamState().getStock(),
                track.getTowers().size(),
                Math.min(track.getMaxTowers(), difficulty.towerCap()),
                track.isAlive(),
                track.getGame() != null && track.getGame().isSummonProtected(),
                track.getLives());
        List<CompanionTowerState> towers = new ArrayList<>();
        for (Tower tower : track.getTowers().values()) {
            if (tower == null || tower.getTowerType() == null) continue;
            towers.add(new CompanionTowerState(tower.getTowerType(),
                    tower.getLevel(), tower.getPrestige()));
        }
        Set<CompanionThreat> threats = EnumSet.noneOf(CompanionThreat.class);
        Set<TWMob> activeMobs = track.getActiveMobs();
        if (activeMobs != null) {
            synchronized (activeMobs) {
                for (TWMob mob : activeMobs) {
                    if (mob == null || !mob.isAlive() || mob.getMobType() == null) continue;
                    threats.addAll(CompanionThreat.of(mob.getMobType()));
                }
            }
        }
        return new CompanionSituation(view, towers, threats);
    }

    private void applyTower(CompanionTowerPlan plan) {
        if (plan == null) return;
        if (plan.isBaseTower()) {
            int range = market.towerRange(plan.type(), plan.level(), plan.prestige());
            Location spot = track.findTowerSpotForCompanion(range, 4);
            if (spot == null) return;
            track.placeTowerForLane(plan.type(), spot, plan.level(), plan.prestige());
            return;
        }
        // Upgrade (prestige == 0) or prestige specialization (prestige > 0):
        // find the matching standing tower, pay the plan cost and apply it.
        boolean prestige = plan.isPrestige();
        for (Tower tower : track.getTowers().values()) {
            if (tower == null || tower.getTowerType() != plan.type()) continue;
            if (tower.getPrestige() != 0) continue;
            if (tower.getLevel() != plan.level() - 1) continue;
            if (plan.cost() <= 0 || plan.cost() > track.getTeamState().getCoin()) return;
            if (!track.getTeamState().spend(plan.cost())) return;
            boolean applied = prestige ? tower.prestige(plan.prestige()) : tower.upgrade();
            if (!applied) track.getTeamState().addCoin(plan.cost());
            return;
        }
    }

    private void applyMob(CompanionMobPlan plan) {
        MobType type = plan.type();
        if (type == null) return;
        track.summonMobForLane(type, this, plan.cost(), plan.income());
    }

    // ------------------------------------------------------------------
    // MobSummoner
    // ------------------------------------------------------------------

    @Override
    public UUID summonerId() {
        return id;
    }

    @Override
    public String summonerName() {
        return name;
    }

    @Override
    public NamedTextColor summonerColor() {
        return track == null ? NamedTextColor.WHITE : track.getColor();
    }

    @Override
    public Track summonerTrack() {
        return track;
    }

    @Override
    public int summonerIncome() {
        return track == null ? 0 : track.getTeamState().getIncome();
    }

    @Override
    public MobStates summonerMobStates() {
        return track == null ? null : track.getMobStates();
    }

    @Override
    public TWPlayer asPlayer() {
        return null;
    }

    @Override
    public String toString() {
        return "CompanionLane{" + name + ", track=" + (track == null ? "-" : track.getTrackIndex()) + "}";
    }
}
