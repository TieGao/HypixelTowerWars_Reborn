package io.github.pako25.towerWars.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Line oriented patcher for {@code settings.yml}.
 *
 * <p>Rather than re-serialising the whole file (which would erase the comments
 * and formatting that make the shipped YAML readable), this helper replaces
 * only the affected scalar line. When the key is not present in the file yet
 * (for example after a plugin upgrade added a new default), it is inserted at
 * the correct nesting level instead of appending a flat
 * {@code "game.lives: 30"} line at the end of the document.</p>
 *
 * <p>Pure Java, no Bukkit types, unit-testable.</p>
 */
public final class SettingsYamlEditor {

    private SettingsYamlEditor() {
    }

    private record Node(int index, int indent, String path, String name, boolean section) {
    }

    private record Section(int indent, String name) {
    }

    /**
     * Returns a copy of {@code lines} with {@code key} set to the already
     * rendered scalar {@code renderedValue}.
     *
     * @throws IllegalArgumentException when {@code key} is blank
     */
    public static List<String> upsertScalar(List<String> lines, String key, String renderedValue) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        List<String> result = new ArrayList<>(lines);
        List<Node> nodes = parse(result);

        Node existing = null;
        for (Node node : nodes) {
            if (!node.section && node.path.equals(key)) {
                existing = node;
                break;
            }
        }
        if (existing != null) {
            replace(result, existing, renderedValue);
        } else {
            insert(result, key, renderedValue);
        }
        return result;
    }

    private static void replace(List<String> lines, Node node, String renderedValue) {
        String line = lines.get(node.index);
        int indentChars = line.length() - line.stripLeading().length();
        int colon = line.indexOf(':', indentChars);
        if (colon < 0) colon = line.indexOf(':');
        String comment = inlineComment(line.substring(colon + 1));
        StringBuilder replacement = new StringBuilder(line.substring(0, colon + 1))
                .append(' ').append(renderedValue);
        if (comment != null) replacement.append(' ').append(comment);
        lines.set(node.index, replacement.toString());
    }

    private static void insert(List<String> lines, String key, String renderedValue) {
        List<Node> nodes = parse(lines);
        int lastDot = key.lastIndexOf('.');
        String leafName = lastDot < 0 ? key : key.substring(lastDot + 1);
        String parentPath = lastDot < 0 ? "" : key.substring(0, lastDot);

        Node anchor = null;
        String anchorPath = "";
        while (!parentPath.isEmpty()) {
            anchor = findSection(nodes, parentPath);
            if (anchor != null) {
                anchorPath = anchor.path;
                break;
            }
            int dot = parentPath.lastIndexOf('.');
            parentPath = dot < 0 ? "" : parentPath.substring(0, dot);
        }

        String relative = anchorPath.isEmpty() ? key : key.substring(anchorPath.length() + 1);
        String[] parts = relative.split("\\.");

        int insertIndex;
        int indent;
        if (anchor == null) {
            insertIndex = lines.size();
            indent = 0;
        } else {
            insertIndex = blockEnd(lines, anchor.index, anchor.indent);
            indent = anchor.indent + 2;
        }

        List<String> block = new ArrayList<>();
        for (int i = 0; i < parts.length - 1; i++) {
            block.add(" ".repeat(indent) + parts[i] + ":");
            indent += 2;
        }
        block.add(" ".repeat(indent) + leafName + ": " + renderedValue);
        lines.addAll(insertIndex, block);
    }

    private static Node findSection(List<Node> nodes, String path) {
        for (Node node : nodes) {
            if (node.section && node.path.equals(path)) return node;
        }
        return null;
    }

    /**
     * Index just after the last content line that belongs to the block opened
     * by {@code anchorIndex}. Blank lines and comments inside the block are
     * treated as part of it; the first non-blank line at the anchor's indent
     * (or lower) terminates it.
     */
    private static int blockEnd(List<String> lines, int anchorIndex, int anchorIndent) {
        int index = anchorIndex + 1;
        while (index < lines.size()) {
            String line = lines.get(index);
            String stripped = line.strip();
            if (!stripped.isEmpty() && !stripped.startsWith("#")) {
                int indent = line.length() - line.stripLeading().length();
                if (indent <= anchorIndent) break;
            }
            index++;
        }
        return index;
    }

    private static List<Node> parse(List<String> lines) {
        List<Node> nodes = new ArrayList<>();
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
            for (Section parent : stack) {
                path.append(parent.name).append('.');
            }
            path.append(name);
            nodes.add(new Node(i, indent, path.toString(), name, section));
            if (section) stack.add(new Section(indent, name));
        }
        return nodes;
    }

    /**
     * Extracts an inline comment from the text after a colon, ignoring '#' that
     * appears inside a quoted scalar. Returns {@code null} when there is none.
     */
    static String inlineComment(String afterColon) {
        boolean singleQuoted = false;
        boolean doubleQuoted = false;
        for (int i = 0; i < afterColon.length(); i++) {
            char c = afterColon.charAt(i);
            if (doubleQuoted) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    doubleQuoted = false;
                }
            } else if (singleQuoted) {
                if (c == '\'') singleQuoted = false;
            } else if (c == '"') {
                doubleQuoted = true;
            } else if (c == '\'') {
                singleQuoted = true;
            } else if (c == '#' && (i == 0 || Character.isWhitespace(afterColon.charAt(i - 1)))) {
                return afterColon.substring(i).stripTrailing();
            }
        }
        return null;
    }
}
