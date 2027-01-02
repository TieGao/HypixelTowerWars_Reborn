package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.infrastructure.config.ConfigFieldSpec.EffectPolicy;
import io.github.pako25.towerWars.util.SettingGuards;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Ready-made schemas derived from the bundled jar YAML files.
 *
 * <p>Each key's type and default come from {@code src/main/resources}, numeric
 * ranges are enforced through {@link SettingGuards}, and every key carries an
 * {@link EffectPolicy} so reload commands can report when changes apply.</p>
 */
public final class ConfigSchemas {

    public static final int SUPPORTED_VERSION = 1;

    private static final Set<String> LIVE_NOW = Set.of(
            "language.default", "language.auto_detect",
            "teams.enabled", "teams.default_mode",
            "summon.auto_summon_enabled", "summon.auto_summon_interval_seconds",
            "summon.auto_summon_disable_on_evolution",
            "economy.sell_full_price_enabled",
            "map_events.enabled",
            "queue.force_start_requires_min_players");

    private static final Set<String> NEXT_ACTION = Set.of(
            "economy.sell_refund_ratio", "economy.sell_full_price_window_seconds",
            "economy.sell_full_price_uses_per_game", "stock.cap",
            "stock.refill_per_second", "stock.refill_speedup_every_seconds",
            "stock.refill_elimination_bonus", "stock.refill_max_per_tick",
            "game.summon_protection_seconds", "game.max_towers_per_lane");

    private static final Set<String> NEXT_QUEUE = Set.of(
            "queue.min_players", "queue.countdown_seconds",
            "teams.team_size", "teams.min_players");

    private ConfigSchemas() {
    }

    /** Schema for {@code settings.yml} derived from the bundled resource. */
    public static ConfigSchema settings() {
        return settings(readResource("settings.yml"));
    }

    /** Schema for {@code settings.yml} derived from explicit bundled YAML text. */
    public static ConfigSchema settings(String bundledYaml) {
        Map<String, Object> defaults = YamlIO.parseFlat(bundledYaml);
        ConfigSchema.Builder builder = ConfigSchema.builder("settings.yml", SUPPORTED_VERSION)
                .extraValidator(SettingGuards::violation)
                .invariant("game.max_game_seconds >= game.income_period_seconds",
                        flat -> {
                            Object max = flat.get("game.max_game_seconds");
                            Object period = flat.get("game.income_period_seconds");
                            if (!(max instanceof Number maxNumber) || !(period instanceof Number periodNumber)) {
                                return true;
                            }
                            return maxNumber.doubleValue() >= periodNumber.doubleValue();
                        },
                        "game.max_game_seconds must be >= game.income_period_seconds");
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            String path = entry.getKey();
            if (ConfigSchema.isReservedKey(path)) continue;
            EffectPolicy policy = policyOf(path);
            ConfigFieldSpec spec;
            if ("teams.default_mode".equals(path)) {
                spec = ConfigFieldSpec.ofEnum(path, String.valueOf(entry.getValue()),
                        Set.of("solo", "team"), policy);
            } else if ("ruleset".equals(path)) {
                spec = ConfigFieldSpec.ofEnum(path, String.valueOf(entry.getValue()),
                        Set.of("v0_3", "v0_4", "custom"), policy);
            } else if ("language.default".equals(path)) {
                spec = ConfigFieldSpec.builder(path, ConfigFieldSpec.FieldType.STRING, policy)
                        .defaultValue(entry.getValue())
                        .extraCheck(value -> !(value instanceof String text) || text.isBlank()
                                ? "locale tag must not be blank" : null)
                        .build();
            } else {
                spec = ConfigFieldSpec.fromDefault(path, entry.getValue(), policy);
            }
            builder.add(spec);
        }
        return builder.build();
    }

    /** A minimal schema derived from any bundled YAML (type/default inference only). */
    public static ConfigSchema fromBundledYaml(String fileName, int supportedVersion, String bundledYaml) {
        ConfigSchema.Builder builder = ConfigSchema.builder(fileName, supportedVersion);
        for (Map.Entry<String, Object> entry : YamlIO.parseFlat(bundledYaml).entrySet()) {
            if (!ConfigSchema.isReservedKey(entry.getKey())) {
                builder.add(ConfigFieldSpec.fromDefault(entry.getKey(), entry.getValue(),
                        EffectPolicy.RESTART_REQUIRED));
            }
        }
        return builder.build();
    }

    private static EffectPolicy policyOf(String path) {
        if (LIVE_NOW.contains(path)) return EffectPolicy.LIVE_NOW;
        if (NEXT_ACTION.contains(path)) return EffectPolicy.NEXT_ACTION;
        if (NEXT_QUEUE.contains(path)) return EffectPolicy.NEXT_GAME;
        if (path.startsWith("language.") || path.startsWith("summon.")) return EffectPolicy.LIVE_NOW;
        if (path.startsWith("map_events.")) return EffectPolicy.NEXT_GAME;
        if (path.startsWith("companion.")) return EffectPolicy.NEXT_GAME;
        if (path.startsWith("game.") || path.startsWith("power_creep.")
                || path.startsWith("rewards.") || path.startsWith("teams.")) {
            return EffectPolicy.NEXT_GAME;
        }
        return EffectPolicy.NEXT_ACTION;
    }

    private static String readResource(String name) {
        ClassLoader loader = ConfigSchemas.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(name)) {
            if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // fall through to the resources directory system property
        }
        String dir = System.getProperty("towerwars.resourcesDir");
        if (dir != null) {
            try {
                return Files.readString(Path.of(dir).resolve(name), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                // fall through
            }
        }
        throw new IllegalStateException("bundled resource not found: " + name);
    }
}
