package org.esrs.pipeline.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

public record DisclosureFact(String field,
                             String value,
                             List<DimensionSelection> dimensions,
                             String unitOverride,
                             Integer decimalsOverride,
                             @JsonInclude(JsonInclude.Include.NON_NULL) ReportingPeriod period) {
    public DisclosureFact(String field, String value, List<DimensionSelection> dimensions,
                          String unitOverride, Integer decimalsOverride) {
        this(field, value, dimensions, unitOverride, decimalsOverride, null);
    }
}
