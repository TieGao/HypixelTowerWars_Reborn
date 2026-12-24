package io.github.pako25.towerWars.application.status;

import io.github.pako25.towerWars.domain.status.DamageRedirectPolicy;
import io.github.pako25.towerWars.domain.status.DamageRedirectPolicy.RedirectCandidate;
import io.github.pako25.towerWars.domain.status.StatusEffectContainer;
import io.github.pako25.towerWars.domain.status.StatusEffectContainer.AddResult;
import io.github.pako25.towerWars.domain.status.StatusEffectInstance;
import io.github.pako25.towerWars.domain.status.StatusEffectRegistry;
import io.github.pako25.towerWars.domain.status.StatusEffectType;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Instance-owned application service coordinating status containers, immunity and
 * Ghast shield redirection.
 *
 * <p>Registering ({@link #grantVillagerAuraImmunity(String)}) adds the
 * {@code DEBUFF} category immunity to a mob's container so future debuffs are
 * covered without touching per-effect checks.</p>
 */
public final class StatusEffectService {

    public enum ApplyResult {
        IMMUNE,
        REDIRECTED_TO_IMMUNE_SHIELD,
        APPLIED_TO_SHIELD,
        APPLIED_TO_TARGET,
        REJECTED_WEAKER
    }

    private final StatusEffectRegistry registry;
    private final Map<String, StatusEffectContainer> containers = new LinkedHashMap<>();

    public StatusEffectService() {
        this(StatusEffectRegistry.builtin());
    }

    public StatusEffectService(StatusEffectRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        this.registry = registry;
    }

    public StatusEffectRegistry registry() {
        return registry;
    }

    public StatusEffectContainer container(String mobId) {
        if (mobId == null || mobId.isBlank()) throw new IllegalArgumentException("mobId must not be blank");
        return containers.computeIfAbsent(mobId,
                ignored -> new StatusEffectContainer(registry, java.util.Set.of()));
    }

    public boolean hasContainer(String mobId) {
        return mobId != null && containers.containsKey(mobId);
    }

    public StatusEffectContainer remove(String mobId) {
        return mobId == null ? null : containers.remove(mobId);
    }

    public Map<String, StatusEffectContainer> containers() {
        return Map.copyOf(containers);
    }

    public void grantVillagerAuraImmunity(String mobId) {
        container(mobId).grantVillagerAuraImmunity();
    }

    /** Directly applies an effect to {@code targetId} without shield redirection. */
    public AddResult applyDirect(String targetId, StatusEffectType type,
                                 int amplifier, int durationTicks, String sourceId) {
        return container(targetId).add(type, amplifier, durationTicks, sourceId);
    }

    /**
     * Applies an effect to {@code targetId}, redirecting to the nearest alive Ghast
     * shield in {@code nearby} when one is present (the shield never shields itself).
     */
    public ApplyResult apply(String targetId, StatusEffectType type, int amplifier,
                             int durationTicks, String sourceId,
                             Collection<RedirectCandidate> nearby) {
        StatusEffectContainer target = container(targetId);
        if (target.isImmuneTo(type)) return ApplyResult.IMMUNE;

        Optional<RedirectCandidate> shield = DamageRedirectPolicy.findShield(targetId, nearby);
        if (shield.isPresent()) {
            RedirectCandidate candidate = shield.get();
            if (candidate.isImmuneTo(type)) return ApplyResult.REDIRECTED_TO_IMMUNE_SHIELD;
            AddResult result = container(candidate.id()).add(type, amplifier, durationTicks, sourceId);
            if (result == AddResult.IMMUNE) return ApplyResult.REDIRECTED_TO_IMMUNE_SHIELD;
            return result == AddResult.REJECTED_WEAKER
                    ? ApplyResult.REJECTED_WEAKER : ApplyResult.APPLIED_TO_SHIELD;
        }

        AddResult result = target.add(type, amplifier, durationTicks, sourceId);
        return switch (result) {
            case IMMUNE -> ApplyResult.IMMUNE;
            case REJECTED_WEAKER -> ApplyResult.REJECTED_WEAKER;
            default -> ApplyResult.APPLIED_TO_TARGET;
        };
    }

    public ApplyResult apply(String targetId, StatusEffectType type, int amplifier,
                             int durationTicks, String sourceId) {
        return apply(targetId, type, amplifier, durationTicks, sourceId, List.of());
    }

    /** Advances every known container by one tick; returns expired effects by mob id. */
    public Map<String, List<StatusEffectInstance>> tickAll() {
        Map<String, List<StatusEffectInstance>> expired = new LinkedHashMap<>();
        for (Map.Entry<String, StatusEffectContainer> entry : containers.entrySet()) {
            List<StatusEffectInstance> list = entry.getValue().tick();
            if (!list.isEmpty()) expired.put(entry.getKey(), list);
        }
        return expired;
    }

    public static boolean canHeal(String healerId, String targetId) {
        return DamageRedirectPolicy.canHeal(healerId, targetId);
    }
}
