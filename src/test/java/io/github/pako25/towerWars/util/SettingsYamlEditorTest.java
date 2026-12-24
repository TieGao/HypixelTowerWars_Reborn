package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the comment-preserving line editor used to write settings.yml.
 *
 * <p>Pure Java; no file IO or Bukkit type involved (Settings handles the file
 * and the YAML parse preflight).</p>
 */
class SettingsYamlEditorTest {

    private static final List<String> SAMPLE = List.of(
            "# header comment",
            "game:",
            "  # lives comment",
            "  lives: 30",
            "  income_period_seconds: 10",
            "other:",
            "  flag: true");

    @Test
    void replacesExistingLeafAndKeepsIndent() {
        List<String> patched = SettingsYamlEditor.upsertScalar(SAMPLE, "game.lives", "40");
        assertEquals("  lives: 40", patched.get(3));
        assertEquals(SAMPLE.size(), patched.size());
        assertEquals("# header comment", patched.get(0));
        assertEquals("  # lives comment", patched.get(2));
    }

    @Test
    void preservesTrailingInlineComment() {
        List<String> lines = List.of("game:", "  lives: 30 # starting lives");
        List<String> patched = SettingsYamlEditor.upsertScalar(lines, "game.lives", "31");
        assertEquals("  lives: 31 # starting lives", patched.get(1));
    }

    @Test
    void hashInsideQuotesIsNotTreatedAsAnInlineComment() {
        List<String> lines = List.of("language:", "  default: \"en#1\" # real comment");
        List<String> patched = SettingsYamlEditor.upsertScalar(lines, "language.default", "\"zh_cn\"");
        assertEquals("  default: \"zh_cn\" # real comment", patched.get(1));
    }

    @Test
    void insertsMissingKeyAtTheCorrectNestingLevel() {
        List<String> patched = SettingsYamlEditor.upsertScalar(SAMPLE, "game.new_key", "7");
        assertEquals(8, patched.size());
        assertEquals("  new_key: 7", patched.get(5));
        assertEquals("other:", patched.get(6));
        assertFalse(patched.contains("game.new_key: 7"));
    }

    @Test
    void createsMissingIntermediateSections() {
        List<String> patched = SettingsYamlEditor.upsertScalar(SAMPLE, "game.sub.key", "value");
        assertEquals("  sub:", patched.get(5));
        assertEquals("    key: value", patched.get(6));
        assertEquals("other:", patched.get(7));
    }

    @Test
    void appendsTopLevelKeysWhenNoSectionExists() {
        List<String> patched = SettingsYamlEditor.upsertScalar(List.of("game:", "  lives: 30"),
                "new_section.key", "value");
        assertEquals("new_section:", patched.get(2));
        assertEquals("  key: value", patched.get(3));
    }

    @Test
    void appendsFlatTopLevelKeyWhenItIsTopLevel() {
        List<String> patched = SettingsYamlEditor.upsertScalar(List.of("game:", "  lives: 30"),
                "top_key", "5");
        assertEquals("top_key: 5", patched.get(2));
        assertTrue(patched.contains("game:"));
    }

    @Test
    void leavesBlankLinesAndCommentsIntact() {
        List<String> lines = List.of(
                "game:",
                "  lives: 30",
                "",
                "# between sections",
                "other:",
                "  flag: true");
        List<String> patched = SettingsYamlEditor.upsertScalar(lines, "game.new_key", "7");
        assertEquals("", patched.get(2));
        assertEquals("# between sections", patched.get(3));
        assertEquals("  new_key: 7", patched.get(4));
        assertEquals("other:", patched.get(5));
    }
}
