package io.github.pako25.towerWars.lang;

import io.github.pako25.towerWars.util.LocaleResolver;
import io.github.pako25.towerWars.infrastructure.lang.LangCatalog;
import io.github.pako25.towerWars.infrastructure.lang.LangSnapshot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tiny file-based translation layer.
 *
 * Layout: {@code plugins/TowerWarsReborn/lang/<locale>/<fragment>.yml}. Every
 * fragment is merged into one namespace per locale; a key is written flat with
 * dots, e.g.
 *
 * <pre>
 * game.started: "&aGame started"
 * track.lost_lives: "&cYou lost {0} lives to {1} ({2})"
 * </pre>
 *
 * Templates use {@code &} colour codes and {@code {0}}, {@code {1}}... for
 * arguments (an argument may be a String or an Adventure Component).
 *
 * The player's locale is chosen automatically from their Minecraft client
 * ({@code Player#getLocale()}); unknown locales fall back to
 * {@code settings.yml -> language.default}, then to {@code en}.
 */
public final class Lang {

    private static final List<String> BUNDLED_LOCALES = List.of("en", "zh_cn");
    private static final List<String> FRAGMENTS = List.of("common", "game", "commands", "inventory", "editor", "misc", "features", "teams", "skills", "names", "party", "events");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    private static final Set<String> WARNED = new HashSet<>();
    private static JavaPlugin plugin;
    /** Immutable locale configuration injected by the composition root. */
    private static volatile LocaleSettings localeSettings = new LocaleSettings("en", true);
    /** Atomic, immutable translation catalog with jar-default fallback chain. */
    private static volatile LangCatalog catalog = new LangCatalog(LangSnapshot.empty("en"));

    private Lang() {
    }

    /** Locale defaults formerly read from {@code Settings} on every lookup. */
    public record LocaleSettings(String defaultLocale, boolean autoDetect) {
    }

    /**
     * Injects the locale configuration. Called by the composition root after
     * {@code settings.yml} is loaded; keeps this package free of root/config
     * dependencies.
     */
    public static void configure(String defaultLocale, boolean autoDetect) {
        localeSettings = new LocaleSettings(
                LocaleResolver.normalize(defaultLocale == null ? "en" : defaultLocale), autoDetect);
        catalog.changeDefaultLocale(localeSettings.defaultLocale());
    }

    public static synchronized void load(JavaPlugin p) {
        plugin = p;
        File langRoot = new File(plugin.getDataFolder(), "lang");
        for (String locale : BUNDLED_LOCALES) {
            for (String fragment : FRAGMENTS) {
                String resource = "lang/" + locale + "/" + fragment + ".yml";
                if (plugin.getResource(resource) == null) continue;
                File dest = new File(langRoot, locale + "/" + fragment + ".yml");
                if (!dest.exists()) plugin.saveResource(resource, false);
            }
        }
        reload();
    }

    public static synchronized void reload() {
        WARNED.clear();
        if (plugin == null) return;
        java.util.List<String> jarResources = new ArrayList<>();
        for (String locale : BUNDLED_LOCALES) {
            for (String fragment : FRAGMENTS) {
                String resource = "lang/" + locale + "/" + fragment + ".yml";
                if (plugin.getResource(resource) != null) jarResources.add(resource);
            }
        }
        LangSnapshot rebuilt = LangCatalog.build(
                new File(plugin.getDataFolder(), "lang").toPath(),
                plugin::getResource,
                jarResources,
                localeSettings.defaultLocale());
        catalog.replace(rebuilt);
    }

    public static Set<String> locales() {
        return catalog.get().locales();
    }

    public static String defaultLocale() {
        return catalog.get().defaultLocale();
    }

    public static String localeOf(Player player) {
        if (player == null) return defaultLocale();
        if (!localeSettings.autoDetect()) return defaultLocale();
        return catalog.get().resolve(player.getLocale());
    }

    public static String localeOf(CommandSender sender) {
        return sender instanceof Player player ? localeOf(player) : defaultLocale();
    }

    public static boolean has(String key) {
        return catalog.has(key);
    }

    /** True when {@code key} exists as a list entry (e.g. a multi-line lore block). */
    public static boolean hasList(String key) {
        return catalog.get().list(catalog.get().defaultLocale(), key) != null
                || catalog.get().list(LangSnapshot.FALLBACK_LOCALE, key) != null;
    }

    private static String lookup(String locale, String key) {
        return catalog.template(locale, key);
    }

    private static List<String> lookupList(String locale, String key) {
        return catalog.list(locale, key);
    }

    public static Component c(CommandSender sender, String key, Object... args) {
        return c(localeOf(sender), key, args);
    }

    public static Component c(Player player, String key, Object... args) {
        return c(localeOf(player), key, args);
    }

    public static Component c(String locale, String key, Object... args) {
        String template = lookup(locale, key);
        if (template == null) {
            if (WARNED.add(key)) {
                if (plugin != null) plugin.getLogger().warning("Missing translation key: " + key);
            }
            return Component.text(key);
        }
        return render(template, args);
    }

    /** Legacy section-sign string, for places that need a plain String (sidebar). */
    public static String legacy(CommandSender sender, String key, Object... args) {
        return legacy(localeOf(sender), key, args);
    }

    public static String legacy(Player player, String key, Object... args) {
        return legacy(localeOf(player), key, args);
    }

    public static String legacy(String locale, String key, Object... args) {
        return LegacyComponentSerializer.legacySection().serialize(c(locale, key, args));
    }

    public static List<Component> list(CommandSender sender, String key, Object... args) {
        return list(localeOf(sender), key, args);
    }

    public static List<Component> list(Player player, String key, Object... args) {
        return list(localeOf(player), key, args);
    }

    public static List<Component> list(String locale, String key, Object... args) {
        List<String> templates = lookupList(locale, key);
        if (templates == null) {
            if (WARNED.add(key)) {
                if (plugin != null) plugin.getLogger().warning("Missing translation list key: " + key);
            }
            return List.of(Component.text(key));
        }
        List<Component> out = new ArrayList<>(templates.size());
        for (String template : templates) out.add(render(template, args));
        return out;
    }

    private static Component render(String template, Object... args) {
        if (args == null || args.length == 0) return LEGACY.deserialize(template);
        Component result = Component.empty();
        Matcher matcher = PLACEHOLDER.matcher(template);
        int last = 0;
        while (matcher.find()) {
            if (matcher.start() > last) result = result.append(LEGACY.deserialize(template.substring(last, matcher.start())));
            int index = Integer.parseInt(matcher.group(1));
            Object arg = index < args.length ? args[index] : null;
            if (arg instanceof Component component) {
                // An unstyled component (e.g. a translated monster/tower name)
                // inherits the colour active at the placeholder position.
                if (component.style().isEmpty()) {
                    result = result.append(component.style(styleAt(template, matcher.start())));
                } else {
                    result = result.append(component);
                }
            } else {
                // A String argument inherits the colour/style that is active at
                // the placeholder position, so "&e{0}" paints the value yellow.
                result = result.append(Component.text(arg == null ? "" : arg.toString())
                        .style(styleAt(template, matcher.start())));
            }
            last = matcher.end();
        }
        if (last < template.length()) result = result.append(LEGACY.deserialize(template.substring(last)));
        return result;
    }

    /**
     * Style active at {@code endExclusive} in a legacy-formatted template
     * (& colour codes and &l/&o/&n/&m/&k/&r decorations).
     */
    private static Style styleAt(String template, int endExclusive) {
        TextColor color = null;
        boolean bold = false;
        boolean italic = false;
        boolean underlined = false;
        boolean strikethrough = false;
        boolean obfuscated = false;
        for (int i = 0; i + 1 < endExclusive; i++) {
            if (template.charAt(i) != '&') continue;
            char code = Character.toLowerCase(template.charAt(i + 1));
            switch (code) {
                case '0' -> color = NamedTextColor.BLACK;
                case '1' -> color = NamedTextColor.DARK_BLUE;
                case '2' -> color = NamedTextColor.DARK_GREEN;
                case '3' -> color = NamedTextColor.DARK_AQUA;
                case '4' -> color = NamedTextColor.DARK_RED;
                case '5' -> color = NamedTextColor.DARK_PURPLE;
                case '6' -> color = NamedTextColor.GOLD;
                case '7' -> color = NamedTextColor.GRAY;
                case '8' -> color = NamedTextColor.DARK_GRAY;
                case '9' -> color = NamedTextColor.BLUE;
                case 'a' -> color = NamedTextColor.GREEN;
                case 'b' -> color = NamedTextColor.AQUA;
                case 'c' -> color = NamedTextColor.RED;
                case 'd' -> color = NamedTextColor.LIGHT_PURPLE;
                case 'e' -> color = NamedTextColor.YELLOW;
                case 'f' -> color = NamedTextColor.WHITE;
                case 'k' -> obfuscated = true;
                case 'l' -> bold = true;
                case 'm' -> strikethrough = true;
                case 'n' -> underlined = true;
                case 'o' -> italic = true;
                case 'r' -> {
                    color = null;
                    bold = italic = underlined = strikethrough = obfuscated = false;
                }
                default -> {
                    continue;
                }
            }
            i++; // consume the code character
        }
        Style.Builder builder = Style.style();
        if (color != null) builder.color(color);
        if (bold) builder.decoration(TextDecoration.BOLD, true);
        if (italic) builder.decoration(TextDecoration.ITALIC, true);
        if (underlined) builder.decoration(TextDecoration.UNDERLINED, true);
        if (strikethrough) builder.decoration(TextDecoration.STRIKETHROUGH, true);
        if (obfuscated) builder.decoration(TextDecoration.OBFUSCATED, true);
        return builder.build();
    }
}
