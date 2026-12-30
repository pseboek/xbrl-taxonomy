package org.esrs.pipeline.mapping;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.esrs.pipeline.validation.InputSchema;

public class MappingScopeValidator {
    public void validate(MappingRegistry mappingRegistry, Path layoutMapPath, Path scopeFilePath) throws IOException {
        validate(mappingRegistry, LayoutSnapshot.fromPath(layoutMapPath), scopeFilePath);
    }

    public void validate(MappingRegistry mappingRegistry, LayoutSnapshot layout, Path scopeFilePath) throws IOException {
        if (scopeFilePath == null || !Files.exists(scopeFilePath)) {
            throw new IOException("Mapping scope file not found: " + scopeFilePath);
        }

        JsonNode scopeRoot = InputSchema.SCOPE.read(scopeFilePath);
        Set<String> mappedFields = mappingRegistry.all().keySet();
        Set<String> layoutFields = Set.copyOf(layout.placeholderMappings().values());

        List<String> errors = new ArrayList<>();

        JsonNode minimum = scopeRoot.get("minimumMappedFields");
        if (minimum != null && mappedFields.size() < minimum.intValue()) {
            errors.add("mapped fields below minimum: " + mappedFields.size() + " < " + minimum);
        }

        checkRequired(scopeRoot, "requiredFields", mappedFields, "required mapping field missing: ", errors);
        checkRequired(scopeRoot, "requiredTemplateFields", layoutFields, "required template field missing in layout map: ", errors);

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Mapping scope validation failed for " + scopeFilePath + ": "
                + String.join(" | ", errors));
        }
    }

    private void checkRequired(JsonNode scope, String key, Set<String> available, String message, List<String> errors) {
        for (JsonNode field : scope.path(key)) {
            if (!available.contains(field.textValue())) {
                errors.add(message + field.textValue());
            }
        }
    }
}
