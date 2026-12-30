package org.esrs.pipeline.orchestration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.esrs.pipeline.api.ApiIngestionService;
import org.esrs.pipeline.api.CorporateDesign;
import org.esrs.pipeline.config.PipelineConfig;
import org.esrs.pipeline.ixbrl.embedding.IxbrlEmbeddingService;
import org.esrs.pipeline.ixbrl.template.IxbrlTemplateRenderer;
import org.esrs.pipeline.ixbrl.viewer.IxbrlViewerExporter;
import org.esrs.pipeline.mapping.LayoutSnapshot;
import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.mapping.MappingScopeValidator;
import org.esrs.pipeline.mapping.MappingTaxonomyValidator;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ValidationIssue;
import org.esrs.pipeline.validation.arelle.ArelleValidator;
import org.esrs.pipeline.visualization.TaxonomyVisualizationExporter;
import org.esrs.pipeline.xbrl.context.ContextBuilder;
import org.esrs.pipeline.xbrl.fact.FactBuilder;
import org.esrs.pipeline.xbrl.serializer.XbrlInstanceWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReportingPipelineOrchestrator {
    private static final Logger LOG = LoggerFactory.getLogger(ReportingPipelineOrchestrator.class);
    private static final Pattern TARGET_NAMESPACE_PATTERN = Pattern.compile(
        "\\btargetNamespace=\"([^\"]+)\""
    );

    private final ApiIngestionService ingestionService;
    private final ContextBuilder contextBuilder;
    private final FactBuilder factBuilder;
    private final XbrlInstanceWriter xbrlInstanceWriter;
    private final IxbrlTemplateRenderer templateRenderer;
    private final IxbrlEmbeddingService embeddingService;
    private final ArelleValidator arelleValidator;
    private final IxbrlViewerExporter viewerExporter;
    private final TaxonomyVisualizationExporter visualizationExporter;
    private final MappingTaxonomyValidator mappingTaxonomyValidator;
    private final MappingScopeValidator mappingScopeValidator;
    private final PipelineConfig config;

    public ReportingPipelineOrchestrator(String arelleCommand) {
        this(new PipelineConfig(
            Path.of(".").toAbsolutePath().normalize(),
            Path.of("src/main/resources/testdata/fictive-esrs-input.json"),
            Path.of("mapping/map-esrs-2023-12-22.json"),
            Path.of("templates/report-base.xhtml"),
            Path.of("mapping/report-layout-map.json"),
            Path.of("output/2023-12-22"),
            Path.of("."),
            Path.of("mapping/scopes/esrs-full-scope.json"),
            "2.48.1",
            arelleCommand,
            true,
            true,
            false,
            true,
            null,
            null,
            null,
            "iXBRLViewerPlugin",
            false
        ));
    }

    public ReportingPipelineOrchestrator(PipelineConfig config) {
        this(config, null);
    }

    public ReportingPipelineOrchestrator(PipelineConfig config, CorporateDesign design) {
        this.config = config;
        this.ingestionService = new ApiIngestionService();
        this.contextBuilder = new ContextBuilder();
        this.factBuilder = new FactBuilder();
        this.xbrlInstanceWriter = new XbrlInstanceWriter();
        this.templateRenderer = new IxbrlTemplateRenderer(design);
        this.embeddingService = new IxbrlEmbeddingService();
        this.arelleValidator = new ArelleValidator(
            config.arelleCommand(),
            config.arelleDisclosureSystem(),
            config.arelleLogFormat(),
            config.arelleInternetConnectivity()
        );
        this.viewerExporter = new IxbrlViewerExporter(
            config.arelleCommand(),
            config.ixbrlViewerPlugin(),
            config.arelleInternetConnectivity()
        );
        this.visualizationExporter = new TaxonomyVisualizationExporter();
        this.mappingTaxonomyValidator = new MappingTaxonomyValidator();
        this.mappingScopeValidator = new MappingScopeValidator();
    }

    public PipelineResult run(Path inputJson,
                              Path mappingFile,
                              Path templateFile,
                              Path layoutMap,
                              Path outputDir,
                              Path taxonomyRoot,
                              boolean skipArelle) throws IOException, InterruptedException {
        return run(inputJson, mappingFile, templateFile, layoutMap, outputDir, taxonomyRoot, skipArelle, false, false);
    }

    public PipelineResult run(Path inputJson,
                              Path mappingFile,
                              Path templateFile,
                              Path layoutMap,
                              Path outputDir,
                              Path taxonomyRoot,
                              boolean skipArelle,
                              boolean failOnValidationIssues,
                              boolean requireViewerPlugin) throws IOException, InterruptedException {
        return generate(ingestionService.loadFromJson(inputJson), mappingFile, templateFile, layoutMap,
            outputDir, taxonomyRoot, skipArelle, failOnValidationIssues, requireViewerPlugin);
    }

    public PipelineResult run(ReportEnvelope envelope) throws IOException, InterruptedException {
        config.validate();
        ingestionService.validate(envelope);
        return generate(envelope, config.mappingFile(), config.templateFile(), config.layoutMap(),
            config.outputDir(), config.taxonomyRoot(), config.skipArelle(), config.failOnValidationIssues(),
            config.requireViewerPlugin());
    }

    private PipelineResult generate(ReportEnvelope envelope,
                                    Path mappingFile,
                                    Path templateFile,
                                    Path layoutMap,
                                    Path outputDir,
                                    Path taxonomyRoot,
                                    boolean skipArelle,
                                    boolean failOnValidationIssues,
                                    boolean requireViewerPlugin) throws IOException, InterruptedException {
        LOG.info("Pipeline run started. skipArelle={}, failOnValidationIssues={}, requireViewerPlugin={}",
            skipArelle,
            failOnValidationIssues,
            requireViewerPlugin);
        MappingRegistry mappingRegistry = MappingRegistry.fromPath(mappingFile);
        LayoutSnapshot layout = LayoutSnapshot.fromPath(layoutMap);
        if (config.enforceMappingScope()) {
            mappingScopeValidator.validate(mappingRegistry, layout, config.mappingScopeFile());
        }
        mappingTaxonomyValidator.validate(mappingRegistry, taxonomyRoot);

        TaxonomySchema taxonomySchema = taxonomySchema(taxonomyRoot, outputDir);
        ContextBuilder.ContextBuildResult contexts = contextBuilder.build(envelope, mappingRegistry);
        FactBuilder.FactBuildResult facts = factBuilder.build(
            envelope,
            mappingRegistry,
            contexts.fieldOccurrenceContext(),
            taxonomySchema.namespace()
        );

        Files.createDirectories(outputDir);
        Path xbrlOut = outputDir.resolve("report-instance.xml");
        xbrlInstanceWriter.write(
            xbrlOut,
            envelope,
            contexts.contexts(),
            facts.facts(),
            taxonomySchema.schemaRefHref(),
            taxonomySchema.namespace()
        );

        String renderedTemplate = templateRenderer.render(templateFile, envelope);
        templateRenderer.copyReportAssets(templateFile, renderedTemplate, outputDir);
        String ixbrl = embeddingService.embed(
            renderedTemplate,
            facts.facts(),
            layout,
            contexts.contexts(),
            taxonomySchema.schemaRefHref(),
            taxonomySchema.namespace()
        );
        Path ixbrlOut = outputDir.resolve("report-ixbrl.xhtml");
        embeddingService.writeOutput(ixbrlOut, ixbrl);

        List<ValidationIssue> validationIssues = new ArrayList<>();
        if (!skipArelle) {
            validationIssues.addAll(arelleValidator.validate(xbrlOut, taxonomyRoot, outputDir.resolve("arelle-xbrl.log")));
            validationIssues.addAll(arelleValidator.validate(ixbrlOut, taxonomyRoot, outputDir.resolve("arelle-ixbrl.log")));
        } else {
            validationIssues.add(new ValidationIssue("INFO", "ARELLE_SKIPPED", "Arelle validation skipped by configuration."));
            Files.writeString(outputDir.resolve("arelle-xbrl.log"), "Arelle skipped.\n", StandardCharsets.UTF_8);
            Files.writeString(outputDir.resolve("arelle-ixbrl.log"), "Arelle skipped.\n", StandardCharsets.UTF_8);
        }

        Path viewerOut = outputDir.resolve("report-interaktiv.html");
        IxbrlViewerExporter.ViewerExportResult viewerExportResult;
        if (!skipArelle) {
            viewerExportResult = viewerExporter.export(ixbrlOut, viewerOut);
            if (requireViewerPlugin && viewerExportResult.fallbackUsed()) {
                validationIssues.add(new ValidationIssue(
                    "ERROR",
                    "VIEWER_PLUGIN_REQUIRED",
                    "Viewer plugin is required but fallback export was used. " + viewerExportResult.reason()
                ));
            }
        } else {
            Files.writeString(
                viewerOut,
                "<!doctype html><html><head><meta charset=\"utf-8\"><title>Interaktive Berichtssicht</title></head>"
                    + "<body><h1>Interaktive Berichtssicht (Stub)</h1><p>Viewer-Export wurde im Testlauf uebersprungen.</p></body></html>",
                StandardCharsets.UTF_8
            );
            viewerExportResult = new IxbrlViewerExporter.ViewerExportResult(false, 0, "Viewer export skipped by configuration.");
        }

        if (!config.skipTaxonomyVisualization()) {
            Path taxonomyVisualizationOut = outputDir.resolve("taxonomy-visualization.html");
            TaxonomyVisualizationExporter.VisualizationResult visualizationResult = visualizationExporter.export(
                mappingRegistry,
                taxonomyRoot,
                layout,
                taxonomyVisualizationOut
            );
            LOG.info("Taxonomy visualization written to {} (fields={}, concepts={}, placeholders={})",
                visualizationResult.outputPath(),
                visualizationResult.fieldCount(),
                visualizationResult.conceptCount(),
                visualizationResult.placeholderCount());
        } else {
            LOG.info("Taxonomy visualization skipped by SKIP_TAXONOMY_VISUALIZATION=true.");
        }

        if (failOnValidationIssues && hasBlockingIssues(validationIssues)) {
            LOG.error("Validation gate failed with blocking issues.");
            throw new IllegalStateException("Validation gate failed: " + summarize(validationIssues));
        }

        LOG.info("Pipeline run completed. validationIssues={}, viewerFallbackUsed={}",
            validationIssues.size(),
            viewerExportResult.fallbackUsed());
        return new PipelineResult(xbrlOut, ixbrlOut, viewerOut, validationIssues, viewerExportResult.fallbackUsed());
    }

    private TaxonomySchema taxonomySchema(Path taxonomyRoot, Path outputDir) throws IOException {
        List<Path> candidates = List.of(
            taxonomyRoot.resolve("xbrl.efrag.org")
                .resolve("taxonomy")
                .resolve("esrs")
                .resolve("2023-12-22")
                .resolve("common")
                .resolve("esrs_cor.xsd"),
            taxonomyRoot.resolve("xbrl.efrag.org")
                .resolve("taxonomy")
                .resolve("esrs")
                .resolve("2026-08-30")
                .resolve("esrs.xsd")
        );

        Path schema = candidates.stream().filter(Files::isRegularFile).findFirst()
            .orElse(candidates.get(0));
        String schemaRefHref = schemaRefHref(outputDir, schema);
        String schemaContent = Files.readString(schema, StandardCharsets.UTF_8);
        Matcher namespaceMatcher = TARGET_NAMESPACE_PATTERN.matcher(schemaContent);
        if (!namespaceMatcher.find()) {
            throw new IOException("Missing targetNamespace in taxonomy schema: " + schema);
        }
        return new TaxonomySchema(schemaRefHref, namespaceMatcher.group(1));
    }

    static String schemaRefHref(Path outputDir, Path schema) {
        Path normalizedOutput = outputDir.toAbsolutePath().normalize();
        Path normalizedSchema = schema.toAbsolutePath().normalize();
        if (normalizedOutput.getRoot().equals(normalizedSchema.getRoot())) {
            return normalizedOutput.relativize(normalizedSchema).toString().replace('\\', '/');
        }
        return normalizedSchema.toUri().toString();
    }

    private boolean hasBlockingIssues(List<ValidationIssue> issues) {
        for (ValidationIssue issue : issues) {
            if ("ERROR".equalsIgnoreCase(issue.severity())) {
                return true;
            }
        }
        return false;
    }

    private String summarize(List<ValidationIssue> issues) {
        StringBuilder sb = new StringBuilder();
        for (ValidationIssue issue : issues) {
            if ("ERROR".equalsIgnoreCase(issue.severity())) {
                if (!sb.isEmpty()) {
                    sb.append(" | ");
                }
                sb.append(issue.code()).append(": ").append(issue.message());
            }
        }
        return sb.toString();
    }

    public record PipelineResult(Path xbrlPath,
                                 Path ixbrlPath,
                                 Path interactiveHtmlPath,
                                 List<ValidationIssue> validationIssues,
                                 boolean viewerFallbackUsed) {
    }

    private record TaxonomySchema(String schemaRefHref, String namespace) {
    }
}
