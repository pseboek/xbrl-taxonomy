package org.esrs.pipeline.xbrl.context;

import java.util.LinkedHashMap;
import java.util.Map;

import org.esrs.pipeline.mapping.MappingEntry;
import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.model.DimensionSelection;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingPeriod;

public class ContextBuilder {

    public ContextBuildResult build(ReportEnvelope envelope, MappingRegistry mappingRegistry) {
        Map<ContextKey, String> contextIds = new LinkedHashMap<>();
        Map<String, String> fieldContextRef = new LinkedHashMap<>();

        int seq = 1;
        for (DisclosureFact fact : envelope.facts()) {
            MappingEntry mappingEntry = mappingRegistry.getRequired(fact.field());
            ContextKey key = buildKey(envelope, fact, mappingEntry);
            String contextId = contextIds.computeIfAbsent(key, k -> "c" + contextIds.size() + 1);
            fieldContextRef.put(fact.field() + "#" + seq, contextId);
            seq++;
        }

        return new ContextBuildResult(contextIds, fieldContextRef);
    }

    private ContextKey buildKey(ReportEnvelope envelope,
                                DisclosureFact fact,
                                MappingEntry mappingEntry) {
        Map<String, String> dims = new LinkedHashMap<>();
        Map<String, DimensionSelection> typed = new LinkedHashMap<>();
        if (fact.dimensions() != null) {
            for (DimensionSelection d : fact.dimensions()) {
                if (dims.containsKey(d.axisQname()) || typed.containsKey(d.axisQname())) {
                    throw new IllegalArgumentException("Repeated dimension axis: " + d.axisQname());
                }
                if (d.typedDomainQname() == null) {
                    dims.put(d.axisQname(), d.memberQname());
                } else {
                    typed.put(d.axisQname(), d);
                }
            }
        }

        ReportingPeriod period = fact.period() == null ? envelope.period() : fact.period();
        boolean instant = period.instant();
        if (mappingEntry.period() != null && !mappingEntry.period().isBlank()) {
            instant = "instant".equalsIgnoreCase(mappingEntry.period());
            if (fact.period() != null && instant != period.instant()) {
                throw new IllegalArgumentException("Period type mismatch for field: " + fact.field());
            }
        }

        return new ContextKey(
            envelope.entity().scheme(),
            envelope.entity().identifier(),
            period.startDate(),
            period.endDate(),
            instant,
            dims,
            typed
        );
    }

    public record ContextBuildResult(Map<ContextKey, String> contexts, Map<String, String> fieldOccurrenceContext) {
    }
}
