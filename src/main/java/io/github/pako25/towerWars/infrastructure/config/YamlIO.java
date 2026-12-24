package io.github.pako25.towerWars.infrastructure.config;

import io.github.pako25.towerWars.util.SettingValues;
import io.github.pako25.towerWars.util.SettingsYamlEditor;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java YAML helpers for the configuration engine.
 *
 * <p>Parsing uses SnakeYAML's safe constructor with duplicate keys disabled, so
 * syntax errors are never mistaken for an empty configuration. Writing patches
 * only the affected lines through {@link SettingsYamlEditor}, preserving header
 * comments, inline comments, indentation and the original line ending (LF or
 * CRLF). Completed documents are written to a temporary sibling file and moved
 * over the target atomically.</p>
 */
public final class YamlIO {

    /** Thrown on malformed or duplicate-key YAML; carries {@link #ERROR_BAD_YAML}. */
    public static final class YamlParseException extends RuntimeException {
        public static final String ERROR_BAD_YAML = "bad-yaml";

        public YamlParseException(String message, Throwable cause) {
            super(message, cause);
        }

        public String code() {
            return ERROR_BAD_YAML;
        }
    }

    private static final DateTimeFormatter BACKUP_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private YamlIO() {
    }

    /** Parses YAML text into a flat dotted-key → value map (lists kept intact). */
    public static Map<String, Object> parseFlat(String text) {
        if (text == null) return Map.of();
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(100);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        Object root;
        try (StringReader reader = new StringReader(text)) {
            root = yaml.load(reader);
        } catch (YAMLException e) {
            throw new YamlParseException("YAML syntax error: " + firstLine(e.getMessage()), e);
        }
        if (root == null) return Map.of();
        Map<String, Object> flat = new LinkedHashMap<>();
        flattenInto("", root, flat);
        return Collections.unmodifiableMap(flat);
    }

    private static void flattenInto(String prefix, Object node, Map<String, Object> out) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = prefix.isEmpty() ? String.valueOf(entry.getKey())
                        : prefix + "." + entry.getKey();
                Object value = entry.getValue();
                if (value instanceof Map<?, ?> nested) {
                    flattenInto(key, nested, out);
                } else if (value != null) {
                    out.put(key, freezeLeaf(value));
                }
            }
        } else if (!prefix.isEmpty() && node != null) {
            out.put(prefix, freezeLeaf(node));
        }
    }

    private static Object freezeLeaf(Object value) {
        if (value instanceof List<?> list) {
            List<String> items = new ArrayList<>(list.size());
            for (Object element : list) {
                if (element != null) items.add(String.valueOf(element));
            }
            return List.copyOf(items);
        }
        return ConfigFieldSpec.freeze(value);
    }

    private static String firstLine(String message) {
        if (message == null) return "unknown error";
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline);
    }

    /** Renders a scalar (or small string list) as a safe YAML value for {@code key: value}. */
    public static String renderScalar(Object value) {
        if (value instanceof Double d && !Double.isFinite(d)) {
            throw new IllegalArgumentException("non-finite-number");
        }
        if (value instanceof Float f && !Double.isFinite(f)) {
            throw new IllegalArgumentException("non-finite-number");
        }
        if (value instanceof List<?> list) {
            StringBuilder out = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) out.append(", ");
                out.append(SettingValues.quote(String.valueOf(list.get(i))));
            }
            return out.append(']').toString();
        }
        return SettingValues.format(value);
    }

    /** Splits text into lines without their terminators. */
    public static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                lines.add(text.substring(start, i));
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                start = i + 1;
            }
        }
        if (start < text.length() || lines.isEmpty()) lines.add(text.substring(start));
        return lines;
    }

    public static String detectLineEnding(String text) {
        return text.contains("\r\n") ? "\r\n" : "\n";
    }

    /** Joins lines with the detected line ending, preserving a trailing newline if present. */
    public static String joinLines(List<String> lines, String eol, boolean trailingNewline) {
        return String.join(eol, lines) + (trailingNewline && !lines.isEmpty() ? eol : "");
    }

    /**
     * Patches scalar lines in place, deleting {@code removals} and upserting
     * {@code scalarUpserts}, while keeping comments and line endings.
     */
    public static String patchText(String text, Map<String, String> scalarUpserts, Set<String> removals) {
        String eol = detectLineEnding(text);
        boolean trailing = text.endsWith("\n") || text.endsWith("\r");
        List<String> lines = splitLines(text);

        if (!removals.isEmpty()) {
            List<Integer> removeIndices = new ArrayList<>();
            List<LineNode> nodes = parseNodes(lines);
            for (LineNode node : nodes) {
                if (!node.section && removals.contains(node.path)) removeIndices.add(node.index);
            }
            removeIndices.sort(Collections.reverseOrder());
            for (int index : removeIndices) lines.remove(index);
        }
        for (Map.Entry<String, String> entry : scalarUpserts.entrySet()) {
            lines = SettingsYamlEditor.upsertScalar(lines, entry.getKey(), entry.getValue());
        }
        return joinLines(lines, eol, trailing);
    }

    /** Locates the dotted path of every non-comment YAML line. */
    public static List<LineNode> parseNodes(List<String> lines) {
        List<LineNode> nodes = new ArrayList<>();
        List<Section> stack = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String stripped = line.strip();
            if (stripped.isEmpty() || stripped.startsWith("#")) continue;
            int indent = line.length() - line.stripLeading().length();
            while (!stack.isEmpty() && stack.get(stack.size() - 1).indent >= indent) {
                stack.remove(stack.size() - 1);
            }
            int colon = stripped.indexOf(':');
            if (colon <= 0) continue;
            String name = stripped.substring(0, colon).trim();
            String remainder = stripped.substring(colon + 1).trim();
            boolean section = remainder.isEmpty() || remainder.startsWith("#");
            StringBuilder path = new StringBuilder();
            for (Section parent : stack) path.append(parent.name).append('.');
            path.append(name);
            nodes.add(new LineNode(i, indent, path.toString(), section));
            if (section) stack.add(new Section(indent, name));
        }
        return nodes;
    }

    /** One parsed YAML line: its index, indent, dotted path and section flag. */
    public record LineNode(int index, int indent, String path, boolean section) {
    }

    private record Section(int indent, String name) {
    }

    /** Creates a timestamped backup copy of {@code source} inside {@code backupRoot}. */
    public static Path backup(Path source, Path backupRoot) throws IOException {
        String stamp = LocalDateTime.now().format(BACKUP_STAMP);
        Path destination = backupRoot.resolve(stamp).resolve(source.getFileName().toString());
        Files.createDirectories(destination.getParent());
        try {
            Files.copy(source, destination, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.COPY_ATTRIBUTES);
        } catch (UnsupportedOperationException e) {
            Files.copy(source, destination, StandardCopyOption.REPLACE_EXISTING);
        }
        return destination;
    }

    /** Writes UTF-8 text atomically via a temporary sibling file. */
    public static void atomicWrite(Path target, String text) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, ".tw-config-", ".tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
