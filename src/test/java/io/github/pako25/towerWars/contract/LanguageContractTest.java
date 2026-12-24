package io.github.pako25.towerWars.contract;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * en/zh_cn language contract checks.
 *
 * <p>List lengths are intentionally not compared: translators may split lore
 * lines differently. Key sets, scalar/list shape and placeholder argument
 * counts must match so that a missing translation or a dropped {@code {0}}
 * fails the build.</p>
 */
class LanguageContractTest {

    private static final String EN = "en";
    private static final String ZH_CN = "zh_cn";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    @Test
    void languageDirectoriesContainTheSameFiles() throws Exception {
        Set<String> en = fileNames(EN);
        Set<String> zh = fileNames(ZH_CN);
        assertEquals(en, zh, "en/ and zh_cn/ must contain the same language fragment files");
        assertFalse(en.isEmpty(), "no language fragments found");
    }

    @Test
    void languageFilesHaveTheSameKeySets() throws Exception {
        for (String name : fileNames(EN)) {
            Map<String, Object> en = flatLanguageFile(EN, name);
            Map<String, Object> zh = flatLanguageFile(ZH_CN, name);
            Set<String> onlyEn = new TreeSet<>(en.keySet());
            onlyEn.removeAll(zh.keySet());
            Set<String> onlyZh = new TreeSet<>(zh.keySet());
            onlyZh.removeAll(en.keySet());
            assertTrue(onlyEn.isEmpty(), name + ": keys missing from zh_cn: " + onlyEn);
            assertTrue(onlyZh.isEmpty(), name + ": keys missing from en: " + onlyZh);
        }
    }

    @Test
    void languageValuesHaveTheSameScalarOrListShape() throws Exception {
        for (String name : fileNames(EN)) {
            Map<String, Object> en = flatLanguageFile(EN, name);
            Map<String, Object> zh = flatLanguageFile(ZH_CN, name);
            for (String key : en.keySet()) {
                if (!zh.containsKey(key)) {
                    continue;
                }
                Object enValue = en.get(key);
                Object zhValue = zh.get(key);
                assertEquals(enValue instanceof List, zhValue instanceof List,
                        name + ":" + key + " must be a list in both languages (or a scalar in both)");
                if (enValue instanceof List) {
                    assertTrue(YamlTestSupport.asList(enValue, name + ":" + key).stream()
                                    .allMatch(String.class::isInstance),
                            name + ":" + key + " must contain only strings");
                    assertTrue(YamlTestSupport.asList(zhValue, name + ":" + key).stream()
                                    .allMatch(String.class::isInstance),
                            name + ":" + key + " must contain only strings");
                } else {
                    assertTrue(enValue instanceof String, name + ":" + key + " must be a string");
                    assertTrue(zhValue instanceof String, name + ":" + key + " must be a string");
                }
            }
        }
    }

    @Test
    void placeholdersKeepTheSameArgumentCountPerEntry() throws Exception {
        for (String name : fileNames(EN)) {
            Map<String, Object> en = flatLanguageFile(EN, name);
            Map<String, Object> zh = flatLanguageFile(ZH_CN, name);
            for (String key : en.keySet()) {
                if (!zh.containsKey(key)) {
                    continue;
                }
                Map<Integer, Integer> enCounts = placeholderCounts(en.get(key));
                Map<Integer, Integer> zhCounts = placeholderCounts(zh.get(key));
                assertEquals(enCounts, zhCounts,
                        name + ":" + key + " uses different placeholder arguments: "
                                + enCounts + " vs " + zhCounts);
            }
        }
    }

    @Test
    void builtInTowerNamesExistInEveryLanguage() throws Exception {
        Map<String, Object> towers = YamlTestSupport.loadMap(ResourceTree.resource("towerConfig.yml"));
        for (String language : List.of(EN, ZH_CN)) {
            Map<String, Object> names = flatLanguageFile(language, "names.yml");
            for (String tower : towers.keySet()) {
                assertNonBlankString(names, "tower." + tower + ".name", language);
            }
        }
    }

    @Test
    void builtInMobNamesExistInEveryLanguage() throws Exception {
        Map<String, Object> mobs = YamlTestSupport.loadMap(ResourceTree.resource("mobConfig.yml"));
        for (String language : List.of(EN, ZH_CN)) {
            Map<String, Object> names = flatLanguageFile(language, "names.yml");
            for (String mob : mobs.keySet()) {
                assertNonBlankString(names, "mob." + mob + ".name", language);
            }
        }
    }

