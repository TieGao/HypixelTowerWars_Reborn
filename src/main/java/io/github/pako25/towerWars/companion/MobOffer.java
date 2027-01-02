package io.github.pako25.towerWars.companion;

import io.github.pako25.towerWars.arena.MobType;

/**
 * One monster the companion market can sell right now.
 *
 * @param type          monster actually summoned (may be the evolved form)
 * @param cost          gold price at the lane's current income
 * @param income        income the summon awards
 * @param infiniteStock true for Death Rider, which never consumes stock
 * @param baseType      base (shop) monster this form belongs to; identical to
 *                      {@code type} for basic monsters and used to match the
 *                      auto-summon selection like a player's
 */
public record MobOffer(MobType type, int cost, int income, boolean infiniteStock, MobType baseType) {

    public MobOffer {
        if (type == null) throw new IllegalArgumentException("type is required");
        if (baseType == null) baseType = type;
        if (cost < 0) cost = 0;
        if (income < 0) income = 0;
    }

    /** Convenience constructor for basic offers whose base type is themselves. */
    public MobOffer(MobType type, int cost, int income, boolean infiniteStock) {
        this(type, cost, income, infiniteStock, type);
    }
}
