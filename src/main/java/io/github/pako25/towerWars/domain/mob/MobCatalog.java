package io.github.pako25.towerWars.domain.mob;

import io.github.pako25.towerWars.domain.status.StatusCategories;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Builds immutable {@link MobDefinition}s from flat, dotted {@code mobConfig.yml} data.
 *
 * <p>Flat keys look like {@code ZOMBIE.health}, {@code ZOMBIE.abilities.0.type},
 * {@code ZOMBIE.abilities.0.params.count}. Nested maps are also accepted and
 * flattened first. Every key, ability id, tag and immunity token is validated with
 * a location-prefixed message such as
 * {@code mob[ZOMBIE].abilities[2].type: unknown ability id 'explode'}.</p>
 */
public final class MobCatalog {

    private static final Set<String> SIMPLE_KEYS = Set.of(
            "name", "category", "cost", "health", "speed", "income", "entity_type",
            "shop_material", "evolution", "repay_time", "unsummonable",
            "lives", "custom_navigator");

    private static final Set<String> CUSTOM_NAVIGATOR_IDS = Set.of(
            "GHAST", "SQUID", "RABBIT", "CAVE_SPIDER", "BLACK_SPIDER", "SPIDER_JOCKEY");

    private MobCatalog() {
    }

    /** Parses and validates every mob entry in a flat (or nested) config. */
    public static MobRegistry fromFlatConfig(Map<String, Object> flat) {
        Map<String, Object> normalized = flat instanceof FlatMap ? flat : flatten(flat);
        MobRegistry registry = new MobRegistry();
        for (String id : discoveredIds(normalized)) {
            registry.register(definitionFor(id, normalized));
        }
        return registry;
    }

    /** All mob ids declared in the config, in declaration order. */
    public static Set<String> discoveredIds(Map<String, Object> flat) {
        Set<String> ids = new LinkedHashSet<>();
        for (String key : flat.keySet()) {
            int dot = key.indexOf('.');
            if (dot > 0) ids.add(key.substring(0, dot));
        }
        return ids;
    }

