package io.github.pako25.towerWars.contract;

import io.github.pako25.towerWars.application.command.CommandPermissions;
import io.github.pako25.towerWars.application.command.SubcommandRegistry;
import io.github.pako25.towerWars.application.command.SubcommandSpec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Keeps {@code plugin.yml}, README, language help and {@link SubcommandRegistry}
 * in sync so command paths and permissions cannot drift again.
 */
class CommandRegistryContractTest {

    private static final String[] LOCALES = {"en", "zh_cn"};

    @Test
    void pluginYamlPermissionsMatchTheSingleSourceOfTruth() throws IOException {
        Map<String, Object> pluginYaml = YamlTestSupport.loadMap(ResourceTree.resource("plugin.yml"));
        Map<String, Object> permissions = YamlTestSupport.asMap(pluginYaml.get("permissions"), "permissions");
        assertEquals(Set.copyOf(CommandPermissions.ALL), permissions.keySet());
        assertEquals(CommandPermissions.ALL.size(), new HashSet<>(CommandPermissions.ALL).size());
    }

    @Test
    void registryNamesAndAliasesAreUniqueAndLowercase() {
        SubcommandRegistry registry = SubcommandRegistry.defaults();
        assertEquals(15, registry.all().size());
        for (SubcommandSpec spec : registry.all()) {
            assertEquals(spec.name(), spec.name().toLowerCase(java.util.Locale.ROOT));
            assertEquals(spec.name(), registry.resolve(spec.name().toUpperCase(java.util.Locale.ROOT)).name());
            for (String alias : spec.aliases()) {
                assertSame(spec, registry.resolve(alias), "alias " + alias);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> SubcommandRegistry.defaults().register(
                new SubcommandSpec("join", List.of(), null, List.of(), false, false, null, false)));
    }

    @Test
    void arenaConfigurePathIsConsistentAcrossDocsPluginYamlAndHelp() throws IOException {
        Map<String, Object> pluginYaml = YamlTestSupport.loadMap(ResourceTree.resource("plugin.yml"));
        Map<String, Object> permissions = YamlTestSupport.asMap(pluginYaml.get("permissions"), "permissions");
        String configureDescription = String.valueOf(
                YamlTestSupport.asMap(permissions.get(CommandPermissions.CONFIGURE), "configure").get("description"));
        assertTrue(configureDescription.contains("/towerwars arena configure"),
                "plugin.yml description must use the real subcommand path");
        assertFalse(configureDescription.contains("/towerwars configure "),
                "plugin.yml must not advertise the legacy /towerwars configure path");

        for (String name : new String[]{"README.md", "README_CN.md"}) {
            String text = Files.readString(ResourceTree.root().getParent().getParent().getParent().resolve(name));
            assertTrue(text.contains("/towerwars arena configure <arena>"), name + " must use the real path");
            assertFalse(text.contains("`/towerwars configure <arena>`"), name + " must not use the legacy path");
        }
        for (String locale : LOCALES) {
            Map<String, Object> commands = YamlTestSupport.loadMap(
                    ResourceTree.resource("lang/" + locale + "/commands.yml"));
            List<Object> help = YamlTestSupport.asList(commands.get("command.help"), "command.help");
            String joined = String.join("\n", help.stream().map(String::valueOf).toList());
            assertTrue(joined.contains("/{0} arena configure"), locale + " help must mention arena configure");
            assertFalse(joined.contains("/{0} configure "), locale + " help must not use the legacy path");
        }
    }

    @Test
    void consoleAndPlayerPermissionMatrixMatchesRegistry() {
        SubcommandRegistry registry = SubcommandRegistry.defaults();
        Set<String> all = Set.copyOf(CommandPermissions.ALL);
        assertTrue(registry.canExecute(registry.resolve("config"), true, all::contains));
        assertTrue(registry.canExecute(registry.resolve("boundscheck"), true, id -> false));
        assertTrue(registry.canExecute(registry.resolve("mapevent"), true, all::contains));
        assertFalse(registry.canExecute(registry.resolve("join"), true, all::contains));
        assertFalse(registry.canExecute(registry.resolve("help"), true, all::contains));
        assertFalse(registry.canExecute(registry.resolve("boundscheck"), false, all::contains),
                "boundscheck is console-only");

        assertTrue(registry.canExecute(registry.resolve("join"), false, all::contains));
        assertFalse(registry.canExecute(registry.resolve("join"), false, id -> false));
        assertTrue(registry.canExecute(registry.resolve("arena"), false, Set.of(CommandPermissions.LIST)::contains));
        assertTrue(registry.canExecute(registry.resolve("arena"), false, Set.of(CommandPermissions.CONFIGURE)::contains));
        assertFalse(registry.canExecute(registry.resolve("arena"), false, Set.of(CommandPermissions.PLAY)::contains));
        assertFalse(registry.canExecute(registry.resolve("endgame"), false, Set.of(CommandPermissions.PLAY)::contains));
    }

    @Test
    void tabCompletionRespectsPermissionAndConsoleGate() {
        SubcommandRegistry registry = SubcommandRegistry.defaults();
        List<String> consoleVisible = registry.tabComplete("", id -> true, true);
        assertEquals(List.of("mapevent", "config"), consoleVisible);

        List<String> playerVisible = registry.visibleTo(id -> true, false);
        assertTrue(playerVisible.contains("arena"));
        assertTrue(playerVisible.contains("join"));
        assertTrue(playerVisible.contains("help"));
        assertFalse(playerVisible.contains("boundscheck"), "diagnostic console command is hidden from player Tab");

        List<String> restricted = registry.visibleTo(Set.of(CommandPermissions.PLAY)::contains, false);
        assertTrue(restricted.contains("join"));
        assertTrue(restricted.contains("leave"));
        assertTrue(restricted.contains("party"));
        assertFalse(restricted.contains("config"));
        assertFalse(restricted.contains("endgame"));
        assertFalse(restricted.contains("arena"));
    }
}
