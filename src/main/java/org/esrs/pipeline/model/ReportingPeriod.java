package org.esrs.pipeline.model;

import java.time.LocalDate;

public record ReportingPeriod(LocalDate startDate, LocalDate endDate, boolean instant) {
    public ReportingPeriod {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Reporting period requires startDate <= endDate");
        }
    }
}