    @Test
    void builtInSkillNamesAndDescriptionsExistInEveryLanguage() throws Exception {
        Map<String, Object> skills = YamlTestSupport.loadMap(ResourceTree.resource("skills.yml"));
        for (String language : List.of(EN, ZH_CN)) {
            Map<String, Object> messages = flatLanguageFile(language, "skills.yml");
            for (String skill : skills.keySet()) {
                if ("default_skill".equals(skill)) {
                    continue;
                }
                assertNonBlankString(messages, "skill." + skill + ".name", language);
                assertNonBlankString(messages, "skill." + skill + ".description", language);
            }
        }
    }

    @Test
    void towerSpecialDescriptionsExistInEveryLanguage() throws Exception {
        Map<String, Object> towers = YamlTestSupport.loadMap(ResourceTree.resource("towerConfig.yml"));
        for (String language : List.of(EN, ZH_CN)) {
            Map<String, Object> names = flatLanguageFile(language, "names.yml");
            for (Map.Entry<String, Object> entry : towers.entrySet()) {
                Map<String, Object> tower = YamlTestSupport.asMap(entry.getValue(), "tower " + entry.getKey());
                for (String section : List.of("levels", "prestiges")) {
                    Object sectionValue = tower.get(section);
                    if (sectionValue == null) {
                        continue;
                    }
                    Map<String, Object> tiers = YamlTestSupport.asMap(sectionValue,
                            entry.getKey() + "." + section);
                    for (Map.Entry<String, Object> tier : tiers.entrySet()) {
                        Map<String, Object> value = YamlTestSupport.asMap(tier.getValue(),
                                entry.getKey() + "." + section + "." + tier.getKey());
                        if (!value.containsKey("special")) {
                            continue;
                        }
                        String key = "tower." + entry.getKey() + "." + section + "." + tier.getKey() + ".special";
                        Object lines = names.get(key);
                        assertTrue(lines instanceof List, language + ": missing list '" + key + "'");
                        assertFalse(YamlTestSupport.asList(lines, key).isEmpty(), language + ": empty list '" + key + "'");
                    }
                }
            }
        }
    }

    @Test
    void prestigeNamesExistInEveryLanguage() throws Exception {
        Map<String, Object> towers = YamlTestSupport.loadMap(ResourceTree.resource("towerConfig.yml"));
        for (String language : List.of(EN, ZH_CN)) {
            Map<String, Object> names = flatLanguageFile(language, "names.yml");
            for (Map.Entry<String, Object> entry : towers.entrySet()) {
                Map<String, Object> tower = YamlTestSupport.asMap(entry.getValue(), "tower " + entry.getKey());
                Object prestigesValue = tower.get("prestiges");
                if (prestigesValue == null) {
                    continue;
                }
                Map<String, Object> prestiges = YamlTestSupport.asMap(prestigesValue,
                        entry.getKey() + ".prestiges");
                for (String prestige : prestiges.keySet()) {
                    assertNonBlankString(names,
                            "tower." + entry.getKey() + ".prestige." + prestige + ".name", language);
                }
            }
        }
    }

    private static Set<String> fileNames(String language) throws Exception {
        return ResourceTree.languageFiles(language).stream()
                .map(path -> path.getFileName().toString())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Map<String, Object> flatLanguageFile(String language, String name) throws Exception {
        return YamlTestSupport.flatten(
                YamlTestSupport.loadMap(ResourceTree.root().resolve("lang").resolve(language).resolve(name)));
    }

    private static void assertNonBlankString(Map<String, Object> values, String key, String language) {
        Object value = values.get(key);
        assertTrue(value instanceof String, language + ": missing string '" + key + "'");
        assertFalse(((String) value).isBlank(), language + ": blank string '" + key + "'");
    }

    private static Map<Integer, Integer> placeholderCounts(Object value) {
        List<String> pieces = new ArrayList<>();
        if (value instanceof List) {
            for (Object item : YamlTestSupport.asList(value, "placeholder value")) {
                pieces.add(String.valueOf(item));
            }
        } else {
            pieces.add(String.valueOf(value));
        }
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (String piece : pieces) {
            Matcher matcher = PLACEHOLDER.matcher(piece);
            while (matcher.find()) {
                int index = Integer.parseInt(matcher.group(1));
                counts.merge(index, 1, Integer::sum);
            }
        }
        return counts;
    }
}
