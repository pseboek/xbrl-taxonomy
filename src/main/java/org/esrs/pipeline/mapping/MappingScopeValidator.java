package org.esrs.pipeline.mapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class MappingScopeValidator {
    private final ObjectMapper objectMapper = new ObjectMapper();

    public void validate(MappingRegistry mappingRegistry, Path layoutMapPath, Path scopeFilePath) throws IOException {
        if (scopeFilePath == null || !Files.exists(scopeFilePath)) {
            throw new IOException("Mapping scope file not found: " + scopeFilePath);
        }

        JsonNode scopeRoot = objectMapper.readTree(Files.readString(scopeFilePath, StandardCharsets.UTF_8));
        if (scopeRoot == null || !scopeRoot.isObject() || scopeRoot.isEmpty()) {
            throw new IllegalArgumentException("Expected a non-empty mapping scope: " + scopeFilePath);
        }
        for (Iterator<String> fields = scopeRoot.fieldNames(); fields.hasNext();) {
            String key = fields.next();
            if (!Set.of("minimumMappedFields", "requiredFields", "requiredTemplateFields").contains(key)) {
                throw new IllegalArgumentException("Unknown mapping scope key: " + key);
            }
        }
        Set<String> mappedFields = mappingRegistry.all().keySet();
        Set<String> layoutFields = loadLayoutFields(layoutMapPath);

        List<String> errors = new ArrayList<>();

        JsonNode minimum = scopeRoot.get("minimumMappedFields");
        if (minimum != null) {
            if (!minimum.isIntegralNumber() || !minimum.canConvertToInt() || minimum.intValue() < 0) {
                throw new IllegalArgumentException("Invalid minimumMappedFields: " + minimum);
            }
            if (mappedFields.size() < minimum.intValue()) {
                errors.add("mapped fields below minimum: " + mappedFields.size() + " < " + minimum);
            }
        }

        checkRequired(scopeRoot, "requiredFields", mappedFields, "required mapping field missing: ", errors);
        checkRequired(scopeRoot, "requiredTemplateFields", layoutFields, "required template field missing in layout map: ", errors);

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Mapping scope validation failed: " + String.join(" | ", errors));
        }
    }

    private void checkRequired(JsonNode scope, String key, Set<String> available, String message, List<String> errors) {
        JsonNode fields = scope.get(key);
        if (fields == null) {
            return;
        }
        if (!fields.isArray()) {
            throw new IllegalArgumentException(key + " must be an array");
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode field : fields) {
            if (!field.isTextual() || field.textValue().isBlank() || !seen.add(field.textValue())) {
                throw new IllegalArgumentException("Invalid or duplicate field in " + key + ": " + field);
            }
            if (!available.contains(field.textValue())) {
                errors.add(message + field.textValue());
            }
        }
    }

    private Set<String> loadLayoutFields(Path layoutMapPath) throws IOException {
        JsonNode layoutRoot = objectMapper.readTree(Files.readString(layoutMapPath, StandardCharsets.UTF_8));
        Set<String> layoutFields = new HashSet<>();
        Iterator<String> placeholders = layoutRoot.path("placeholders").fieldNames();
        while (placeholders.hasNext()) {
            String placeholder = placeholders.next();
            layoutFields.add(layoutRoot.path("placeholders").path(placeholder).asText());
        }
        return layoutFields;
    }
}