    /** Parses exactly one mob definition; throws {@link IllegalArgumentException} on bad data. */
    public static MobDefinition definitionFor(String id, Map<String, Object> flat) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("mob id must not be blank");
        }
        Map<String, Object> normalized = flat instanceof FlatMap ? flat : flatten(flat);
        Map<String, Object> simple = new LinkedHashMap<>();
        Map<String, Object> raw = new LinkedHashMap<>();
        String prefix = id + ".";
        for (Map.Entry<String, Object> entry : normalized.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(prefix)) continue;
            String local = key.substring(prefix.length());
            if (local.isEmpty()) continue;
            raw.put(local, entry.getValue());
            if (SIMPLE_KEYS.contains(local)) {
                simple.put(local, entry.getValue());
            } else if (isKnownGroup(local)) {
                // Parsed separately below.
            } else {
                throw new IllegalArgumentException(
                        "mob[" + id + "]." + local + ": unknown config key '" + local + "'");
            }
        }

        String entityType = requireString(simple, "entity_type", id);
        double health = requireDecimal(simple, "health", id);
        double speed = requireDecimal(simple, "speed", id);
        int lives = optionalInt(simple, "lives", 1, id);
        boolean customNavigator = optionalBoolean(simple, "custom_navigator",
                CUSTOM_NAVIGATOR_IDS.contains(id), id);
        String evolution = optionalString(simple, "evolution", "", id);

        List<String> explicitTags = parseTokens(raw, "tags", id, "tag", "unknown tag");
        List<String> immunities = parseTokens(raw, "immunities", id, "immunity", "unknown immunity");
        List<AbilitySpec> abilities = parseAbilities(raw, id);
        Map<String, Object> equipment = parseEquipment(raw, id);

        Set<String> tags = new LinkedHashSet<>();
        String category = optionalString(simple, "category", "", id);
        if (!category.isBlank()) {
            String canonical = MobTags.canonical(category);
            if (canonical == null) {
                throw new IllegalArgumentException(
                        "mob[" + id + "].category: unknown tag '" + category + "'");
            }
            tags.add(canonical);
        }
        if (customNavigator) tags.add(MobTags.CUSTOM_NAVIGATOR);
        tags.addAll(explicitTags);

        return new MobDefinition(id, entityType, health, speed, lives, evolution,
                customNavigator, tags, immunities, abilities, equipment);
    }

    /** Flattens nested maps into dotted keys; lists are kept intact. */
    public static Map<String, Object> flatten(Map<String, Object> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        flattenInto("", source, result);
        return new FlatMap(result);
    }

    private static void flattenInto(String prefix, Map<String, Object> source, Map<String, Object> out) {
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                Map<String, Object> converted = new LinkedHashMap<>();
                for (Map.Entry<?, ?> inner : nested.entrySet()) {
                    converted.put(String.valueOf(inner.getKey()), inner.getValue());
                }
                flattenInto(path, converted, out);
            } else {
                out.put(path, value);
            }
        }
    }

    /** Marker for already-flattened maps so repeated calls avoid re-flattening. */
    private static final class FlatMap extends LinkedHashMap<String, Object> {
        private FlatMap(Map<String, Object> source) {
            super(source);
        }
    }

    private static boolean isKnownGroup(String local) {
        return local.equals("tags") || local.startsWith("tags.")
                || local.equals("immunities") || local.startsWith("immunities.")
                || local.equals("abilities") || local.startsWith("abilities.")
                || local.equals("equipment") || local.startsWith("equipment.");
    }

    private static List<String> parseTokens(Map<String, Object> raw, String group, String id,
                                            String kind, String problem) {
        List<String> result = new ArrayList<>();
        Object direct = raw.get(group);
        if (direct instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                result.add(validateToken(list.get(i), "mob[" + id + "]." + group + "[" + i + "]",
                        kind, problem));
            }
            return result;
        }
        if (direct instanceof String text) {
            String[] parts = text.split(",");
            for (int i = 0; i < parts.length; i++) {
                String token = parts[i].trim();
                if (!token.isEmpty()) {
                    result.add(validateToken(token, "mob[" + id + "]." + group + "[" + i + "]",
                            kind, problem));
                }
            }
            return result;
        }

        String prefix = group + ".";
        Map<Integer, Map.Entry<String, Object>> indexed = new TreeMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            if (!entry.getKey().startsWith(prefix)) continue;
            String indexText = entry.getKey().substring(prefix.length());
            if (indexText.contains(".")) {
                throw new IllegalArgumentException(
                        "mob[" + id + "]." + entry.getKey() + ": unknown config key '"
                                + entry.getKey() + "'");
            }
            int index = parseIndex(indexText, "mob[" + id + "]." + group);
            indexed.put(index, entry);
        }
        int expected = 0;
        for (Map.Entry<Integer, Map.Entry<String, Object>> entry : indexed.entrySet()) {
            if (entry.getKey() != expected) {
                throw new IllegalArgumentException("mob[" + id + "]." + group + "["
                        + entry.getKey() + "]: missing index " + expected);
            }
            result.add(validateToken(entry.getValue().getValue(),
                    "mob[" + id + "]." + group + "[" + expected + "]", kind, problem));
            expected++;
        }
        return result;
    }

    private static String validateToken(Object value, String location, String kind, String problem) {
        String token = value == null ? "" : String.valueOf(value).trim();
        String canonical = MobTags.canonical(token);
        if (canonical == null) {
            throw new IllegalArgumentException(location + ": " + problem + " '" + token + "'");
        }
        return canonical;
    }

    private static List<AbilitySpec> parseAbilities(Map<String, Object> raw, String id) {
        List<AbilitySpec> abilities = new ArrayList<>();
        Object direct = raw.get("abilities");
        if (direct instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                if (item instanceof Map<?, ?> map) {
                    Map<String, Object> converted = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> inner : map.entrySet()) {
                        converted.put(String.valueOf(inner.getKey()), inner.getValue());
                    }
                    abilities.add(abilityFromMap(converted, "mob[" + id + "].abilities[" + i + "]"));
                } else {
                    abilities.add(abilityFromType(item, "mob[" + id + "].abilities[" + i + "].type"));
                }
            }
            return abilities;
        }
        if (direct instanceof String shorthand) {
            abilities.add(abilityFromType(shorthand, "mob[" + id + "].abilities[0].type"));
            return abilities;
        }

        Map<Integer, Map<String, Object>> grouped = new TreeMap<>();
        String prefix = "abilities.";
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(prefix)) continue;
            String rest = key.substring(prefix.length());
            int dot = rest.indexOf('.');
            String indexText = dot < 0 ? rest : rest.substring(0, dot);
            int index = parseIndex(indexText, "mob[" + id + "].abilities");
            Map<String, Object> bucket = grouped.computeIfAbsent(index, ignored -> new LinkedHashMap<>());
            if (dot < 0) {
                bucket.put("type", entry.getValue());
            } else {
                bucket.put(rest.substring(dot + 1), entry.getValue());
            }
        }
        for (Map.Entry<Integer, Map<String, Object>> entry : grouped.entrySet()) {
            int index = entry.getKey();
            String location = "mob[" + id + "].abilities[" + index + "]";
            if (entry.getValue().size() == 1 && entry.getValue().containsKey("type")) {
                Object shorthand = entry.getValue().get("type");
                if (shorthand instanceof Map<?, ?> map) {
                    Map<String, Object> converted = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> inner : map.entrySet()) {
                        converted.put(String.valueOf(inner.getKey()), inner.getValue());
                    }
                    abilities.add(abilityFromMap(converted, location));
                } else {
                    abilities.add(abilityFromType(shorthand, location + ".type"));
                }
            } else {
                abilities.add(abilityFromMap(entry.getValue(), location));
            }
        }
        return abilities;
    }

    private static AbilitySpec abilityFromMap(Map<String, Object> map, String location) {
        Map<String, Object> params = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = entry.getKey();
            if (key.equals("type")) continue;
            if (key.equals("params")) {
                if (entry.getValue() instanceof Map<?, ?> nested) {
                    for (Map.Entry<?, ?> inner : nested.entrySet()) {
                        params.put(String.valueOf(inner.getKey()), inner.getValue());
                    }
                } else if (entry.getValue() != null) {
                    throw new IllegalArgumentException(location + ".params: expected a mapping");
                }
                continue;
            }
            if (key.startsWith("params.")) {
                params.put(key.substring("params.".length()), entry.getValue());
                continue;
            }
            throw new IllegalArgumentException(
                    location + "." + key + ": unknown ability key '" + key + "'");
        }
        return abilityFromType(map.get("type"), location + ".type", params);
    }

    private static AbilitySpec abilityFromType(Object value, String location) {
        return abilityFromType(value, location, Map.of());
    }

    private static AbilitySpec abilityFromType(Object value, String location, Map<String, Object> params) {
        String raw = value == null ? "" : String.valueOf(value).trim();
        String canonical = AbilityIds.canonical(raw);
        if (canonical == null) {
            throw new IllegalArgumentException(location + ": unknown ability id '" + raw + "'");
        }
        return new AbilitySpec(canonical, params);
    }

    private static Map<String, Object> parseEquipment(Map<String, Object> raw, String id) {
        Map<String, Object> equipment = new LinkedHashMap<>();
        Object direct = raw.get("equipment");
        if (direct instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                equipment.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return equipment;
        }
        String prefix = "equipment.";
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(prefix)) continue;
            String rest = key.substring(prefix.length());
            int dot = rest.indexOf('.');
            if (dot < 0) {
                equipment.put(rest, entry.getValue());
            } else {
                String slot = rest.substring(0, dot);
                String subKey = rest.substring(dot + 1);
                @SuppressWarnings("unchecked")
                Map<String, Object> slotMap = (Map<String, Object>) equipment.computeIfAbsent(
                        slot, ignored -> new LinkedHashMap<String, Object>());
                slotMap.put(subKey, entry.getValue());
            }
        }
        return equipment;
    }

    private static int parseIndex(String text, String location) {
        try {
            int index = Integer.parseInt(text);
            if (index < 0) throw new NumberFormatException();
            return index;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(location + ": invalid index '" + text + "'");
        }
    }

    private static String requireString(Map<String, Object> simple, String key, String id) {
        Object value = simple.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            throw new IllegalArgumentException(
                    "mob[" + id + "]." + key + ": missing required key '" + key + "'");
        }
        return String.valueOf(value).trim();
    }

    private static double requireDecimal(Map<String, Object> simple, String key, String id) {
        Object value = simple.get(key);
        if (value == null) {
            throw new IllegalArgumentException(
                    "mob[" + id + "]." + key + ": missing required key '" + key + "'");
        }
        Double parsed = decimal(value);
        if (parsed == null) {
            throw new IllegalArgumentException(
                    "mob[" + id + "]." + key + ": invalid number '" + value + "'");
        }
        return parsed;
    }

    private static String optionalString(Map<String, Object> simple, String key, String fallback, String id) {
        Object value = simple.get(key);
        return value == null ? fallback : String.valueOf(value).trim();
    }

    private static int optionalInt(Map<String, Object> simple, String key, int fallback, String id) {
        Object value = simple.get(key);
        if (value == null) return fallback;
        Integer parsed = integer(value);
        if (parsed == null) {
            throw new IllegalArgumentException(
                    "mob[" + id + "]." + key + ": invalid integer '" + value + "'");
        }
        return parsed;
    }

    private static boolean optionalBoolean(Map<String, Object> simple, String key,
                                           boolean fallback, String id) {
        Object value = simple.get(key);
        if (value == null) return fallback;
        if (value instanceof Boolean b) return b;
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        if (text.equals("true")) return true;
        if (text.equals("false")) return false;
        throw new IllegalArgumentException(
                "mob[" + id + "]." + key + ": invalid boolean '" + value + "'");
    }

    private static Integer integer(Object value) {
        if (value instanceof Number n) return n.intValue();
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Double decimal(Object value) {
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        if (value instanceof String s) {
            try {
                double parsed = Double.parseDouble(s.trim());
                return Double.isFinite(parsed) ? parsed : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * Legacy ability defaults from {@code MobBuilder.applyAbilities}, expressed as
     * declarative specs. Callers may append or override these in their own config.
     */
    public static List<AbilitySpec> builtinAbilities(String id) {
        if (id == null) return List.of();
        List<AbilitySpec> specs = new ArrayList<>();
        switch (id) {
            case "WOLF" -> specs.add(spec(AbilityIds.AOE_DODGE, "chance", 0.33));
            case "RABBIT" -> specs.add(spec(AbilityIds.AOE_DODGE, "chance", 0.5));
            case "WILD_CAT" -> specs.add(spec(AbilityIds.AOE_DODGE, "chance", 1.0));
            case "PRIEST" -> specs.add(heal(0.2, 5));
            case "HIGH_PRIEST" -> specs.add(heal(0.4, 5));
            case "ENDERMITE" -> specs.add(spec(AbilityIds.TP_ON_HIT, "distance", 5));
            case "BLACK_SPIDER" -> specs.add(web(1.0, 5, 2));
            case "SPIDER_JOCKEY" -> specs.add(web(0.4, 5, 2));
            case "CREEPER" -> specs.add(stun(5, 2));
            case "CHARGED_CREEPER" -> specs.add(stun(8, 2));
            case "SQUID" -> specs.add(spec(AbilityIds.BLIND, "range", 5,
                    "amplifier", 0.33, "duration", 5));
            case "LEATHER_ZOMBIE" -> specs.add(spec(AbilityIds.DAMAGE_ABSORBER, "part", 0.25));
            case "GOLD_ZOMBIE" -> specs.add(spec(AbilityIds.DAMAGE_ABSORBER, "part", 0.6));
            case "DIAMOND_ZOMBIE" -> specs.add(spec(AbilityIds.DAMAGE_ABSORBER, "part", 0.8));
            case "GHAST" -> {
                specs.add(new AbilitySpec(AbilityIds.RESPAWN));
                specs.add(new AbilitySpec(AbilityIds.NO_KILL_BONUSES));
                specs.add(spec(AbilityIds.DAMAGE_ABSORBER, "part", 1.0));
            }
            case "WILD_HORSE" -> specs.add(spec(AbilityIds.REDUCE_SLOW, "amplifier", 0.5));
            case "ZOMBIE" -> specs.add(spec(AbilityIds.SPLIT, "count", 3));
            case "DEATH_RIDER" -> {
                specs.add(new AbilitySpec(AbilityIds.RESPAWN));
                specs.add(new AbilitySpec(AbilityIds.NO_KILL_BONUSES));
            }
            default -> {
            }
        }
        return List.copyOf(specs);
    }

    private static AbilitySpec heal(double factor, int range) {
        return spec(AbilityIds.HEAL, "factor", factor, "range", range);
    }

    private static AbilitySpec web(double amplifier, int range, int duration) {
        return spec(AbilityIds.WEB, "amplifier", amplifier, "range", range, "duration", duration);
    }

    private static AbilitySpec stun(int range, int duration) {
        return spec(AbilityIds.STUN, "range", range, "duration", duration);
    }

    private static AbilitySpec spec(String typeId, Object... kv) {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            params.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return new AbilitySpec(typeId, params);
    }

    /** Legacy immunity tokens from {@code TWMob}. */
    public static List<String> builtinImmunities(String id) {
        if ("DEATH_RIDER".equals(id)) {
            return List.of(StatusCategories.SLOW, StatusCategories.FATIGUE, StatusCategories.TELEPORT);
        }
        if ("GHAST".equals(id)) return List.of(StatusCategories.FATIGUE);
        return List.of();
    }

    /** Legacy capability tags (including the Ghast debuff/damage shield tag). */
    public static List<String> builtinTags(String id) {
        List<String> tags = new ArrayList<>();
        if ("GHAST".equals(id)) tags.add(StatusCategories.GHAST_SHIELD);
        if ("DEATH_RIDER".equals(id)) tags.add(MobTags.BOSS);
        for (AbilitySpec spec : builtinAbilities(id)) {
            if (spec.typeId().equals(AbilityIds.DAMAGE_ABSORBER)) {
                tags.add(MobTags.ABSORBER);
                break;
            }
        }
        return List.copyOf(tags);
    }

    /** {@code MobType.usesCustomNavigator()} expressed without enum/Bukkit coupling. */
    public static boolean builtinCustomNavigator(String id) {
        return id != null && CUSTOM_NAVIGATOR_IDS.contains(id);
    }

    /** Convenience: merges config-derived abilities with legacy builtin defaults (config wins). */
    public static MobDefinition withBuiltinDefaults(MobDefinition configDefinition) {
        if (configDefinition == null) throw new IllegalArgumentException("definition must not be null");
        Set<String> declared = new LinkedHashSet<>();
        for (AbilitySpec spec : configDefinition.abilities()) declared.add(spec.typeId());
        List<AbilitySpec> merged = new ArrayList<>(configDefinition.abilities());
        for (AbilitySpec spec : builtinAbilities(configDefinition.id())) {
            if (declared.add(spec.typeId())) merged.add(spec);
        }
        Set<String> tags = new LinkedHashSet<>(configDefinition.tags());
        tags.addAll(builtinTags(configDefinition.id()));
        Set<String> immunities = new LinkedHashSet<>(configDefinition.immunities());
        immunities.addAll(builtinImmunities(configDefinition.id()));
        return new MobDefinition(configDefinition.id(), configDefinition.entityType(),
                configDefinition.baseHealth(), configDefinition.baseSpeed(), configDefinition.lives(),
                configDefinition.evolutionTarget(), configDefinition.customNavigator(),
                tags, immunities, merged, configDefinition.equipment());
    }

    /** Legacy entity types keyed by mob id (uses plain strings, no Bukkit imports). */
    public static String builtinEntityType(String id) {
        return id == null ? null : switch (id) {
            case "BLACK_SPIDER", "SPIDER_JOCKEY" -> "SPIDER";
            case "LEATHER_ZOMBIE", "GOLD_ZOMBIE", "DIAMOND_ZOMBIE", "MINI_ZOMBIE" -> "ZOMBIE";
            case "PRIEST", "HIGH_PRIEST" -> "WITCH";
            case "ZOMBIE_PIGMAN" -> "ZOMBIFIED_PIGLIN";
            case "WILD_CAT" -> "OCELOT";
            case "PIGGY_BANK" -> "PIG";
            case "DEATH_RIDER" -> "SKELETON_HORSE";
            default -> id;
        };
    }

    /** Legacy category tags for all built-in ids. */
    public static String builtinCategory(String id) {
        if (id == null) return "";
        if ("GHAST".equals(id)) return MobTags.BOSS;
        if ("MINI_ZOMBIE".equals(id)) return MobTags.SPECIAL;
        return switch (id) {
            case "SILVERFISH", "CHICKEN", "SHEEP", "CAVE_SPIDER", "ZOMBIE", "WOLF",
                    "BLACK_SPIDER", "LEATHER_ZOMBIE", "RABBIT", "PRIEST", "ZOMBIE_PIGMAN",
                    "WILD_CAT", "CREEPER" -> MobTags.BASIC;
            default -> MobTags.ADVANCED;
        };
    }

    /** Returns the config entries belonging to one mob id (flattened form). */
    public static Map<String, Object> entriesFor(String id, Map<String, Object> flat) {
        Map<String, Object> normalized = flat instanceof FlatMap ? flat : flatten(flat);
        Map<String, Object> out = new LinkedHashMap<>();
        String prefix = id + ".";
        for (Map.Entry<String, Object> entry : normalized.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                out.put(entry.getKey().substring(prefix.length()), entry.getValue());
            }
        }
        return out;
    }

    /** Stable ordered ability ids, useful for documentation and validation messages. */
    public static Collection<String> knownAbilityIds() {
        return AbilityIds.KNOWN_IDS;
    }
}
