package org.esrs.pipeline.mapping;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import org.esrs.pipeline.validation.InputSchema;

public record LayoutSnapshot(Map<String, String> placeholderMappings, Map<String, FactFormat> formats,
                             Map<String, String> analysisEnumLabels) {
    public record FactFormat(String format, int scale, boolean percentage, boolean zeroAsDash) {
    }

    public LayoutSnapshot(Map<String, String> placeholderMappings) {
        this(placeholderMappings, Map.of(), Map.of());
    }

    public LayoutSnapshot {
        placeholderMappings = Collections.unmodifiableMap(new TreeMap<>(placeholderMappings));
        formats = Map.copyOf(formats);
        analysisEnumLabels = Map.copyOf(analysisEnumLabels);
    }

    public static LayoutSnapshot fromPath(Path path) throws IOException {
        JsonNode root = InputSchema.LAYOUT.read(path);
        Map<String, FactFormat> formats = new TreeMap<>();
        root.path("formats").fields().forEachRemaining(entry -> {
            JsonNode options = entry.getValue();
            formats.put(entry.getKey(), new FactFormat(options.get("format").textValue(),
                options.path("scale").asInt(), options.path("percentage").asBoolean(),
                options.path("zeroAsDash").asBoolean()));
        });
        return new LayoutSnapshot(strings(root.get("placeholders")), formats, strings(root.path("analysisEnumLabels")));
    }

    private static Map<String, String> strings(JsonNode node) {
        Map<String, String> values = new TreeMap<>();
        node.fields().forEachRemaining(entry -> values.put(entry.getKey(), entry.getValue().textValue()));
        return values;
    }
}
