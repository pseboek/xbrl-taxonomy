package org.esrs.pipeline.api;

import java.io.IOException;
import java.util.Objects;

import org.esrs.pipeline.config.PipelineConfig;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.orchestration.ReportingPipelineOrchestrator;
import org.esrs.pipeline.orchestration.ReportingPipelineOrchestrator.PipelineResult;

/** Writes reports to the configured output directory without reading the JSON input path. */
public final class ReportGenerator {
    private final ReportingPipelineOrchestrator pipeline;

    public ReportGenerator(PipelineConfig config) {
        this(config, null);
    }

    public ReportGenerator(PipelineConfig config, CorporateDesign design) {
        pipeline = new ReportingPipelineOrchestrator(Objects.requireNonNull(config, "config"), design);
    }

    public PipelineResult generate(ReportEnvelope report) throws IOException, InterruptedException {
        return pipeline.run(report);
    }

    public <T> PipelineResult generate(T source, ReportAdapter<? super T> adapter)
            throws IOException, InterruptedException {
        Objects.requireNonNull(adapter, "adapter");
        return generate(adapter.adapt(Objects.requireNonNull(source, "source")));
    }
}
