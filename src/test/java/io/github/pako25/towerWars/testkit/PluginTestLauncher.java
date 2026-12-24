package io.github.pako25.towerWars.testkit;

import org.junit.platform.engine.DiscoverySelector;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Minimal JUnit Platform launcher used by the Gradle {@code pluginTest} task.
 *
 * <p>The Gradle {@code Test} task cannot execute tests in this workspace because
 * its worker classpath is passed through an {@code @argfile} written in the
 * platform charset, which mangles the non-ASCII checkout path. A {@link
 * java.util.concurrent.Executor} based JavaExec task starts a normal JVM with a
 * plain {@code -classpath} argument instead, so this class simply discovers the
 * compiled {@code *Test} classes and drives the launcher API directly.</p>
 *
 * <p>Usage: {@code PluginTestLauncher <test-classes-directory> [class-name ...]}.
 * With no explicit class names every {@code *Test.class} below the directory is
 * run.</p>
 */
public final class PluginTestLauncher {

    private PluginTestLauncher() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("usage: PluginTestLauncher <test-classes-directory> [class-name ...]");
            System.exit(2);
        }

        Path classesDir = Path.of(args[0]).toAbsolutePath().normalize();
        if (!Files.isDirectory(classesDir)) {
            System.err.println("test classes directory not found: " + classesDir);
            System.exit(2);
        }

        List<String> classNames = args.length > 1
                ? List.of(args).subList(1, args.length)
                : discoverTestClasses(classesDir);

        if (classNames.isEmpty()) {
            System.err.println("no *Test classes found below " + classesDir);
            System.exit(2);
        }

        List<DiscoverySelector> selectors = new ArrayList<>();
        for (String className : classNames) {
            // Load eagerly: a missing dependency must fail the run instead of being
            // silently reported as zero tests.
            Class<?> testClass = Class.forName(className);
            selectors.add(DiscoverySelectors.selectClass(testClass));
        }

        LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectors)
                .build();
        Launcher launcher = LauncherFactory.create();
        SummaryGeneratingListener listener = new SummaryGeneratingListener();
        launcher.execute(request, listener);

        TestExecutionSummary summary = listener.getSummary();
        PrintWriter out = new PrintWriter(System.out, true);
        out.println("[pluginTest] test classes: " + classNames.size());
        summary.printTo(out);
        summary.printFailuresTo(out);
        out.flush();

        long failures = summary.getTotalFailureCount();
        System.exit(failures > 0 ? 1 : 0);
    }

    private static List<String> discoverTestClasses(Path classesDir) throws IOException {
        List<String> names = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(classesDir)) {
            paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .filter(path -> !path.getFileName().toString().contains("$"))
                    .map(path -> classesDir.relativize(path).toString())
                    .map(relative -> relative.replace('\\', '.').replace('/', '.'))
                    .map(relative -> relative.substring(0, relative.length() - ".class".length()))
                    .filter(name -> name.endsWith("Test"))
                    .sorted(Comparator.naturalOrder())
                    .forEach(names::add);
        }
        return names;
    }
}