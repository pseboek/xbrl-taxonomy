package org.esrs.pipeline.xbrl.context;

import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.esrs.pipeline.model.DimensionSelection;

public record ContextKey(String entityScheme,
                         String entityIdentifier,
                         LocalDate startDate,
                         LocalDate endDate,
                         boolean instant,
                         Map<String, String> dimensions,
                         Map<String, DimensionSelection> typedDimensions) {
    public ContextKey(String entityScheme, String entityIdentifier, LocalDate startDate, LocalDate endDate,
                      boolean instant, Map<String, String> dimensions) {
        this(entityScheme, entityIdentifier, startDate, endDate, instant, dimensions, Map.of());
    }

    public ContextKey {
        if (instant) {
            startDate = endDate;
        }
        dimensions = Collections.unmodifiableMap(new LinkedHashMap<>(dimensions));
        typedDimensions = Collections.unmodifiableMap(new LinkedHashMap<>(typedDimensions));
        for (var entry : typedDimensions.entrySet()) {
            DimensionSelection selection = entry.getValue();
            if (selection.typedDomainQname() == null || !selection.axisQname().equals(entry.getKey())
                    || dimensions.containsKey(entry.getKey())) {
                throw new IllegalArgumentException("Invalid typed axis: " + entry.getKey());
            }
            selection.validateFact();
        }
    }

    public boolean hasDimensions() {
        return !dimensions.isEmpty() || !typedDimensions.isEmpty();
    }
}
