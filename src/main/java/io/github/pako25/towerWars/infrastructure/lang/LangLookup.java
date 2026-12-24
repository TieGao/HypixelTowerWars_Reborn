package io.github.pako25.towerWars.infrastructure.lang;

import java.util.List;
import java.util.Set;

/**
 * Read-only translation lookup contract.
 *
 * <p>Templates remain raw (legacy {@code &} colour codes, {@code {0}/{1}}
 * placeholders) so the Bukkit adapter can render Adventure {@code Component}s
 * with per-placeholder styling; {@link #render} offers pure-String rendering
 * via {@code TextFormat} for tests and plain-text consumers.</p>
 */
public interface LangLookup {

    /** Resolves a client locale to an available locale using {@code LocaleResolver}. */
    String resolve(String playerLocale);

    /** Raw template for {@code key}, or {@code null} when absent in the whole chain. */
    String template(String locale, String key);

    /** Immutable list of templates for {@code key}, or {@code null} when absent. */
    List<String> list(String locale, String key);

    /** Renders a string template with {@code {0}/{1}} placeholders, or {@code null}. */
    String render(String locale, String key, Object... args);

    /** Renders every entry of a list template, or {@code null} when absent. */
    List<String> renderList(String locale, String key, Object... args);

    /** True when the key exists as either a string or a list in the fallback chain. */
    boolean has(String key);

    /** All known locales (disk and jar), normalized. */
    Set<String> locales();

    String defaultLocale();
}
