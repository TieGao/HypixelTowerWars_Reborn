package io.github.pako25.towerWars.util;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the client-locale to shipped-locale mapping in LocaleResolver.
 *
 * Pure Java (no Bukkit Player), so these run with plain JUnit outside
 * paperweight's remapped runtime.
 */
class LocaleResolverTest {

    private static final Set<String> SHIPPED = Set.of("en", "zh_cn", "pt_br");

    // ---------------------------------------------------------------- normalize

    @Test
    void normalizeLowercasesAndConvertsDashToUnderscore() {
        assertEquals("zh_cn", LocaleResolver.normalize("zh_CN"));
        // some clients report "pt-BR" with a dash
        assertEquals("pt_br", LocaleResolver.normalize("pt-BR"));
        assertEquals("en_us", LocaleResolver.normalize("EN_us"));
    }

    @Test
    void normalizeTrimsWhitespace() {
        assertEquals("zh_cn", LocaleResolver.normalize("  zh_CN  "));
        assertEquals("en", LocaleResolver.normalize("\t en \n"));
    }

    @Test
    void normalizeFallsBackToEnglishForNullOrBlank() {
        assertEquals("en", LocaleResolver.normalize(null));
        assertEquals("en", LocaleResolver.normalize(""));
        assertEquals("en", LocaleResolver.normalize("   "));
    }

    // ---------------------------------------------------------------- resolve

    @Test
    void resolveExactMatchAfterNormalization() {
        // "zh_CN" -> "zh_cn" hits the shipped locale directly
        assertEquals("zh_cn", LocaleResolver.resolve("zh_CN", SHIPPED, "en"));
        assertEquals("pt_br", LocaleResolver.resolve("pt-BR", SHIPPED, "en"));
        assertEquals("en", LocaleResolver.resolve("en_US", Set.of("en"), "zh_cn"));
    }

    @Test
    void resolveFallsBackToBaseLanguageWhenRegionIsUnknown() {
        // shipped set has "zh" but not "zh_tw" -> base language wins
        assertEquals("zh", LocaleResolver.resolve("zh_TW", Set.of("zh", "en"), "en"));
        // shipped set has "pt" but not "pt_br"
        assertEquals("pt", LocaleResolver.resolve("pt_BR", Set.of("pt", "en"), "en"));
    }

    @Test
    void resolvePrefersExactMatchOverBaseLanguage() {
        // both "zh" and "zh_cn" exist: the regional file must win
        assertEquals("zh_cn", LocaleResolver.resolve("zh_CN", Set.of("zh", "zh_cn", "en"), "en"));
    }

    @Test
    void resolveReturnsFallbackForUnknownLocale() {
        assertEquals("en", LocaleResolver.resolve("fr_FR", SHIPPED, "en"));
        assertEquals("en", LocaleResolver.resolve("de_DE", SHIPPED, "en"));
        // no base language match either
        assertEquals("en", LocaleResolver.resolve("ja", SHIPPED, "en"));
    }

    @Test
    void resolveUsesConfiguredFallbackNotHardcodedEnglish() {
        // fallback is whatever the caller configured
        assertEquals("zh_cn", LocaleResolver.resolve("fr_FR", SHIPPED, "zh_cn"));
    }

    @Test
    void resolveTreatsNullAndBlankAsEnglish() {
        // normalize(null/"") == "en", which is shipped -> returns "en"
        assertEquals("en", LocaleResolver.resolve(null, SHIPPED, "zh_cn"));
        assertEquals("en", LocaleResolver.resolve("", SHIPPED, "zh_cn"));
        assertEquals("en", LocaleResolver.resolve("   ", SHIPPED, "zh_cn"));
    }

    @Test
    void resolveReturnsFallbackWhenNothingIsShipped() {
        // empty available set: nothing can match, fallback is returned
        assertEquals("en", LocaleResolver.resolve("zh_CN", Set.of(), "en"));
    }
}
