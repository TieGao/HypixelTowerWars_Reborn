package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.domain.skill.SkillDefinition;
import io.github.pako25.towerWars.domain.skill.SkillRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Pure lore/menu derivation shared by the Bukkit menu, the skill item and the
 * extension tests. No Bukkit or Lang types are referenced: lines are emitted as
 * lang keys plus arguments, and the presentation layer renders them.
 *
 * <p>Everything displayed (menu entries, item lore, tab suggestions, id list)
 * is derived from a {@link SkillRegistry}, so registering a sixth skill makes it
 * appear everywhere without an engine edit.</p>
 */
public final class SkillLoreBuilder {

    /** A translated key referenced as an argument of another lang entry. */
    public record LocalizedKey(String key) {
    }

    /** One lang-driven line (or a list of lines, or a blank separator). */
    public record LoreLine(String key, List<Object> args, boolean list) {
        public static final LoreLine EMPTY = new LoreLine("", List.of(), false);

        public static LoreLine key(String key, Object... args) {
            return new LoreLine(key, List.of(args), false);
        }

        public static LoreLine list(String key, Object... args) {
            return new LoreLine(key, List.of(args), true);
        }

        public boolean isEmpty() {
            return key.isEmpty();
        }
    }

    /** One selectable skill entry derived from a {@link SkillDefinition}. */
    public record MenuEntry(SkillDefinition definition, int cooldownSeconds,
                            boolean selected, boolean enabled) {
        public String id() {
            return definition.id();
        }

        public String iconMaterial() {
            return definition.iconMaterial();
        }
    }

    private SkillLoreBuilder() {
    }

    /** Menu entries in registry order, including any dynamically registered skill. */
    public static List<MenuEntry> menuEntries(SkillRegistry registry,
                                              Predicate<String> enabled,
                                              ToIntFunction<String> cooldownSeconds,
                                              String selectedId) {
        List<MenuEntry> entries = new ArrayList<>();
        for (SkillDefinition definition : registry.all()) {
            String id = definition.id();
            entries.add(new MenuEntry(definition,
                    cooldownSeconds.applyAsInt(id),
                    id.equals(selectedId),
                    enabled.test(id)));
        }
        return entries;
    }

    public static List<MenuEntry> menuEntries(SkillRegistry registry,
                                              SkillConfigAccess config,
                                              String selectedId) {
        return menuEntries(registry,
                config::isEnabled,
                id -> config.cooldownSeconds(registry.get(id)),
                selectedId);
    }

    /** Lore lines for one menu icon. */
    public static List<LoreLine> menuLore(MenuEntry entry) {
        SkillDefinition def = entry.definition();
        List<LoreLine> lore = new ArrayList<>();
        lore.add(LoreLine.key(def.descriptionKey()));
        lore.add(LoreLine.EMPTY);
        lore.add(LoreLine.key("skill.menu.cooldown", entry.cooldownSeconds()));
        if (entry.selected()) {
            lore.add(LoreLine.key("skill.menu.selected"));
        }
        if (!entry.enabled()) {
            lore.add(LoreLine.key("skill.menu.disabled"));
        } else if (!entry.selected()) {
            lore.add(LoreLine.key("skill.menu.click_select"));
        }
        return lore;
    }

    /** Display-name line for the held skill item. */
    public static LoreLine itemName(SkillDefinition definition) {
        return LoreLine.key("skill.item.name", new LocalizedKey(definition.nameKey()));
    }

    /** Lore lines for the held skill item, including ready/cooldown status. */
    public static List<LoreLine> itemLore(SkillDefinition definition,
                                          int cooldownSeconds,
                                          int remainingSeconds) {
        List<LoreLine> lore = new ArrayList<>(List.of(
                LoreLine.list("skill.item.lore",
                        new LocalizedKey(definition.descriptionKey()), cooldownSeconds)));
        if (remainingSeconds > 0) {
            lore.add(LoreLine.key("skill.item.lore_cooldown", remainingSeconds));
        } else {
            lore.add(LoreLine.key("skill.item.lore_ready"));
        }
        return lore;
    }

    /** Complete id list (drives /towerwars skill listings). */
    public static List<String> allIds(SkillRegistry registry) {
        return List.copyOf(registry.ids());
    }

    /** Prefix-filtered id list (drives /towerwars skill Tab completion). */
    public static List<String> tabIds(SkillRegistry registry, String prefix) {
        return registry.suggestions(prefix);
    }
}
