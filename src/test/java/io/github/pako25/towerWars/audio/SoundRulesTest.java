package io.github.pako25.towerWars.audio;

import io.github.pako25.towerWars.tower.TowerType;
import io.github.pako25.towerWars.tower.TowerSoundCue;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure tests for the reconstructed sound catalogue. No Bukkit type is loaded:
 * SoundCue/SoundLayer/SoundLimiter deliberately live outside the server API.
 */
class SoundRulesTest {

    // ------------------------------------------------------------ catalogue integrity

    @Test
    void everyCueHasAUniqueStableIdAndAtLeastOneDefaultLayer() {
        Set<String> ids = new HashSet<>();
        for (SoundCue cue : SoundCue.values()) {
            assertTrue(ids.add(cue.id()), "duplicate cue id: " + cue.id());
            assertTrue(cue.id().matches("^[a-z0-9_]+$"), "cue id must be a YAML-friendly key: " + cue.id());
            assertFalse(cue.defaultLayers().isEmpty(), "cue has no defaults: " + cue.id());
        }
    }

    @Test
    void everyDefaultLayerUsesAValidNamespacedKeyAndAudibleValues() {
        for (SoundCue cue : SoundCue.values()) {
            for (SoundLayer layer : cue.defaultLayers()) {
                assertFalse(layer.isSilent(), "silent default layer in " + cue.id());
                assertTrue(layer.sound().matches("^[a-z0-9_.]+$"),
                        "not a normalized vanilla key in " + cue.id() + ": " + layer.sound());
                assertFalse(layer.sound().startsWith("minecraft:"), "namespace should be stripped");
                assertTrue(layer.volume() > 0.0F && layer.volume() <= SoundLayer.MAX_VOLUME,
                        "volume out of range in " + cue.id());
                assertTrue(layer.pitch() >= SoundLayer.MIN_PITCH && layer.pitch() <= SoundLayer.MAX_PITCH,
                        "pitch out of range in " + cue.id());
            }
        }
    }

    @Test
    void defaultLayersAreImmutable() {
        List<SoundLayer> layers = SoundCue.TOWER_UPGRADE.defaultLayers();
        assertThrows(UnsupportedOperationException.class,
                () -> layers.add(SoundLayer.of("block.stone.place", 1.0, 1.0)));
    }

    // ------------------------------------------------------------ tower attack mapping

    @Test
    void everyAttackingTowerTypeGetsItsOwnAttackCue() {
        Map<SoundCue, TowerType> seen = new EnumMap<>(SoundCue.class);
        int attacking = 0;
        for (TowerType type : TowerType.values()) {
            SoundCue cue = TowerSoundCue.attackCueFor(type);
            if (type == TowerType.VILLAGER) {
                assertNull(cue, "Villager is a support tower and must not have a shot cue");
                continue;
            }
            assertNotNull(cue, "missing attack cue for " + type);
            assertTrue(cue.id().startsWith("tower_attack_"), "unexpected attack cue id: " + cue.id());
            assertNull(seen.put(cue, type), "attack cue reused by two tower types: " + cue.id());
            attacking++;
        }
        assertEquals(TowerType.values().length - 1, attacking);
        assertEquals(TowerType.values().length - 1, seen.size());
        assertNull(TowerSoundCue.attackCueFor(null));
    }

    // ------------------------------------------------------------ key normalization

    @Test
    void normalizeKeyAcceptsModernAndLegacySpellings() {
        assertEquals("block.stone.place", SoundLayer.normalizeKey("block.stone.place"));
        assertEquals("block.stone.place", SoundLayer.normalizeKey("  BLOCK.STONE.PLACE  "));
        assertEquals("block.stone.place", SoundLayer.normalizeKey("minecraft:block.stone.place"));
        assertEquals("BLOCK_STONE_PLACE", SoundLayer.normalizeKey("BLOCK_STONE_PLACE"));
        assertEquals("BLOCK_STONE_PLACE", SoundLayer.normalizeKey(" minecraft:BLOCK_STONE_PLACE "));
        assertEquals("BLOCK_STONE_PLACE", SoundLayer.normalizeKey("block_stone_place"));
    }

    @Test
    void normalizeKeyKeepsUnderscoresInLegitimateDottedSoundKeys() {
        assertEquals("entity.player.hurt_freeze", SoundLayer.normalizeKey("entity.player.hurt_freeze"));
        assertEquals("BLOCK_NOTE_BLOCK_HAT", SoundLayer.normalizeKey("BLOCK_NOTE_BLOCK_HAT"));
        assertEquals("block.note_block.hat", SoundLayer.normalizeKey("minecraft:block.note_block.hat"));
        assertEquals("UI_TOAST_CHALLENGE_COMPLETE", SoundLayer.normalizeKey("UI_TOAST_CHALLENGE_COMPLETE"));
    }

    @Test
    void normalizeKeyTurnsBlankAndNoneTokensIntoMutedEmptyKey() {
        assertEquals("", SoundLayer.normalizeKey(null));
        assertEquals("", SoundLayer.normalizeKey(""));
        assertEquals("", SoundLayer.normalizeKey("   "));
        assertEquals("", SoundLayer.normalizeKey("none"));
        assertEquals("", SoundLayer.normalizeKey("NONE"));
        assertEquals("", SoundLayer.normalizeKey("off"));
        assertEquals("", SoundLayer.normalizeKey("-"));
    }

