package io.github.pako25.towerWars.contract;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small SnakeYAML helpers shared by the configuration and language contract tests. */
public final class YamlTestSupport {

    private YamlTestSupport() {
    }

    public static Object load(Path file) throws IOException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(100);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return yaml.load(reader);
        }
    }

    public static Map<String, Object> loadMap(Path file) throws IOException {
        Object value = load(file);
        return asMap(value, file.toString());
    }

    public static Map<String, Object> asMap(Object value, String label) {
        if (!(value instanceof Map)) {
            throw new AssertionError("expected a YAML mapping at " + label + " but got "
                    + (value == null ? "null" : value.getClass().getSimpleName()));
        }
        // SnakeYAML turns unquoted numeric keys such as tower level `1:` into
        // Integer keys, so normalise every key to its string form.
        Map<String, Object> normalised = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
            normalised.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return normalised;
    }

    /** Flattens nested mappings into dotted keys; language files already use flat dotted keys. */
    public static Map<String, Object> flatten(Map<String, Object> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        flattenInto("", map, result);
        return result;
    }

    private static void flattenInto(String prefix, Map<String, Object> map, Map<String, Object> result) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (entry.getValue() instanceof Map) {
                flattenInto(key, asMap(entry.getValue(), key), result);
            } else {
                result.put(key, entry.getValue());
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asList(Object value, String label) {
        if (!(value instanceof List)) {
            throw new AssertionError("expected a YAML list at " + label + " but got "
                    + (value == null ? "null" : value.getClass().getSimpleName()));
        }
        return (List<Object>) value;
    }
}
