package io.github.pako25.towerWars.contract;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Locates the bundled resources without starting Bukkit.
 *
 * <p>The Gradle {@code pluginTest} task passes the absolute source directory via
 * the {@code towerwars.resourcesDir} system property. When the tests are run by
 * another runner the classpath copy of {@code settings.yml} is used, and as a
 * last resort the conventional {@code src/main/resources} path is tried.</p>
 */
public final class ResourceTree {

    private static final Path ROOT = locate();

    private ResourceTree() {
    }

    public static Path root() {
        return ROOT;
    }

    public static List<Path> yamlFiles() throws IOException {
        try (Stream<Path> paths = Files.walk(ROOT)) {
            return paths.filter(Files::isRegularFile)
                    .filter(ResourceTree::isYaml)
                    .sorted(Comparator.comparing(Path::toString))
                    .collect(Collectors.toList());
        }
    }

    public static List<Path> languageFiles(String language) throws IOException {
        Path languageRoot = ROOT.resolve("lang").resolve(language);
        if (!Files.isDirectory(languageRoot)) {
            throw new IllegalStateException("language directory not found: " + languageRoot);
        }
        try (Stream<Path> paths = Files.list(languageRoot)) {
            return paths.filter(Files::isRegularFile)
                    .filter(ResourceTree::isYaml)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .collect(Collectors.toList());
        }
    }

    public static Path resource(String name) {
        return ROOT.resolve(name);
    }

    private static boolean isYaml(Path path) {
        String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".yml") || name.endsWith(".yaml");
    }

    private static Path locate() {
        String configured = System.getProperty("towerwars.resourcesDir");
        if (configured != null && !configured.isBlank()) {
            Path candidate = Path.of(configured).toAbsolutePath().normalize();
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }

        URL marker = ResourceTree.class.getClassLoader().getResource("settings.yml");
        if (marker != null && "file".equals(marker.getProtocol())) {
            try {
                return Path.of(marker.toURI()).getParent().toAbsolutePath().normalize();
            } catch (URISyntaxException ignored) {
                // Fall through to the source-tree fallback.
            }
        }

        Path fallback = Path.of("src", "main", "resources").toAbsolutePath().normalize();
        if (Files.isDirectory(fallback)) {
            return fallback;
        }
        throw new IllegalStateException("Cannot locate src/main/resources (and towerwars.resourcesDir is not set)");
    }
}