    // ------------------------------------------------------------ clamping

    @Test
    void volumeIsClampedAndBadValuesAreTreatedAsMuted() {
        assertEquals(0.0F, SoundLayer.clampVolume(-5.0));
        assertEquals(0.0F, SoundLayer.clampVolume(Double.NaN));
        assertEquals(0.0F, SoundLayer.clampVolume(0.0));
        assertEquals(0.25F, SoundLayer.clampVolume(0.25), 0.0001F);
        assertEquals(SoundLayer.MAX_VOLUME, SoundLayer.clampVolume(2.0));
        assertEquals(SoundLayer.MAX_VOLUME, SoundLayer.clampVolume(99.0));
        assertEquals(SoundLayer.MAX_VOLUME, SoundLayer.clampVolume(Double.POSITIVE_INFINITY));
    }

    @Test
    void pitchIsClampedAndNanFallsBackToOne() {
        assertEquals(SoundLayer.MIN_PITCH, SoundLayer.clampPitch(-1.0));
        assertEquals(SoundLayer.MIN_PITCH, SoundLayer.clampPitch(0.0));
        assertEquals(SoundLayer.MIN_PITCH, SoundLayer.clampPitch(Double.NEGATIVE_INFINITY));
        assertEquals(1.0F, SoundLayer.clampPitch(Double.NaN));
        assertEquals(1.25F, SoundLayer.clampPitch(1.25), 0.0001F);
        assertEquals(SoundLayer.MAX_PITCH, SoundLayer.clampPitch(2.0));
        assertEquals(SoundLayer.MAX_PITCH, SoundLayer.clampPitch(50.0));
    }

    @Test
    void recordConstructorNormalizesAndClamps() {
        SoundLayer layer = new SoundLayer("BLOCK_STONE_PLACE", 5.0F, -3.0F);
        assertEquals("BLOCK_STONE_PLACE", layer.sound());
        assertEquals(SoundLayer.MAX_VOLUME, layer.volume());
        assertEquals(SoundLayer.MIN_PITCH, layer.pitch());
    }

    @Test
    void layerIsSilentWhenSoundIsEmptyOrVolumeIsZero() {
        assertTrue(new SoundLayer("", 1.0F, 1.0F).isSilent());
        assertTrue(new SoundLayer("none", 1.0F, 1.0F).isSilent());
        assertTrue(new SoundLayer("block.stone.place", 0.0F, 1.0F).isSilent());
        assertFalse(new SoundLayer("block.stone.place", 0.01F, 1.0F).isSilent());
    }

    // ------------------------------------------------------------ reconstructed defaults

    @Test
    void reportedPlacementSummonAndLifeLossCuesHaveTheirReconstructedDefaults() {
        assertEquals(List.of(SoundLayer.of("block.stone.place", 1.0, 0.9)),
                SoundCue.TOWER_PLACE.defaultLayers());
        assertEquals(List.of(SoundLayer.of("ui.button.click", 0.6, 1.4)),
                SoundCue.SUMMON_SENT.defaultLayers());
        assertEquals(List.of(
                        SoundLayer.of("entity.player.hurt", 1.0, 0.8),
                        SoundLayer.of("block.anvil.land", 0.4, 0.6)),
                SoundCue.LIFE_LOST.defaultLayers());
    }

    // ------------------------------------------------------------ limiter

    @Test
    void limiterAllowsUpToTheLimitInsideOneTick() {
        SoundLimiter limiter = new SoundLimiter();
        assertTrue(limiter.tryAcquire(42L, 3));
        assertTrue(limiter.tryAcquire(42L, 3));
        assertTrue(limiter.tryAcquire(42L, 3));
        assertFalse(limiter.tryAcquire(42L, 3), "fourth sound in the same tick must be denied");
        assertEquals(3, limiter.usedInCurrentWindow());
    }

    @Test
    void limiterResetsOnTheNextTickOrWhenACounterGoesBackwards() {
        SoundLimiter limiter = new SoundLimiter();
        assertTrue(limiter.tryAcquire(10L, 1));
        assertFalse(limiter.tryAcquire(10L, 1));
        assertTrue(limiter.tryAcquire(11L, 1), "next tick starts a new window");
        assertFalse(limiter.tryAcquire(11L, 1));
        assertTrue(limiter.tryAcquire(1L, 1), "a new game whose counter restarts must start fresh");
        assertEquals(1, limiter.usedInCurrentWindow());
    }

    @Test
    void nonPositiveLimitNeverAllowsASoundAndConsumesNoTokens() {
        SoundLimiter limiter = new SoundLimiter();
        assertFalse(limiter.tryAcquire(1L, 0));
        assertFalse(limiter.tryAcquire(1L, -5));
        assertEquals(0, limiter.usedInCurrentWindow());
        assertTrue(limiter.tryAcquire(1L, 1), "a later valid limit still works");
    }

    @Test
    void resetForgetsTheCurrentWindow() {
        SoundLimiter limiter = new SoundLimiter();
        assertTrue(limiter.tryAcquire(7L, 1));
        assertFalse(limiter.tryAcquire(7L, 1));
        limiter.reset();
        assertEquals(0, limiter.usedInCurrentWindow());
        assertTrue(limiter.tryAcquire(7L, 1));
    }
}
