package io.github.pako25.towerWars.application.command;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Pure metadata for one {@code /towerwars} subcommand.
 *
 * <p>Used for permission checks, console/player gating, Tab completion and
 * help/usage consistency tests. No Bukkit types so the whole command matrix
 * can be verified on the plain JVM test runner.</p>
 *
 * @param name          canonical lowercase subcommand name
 * @param aliases       alternative names (e.g. {@code skills} for {@code skill})
 * @param permission    required permission, or null when no permission gate applies
 * @param anyPermissions when non-empty, at least one of these permissions is required
 * @param allowConsole  true when the console may invoke this subcommand
 * @param consoleOnly   true when players must be rejected even with permissions
 * @param usageKey      language commands file key for the usage line, or null
 * @param hidden        true for diagnostic commands omitted from the help listing
 */
public record SubcommandSpec(String name, List<String> aliases, String permission,
                             List<String> anyPermissions,
                             boolean allowConsole, boolean consoleOnly, String usageKey, boolean hidden) {

    public SubcommandSpec {
        if (name == null || name.isBlank() || !name.equals(name.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Subcommand name must be a non-blank lowercase string");
        }
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
        anyPermissions = anyPermissions == null ? List.of() : List.copyOf(anyPermissions);
        for (String alias : aliases) {
            if (alias == null || !alias.equals(alias.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Aliases must be lowercase: " + alias);
            }
        }
    }

    public static SubcommandSpec of(String name, String permission, boolean allowConsole, String usageKey) {
        return new SubcommandSpec(name, List.of(), permission, List.of(), allowConsole, false, usageKey, false);
    }

    public boolean matches(String token) {
        if (token == null) return false;
        String normalized = token.toLowerCase(Locale.ROOT);
        return name.equals(normalized) || aliases.contains(normalized);
    }

    public boolean allowedFor(Predicate<String> hasPermission) {
        if (permission != null && (hasPermission == null || !hasPermission.test(permission))) return false;
        if (anyPermissions.isEmpty()) return true;
        if (hasPermission == null) return false;
        for (String candidate : anyPermissions) {
            if (hasPermission.test(candidate)) return true;
        }
        return false;
    }
}
