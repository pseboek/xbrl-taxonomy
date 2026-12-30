package org.esrs.pipeline.api;

import org.esrs.pipeline.model.ReportEnvelope;

/** Maps application-specific data to the report model before schema validation. */
@FunctionalInterface
public interface ReportAdapter<T> {
    ReportEnvelope adapt(T source);
}
