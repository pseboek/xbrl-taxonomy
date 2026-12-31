package org.esrs.pipeline;

import java.nio.file.Path;

import org.esrs.pipeline.config.PipelineConfig;
import org.esrs.pipeline.orchestration.ReportingPipelineOrchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class EsrsPipelineApplication {
    private static final Logger LOG = LoggerFactory.getLogger(EsrsPipelineApplication.class);

    private EsrsPipelineApplication() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            if (!"visualizations".equalsIgnoreCase(args[0])) {
                throw new IllegalArgumentException("Unknown command: " + args[0]
                    + ". Use visualizations or omit arguments to generate reports.");
            }
            TaxonomyVisualizationApplication.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }

        Path root = Path.of(".").toAbsolutePath().normalize();
        PipelineConfig config = PipelineConfig.load(root);
        config.validate();

        LOG.info("Starting ESRS pipeline with input={}, mapping={}, output={}, Arelle={}",
            config.inputJson(),
            config.mappingFile(),
            config.outputDir(),
            config.arelleVersion());

        ReportingPipelineOrchestrator orchestrator = new ReportingPipelineOrchestrator(config);
        ReportingPipelineOrchestrator.PipelineResult result = orchestrator.run(
            config.inputJson(),
            config.mappingFile(),
            config.templateFile(),
            config.layoutMap(),
            config.outputDir(),
            config.taxonomyRoot(),
            config.skipArelle(),
            config.failOnValidationIssues(),
            config.requireViewerPlugin()
        );

        LOG.info("XBRL: {}", result.xbrlPath());
        LOG.info("iXBRL: {}", result.ixbrlPath());
        LOG.info("Viewer: {}", result.interactiveHtmlPath());
        LOG.info("Viewer fallback used: {}", result.viewerFallbackUsed());
        if (!config.skipTaxonomyVisualization()) {
            LOG.info("Taxonomy visualization: {}", config.outputDir().resolve("taxonomy-visualization.html"));
        }
        result.validationIssues().forEach(issue ->
            LOG.info("{} {} - {}", issue.severity(), issue.code(), issue.message())
        );
    }
}
