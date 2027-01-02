package io.github.pako25.towerWars.application.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Metadata-driven registry of all {@code /towerwars} subcommands.
 *
 * <p>Command dispatch, permission gating, console gating, Tab completion and
 * help/usage consistency all derive from the same registered specs.</p>
 */
public final class SubcommandRegistry {

    private final Map<String, SubcommandSpec> specs = new LinkedHashMap<>();

    /** Registers a spec; its name and every alias must be globally unique. */
    public void register(SubcommandSpec spec) {
        if (spec == null) throw new IllegalArgumentException("spec must not be null");
        if (specs.putIfAbsent(spec.name(), spec) != null) {
            throw new IllegalArgumentException("Duplicate subcommand: " + spec.name());
        }
        for (String alias : spec.aliases()) {
            if (specs.putIfAbsent(alias, spec) != null) {
                throw new IllegalArgumentException("Duplicate alias: " + alias);
            }
        }
    }

    /** Resolves either the canonical name or an alias, case-insensitively. */
    public SubcommandSpec resolve(String token) {
        return token == null ? null : specs.get(token.toLowerCase(Locale.ROOT));
    }

    /** Canonical specs in registration order, deduplicated across aliases. */
    public List<SubcommandSpec> all() {
        return Collections.unmodifiableList(new ArrayList<>(new java.util.LinkedHashSet<>(specs.values())));
    }

    /** Subcommands visible to a sender with {@code hasPermission}, for help/Tab. */
    public List<String> visibleTo(Predicate<String> hasPermission, boolean console) {
        List<String> names = new ArrayList<>();
        for (SubcommandSpec spec : all()) {
            if (spec.hidden()) continue;
            if (console && !spec.allowConsole()) continue;
            if (!spec.allowedFor(hasPermission)) continue;
            names.add(spec.name());
        }
        return names;
    }

    /** Filters visible subcommands by the current prefix for Tab completion. */
    public List<String> tabComplete(String prefix, Predicate<String> hasPermission, boolean console) {
        String normalized = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        return visibleTo(hasPermission, console).stream()
                .filter(name -> name.startsWith(normalized))
                .toList();
    }

    /** Checks the full console/player-command/permission matrix for a spec. */
    public boolean canExecute(SubcommandSpec spec, boolean console, Predicate<String> hasPermission) {
        if (spec == null) return false;
        if (spec.consoleOnly() && !console) return false;
        if (console && !spec.allowConsole()) return false;
        return spec.allowedFor(hasPermission);
    }

    /** Convenience helper for building a registry from canonical specs. */
    public static SubcommandRegistry of(List<SubcommandSpec> specs) {
        SubcommandRegistry registry = new SubcommandRegistry();
        for (SubcommandSpec spec : specs) registry.register(spec);
        return registry;
    }

    /** Builds the canonical registry used by {@code MainCommand}. */
    public static SubcommandRegistry defaults() {
        return of(List.of(
                new SubcommandSpec("join", List.of(), CommandPermissions.PLAY, List.of(), false, false, "join.usage", false),
                new SubcommandSpec("leave", List.of(), CommandPermissions.PLAY, List.of(), false, false, "leave.usage", false),
                new SubcommandSpec("arena", List.of(), null,
                        List.of(CommandPermissions.CONFIGURE, CommandPermissions.LIST),
                        false, false, "arena.usage", false),
                new SubcommandSpec("skill", List.of("skills"), CommandPermissions.SKILL, List.of(), false, false, null, false),
                new SubcommandSpec("party", List.of(), CommandPermissions.PLAY, List.of(), false, false, null, false),
                new SubcommandSpec("mapevent", List.of(), CommandPermissions.CONFIG, List.of(), true, false, null, false),
                new SubcommandSpec("forcestart", List.of(), CommandPermissions.FORCE_START, List.of(), false, false, "command.forcestart.usage", false),
                new SubcommandSpec("forcejoin", List.of(), null, List.of(), false, false, "command.forcejoin.usage", false),
                new SubcommandSpec("endgame", List.of(), CommandPermissions.CONFIG, List.of(), false, false, "command.endgame.usage", false),
                new SubcommandSpec("config", List.of(), CommandPermissions.CONFIG, List.of(), true, false, "config.usage", false),
                new SubcommandSpec("companion", List.of(), CommandPermissions.PLAY, List.of(), false, false, "command.companion.usage", false),
                new SubcommandSpec("boundscheck", List.of(), null, List.of(), true, true, null, true),
                new SubcommandSpec("debug", List.of(), CommandPermissions.DEBUG, List.of(), false, false, "command.debug.usage", false),
                new SubcommandSpec("increaseincome", List.of(), CommandPermissions.DEBUG, List.of(), false, false, "command.increaseincome.usage", false),
                new SubcommandSpec("help", List.of(), null, List.of(), false, false, "command.usage", false)
        ));
    }
}
