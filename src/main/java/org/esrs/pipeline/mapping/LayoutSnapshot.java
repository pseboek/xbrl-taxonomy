package org.esrs.pipeline.mapping;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import org.esrs.pipeline.validation.InputSchema;

public record LayoutSnapshot(Map<String, String> placeholderMappings) {
    public LayoutSnapshot {
        placeholderMappings = Collections.unmodifiableMap(new TreeMap<>(placeholderMappings));
    }

    public static LayoutSnapshot fromPath(Path path) throws IOException {
        Map<String, String> placeholders = new TreeMap<>();
        InputSchema.LAYOUT.read(path).get("placeholders").fields()
            .forEachRemaining(entry -> placeholders.put(entry.getKey(), entry.getValue().textValue()));
        return new LayoutSnapshot(placeholders);
    }
}
