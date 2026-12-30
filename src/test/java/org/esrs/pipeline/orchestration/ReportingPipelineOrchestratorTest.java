package org.esrs.pipeline.orchestration;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.esrs.pipeline.config.PipelineConfig;
import org.esrs.pipeline.support.TestTaxonomyFixture;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReportingPipelineOrchestratorTest {
    @Test
    void shouldRunEndToEndWithArelleSkipped() throws Exception {
        Path root = Path.of(".").toAbsolutePath().normalize();
        Path outputDir = Files.createTempDirectory("esrs-output");
        Path taxonomyFixtureRoot = Files.createTempDirectory("esrs-taxonomy-fixture");
        TestTaxonomyFixture.createMinimalFixture(taxonomyFixtureRoot, root.resolve("mapping/map-esrs-2023-12-22.json"));

        ReportingPipelineOrchestrator orchestrator = new ReportingPipelineOrchestrator("arelleCmdLine");
        orchestrator.run(
            root.resolve("src/main/resources/testdata/fictive-esrs-input.json"),
            root.resolve("mapping/map-esrs-2023-12-22.json"),
            root.resolve("templates/report-base.xhtml"),
            root.resolve("mapping/report-layout-map.json"),
            outputDir,
            taxonomyFixtureRoot,
            true
        );

        assertTrue(Files.exists(outputDir.resolve("report-instance.xml")));
        assertTrue(Files.exists(outputDir.resolve("report-ixbrl.xhtml")));
        assertEquals(-1, Files.mismatch(root.resolve("templates/assets/report.css"), outputDir.resolve("assets/report.css")));
        assertEquals(-1, Files.mismatch(root.resolve("templates/assets/report.js"), outputDir.resolve("assets/report.js")));
        assertTrue(Files.exists(outputDir.resolve("report-interaktiv.html")));
        assertTrue(Files.exists(outputDir.resolve("taxonomy-visualization.html")));
        assertTrue(Files.exists(outputDir.resolve("taxonomy-visualization-tree.html")));
        assertTrue(Files.exists(outputDir.resolve("taxonomy-visualization-graph.html")));
        assertTrue(Files.exists(outputDir.resolve("taxonomy-visualization-layer.html")));
        assertTrue(Files.exists(outputDir.resolve("taxonomy-visualization-matrix.html")));
        assertTrue(Files.exists(outputDir.resolve("taxonomy-visualization-flow.html")));

        String ixbrl = Files.readString(outputDir.resolve("report-ixbrl.xhtml"), StandardCharsets.UTF_8);
        assertTrue(ixbrl.contains("<div style=\"display:none\">"));
        assertTrue(ixbrl.contains("<ix:header>"));
        assertTrue(ixbrl.contains("<ix:resources>"));
        assertTrue(ixbrl.contains("<link:schemaRef"));
        assertTrue(ixbrl.contains("<ix:nonFraction"));
        assertTrue(ixbrl.contains("<ix:nonNumeric"));
        assertTrue(ixbrl.contains("Vollstaendige Faktentabelle"));
        assertTrue(ixbrl.contains("facts-table"));
        assertTrue(ixbrl.contains("Absolute Scope 1 Reduktion"));
        assertTrue(ixbrl.contains("<ix:nonFraction name=\"esrs:AbsoluteValueOfScope1GreenhouseGasEmissionsReduction\""));
        assertTrue(ixbrl.contains("Adressierung prekaerer Arbeit"));
        assertTrue(!ixbrl.contains("{{fact:"), "All fact placeholders should be embedded in iXBRL output.");
        assertTrue(!ixbrl.contains("{{facts:all}}"), "Dynamic fact table marker should be replaced in iXBRL output.");

        String visualization = Files.readString(outputDir.resolve("taxonomy-visualization.html"), StandardCharsets.UTF_8);
        assertTrue(visualization.contains("ESRS Taxonomie-Visualisierungen"));
        assertTrue(visualization.contains("taxonomy-visualization-tree.html"));
        assertTrue(visualization.contains("taxonomy-visualization-graph.html"));
        assertTrue(visualization.contains("taxonomy-visualization-layer.html"));
    }

    @Test
    void shouldFailWhenValidationGateIsEnabledAndArelleExecutionFails() {
        Path root = Path.of(".").toAbsolutePath().normalize();
        Path taxonomyFixtureRoot = assertDoesNotThrow(() -> {
            Path fixtureRoot = Files.createTempDirectory("esrs-taxonomy-fixture-strict");
            TestTaxonomyFixture.createMinimalFixture(fixtureRoot, root.resolve("mapping/map-esrs-2023-12-22.json"));
            return fixtureRoot;
        });

        ReportingPipelineOrchestrator orchestrator = new ReportingPipelineOrchestrator("missing-arelle-command-xyz");
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
            orchestrator.run(
                root.resolve("src/main/resources/testdata/fictive-esrs-input.json"),
                root.resolve("mapping/map-esrs-2023-12-22.json"),
                root.resolve("templates/report-base.xhtml"),
                root.resolve("mapping/report-layout-map.json"),
                Files.createTempDirectory("esrs-output-strict"),
                taxonomyFixtureRoot,
                false,
                true,
                false
            )
        );
        assertTrue(thrown.getMessage().contains("Validation gate failed"));
    }

    private PipelineConfig draftConfig(Path outputDir, Path scope, boolean enforceScope) {
        Path root = Path.of(".").toAbsolutePath().normalize();
        Path taxonomyRoot = root.resolve(
            "specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026"
        );
        return new PipelineConfig(
            root,
            root.resolve("src/main/resources/testdata/fictive-esrs-input-draft.json"),
            root.resolve("mapping/map-esrs-2026-08-30.json"),
            root.resolve("templates/report-base.xhtml"),
            root.resolve("mapping/report-layout-map.json"),
            outputDir,
            taxonomyRoot,
            scope,
            "2.48.1",
            "arelleCmdLine",
            true,
            false,
            false,
            enforceScope,
            null,
            null,
            null,
            "iXBRLViewerPlugin",
            true
        );
    }

    @Test
    void shouldGenerateDraftReportAgainstConsolidatedTaxonomy(@TempDir Path outputDir) throws Exception {
        PipelineConfig config = draftConfig(outputDir, Path.of("mapping/scopes/esrs-draft-scope.json"), true);
        ReportingPipelineOrchestrator.PipelineResult result =
            new ReportingPipelineOrchestrator(config).run(
                config.inputJson(),
                config.mappingFile(),
                config.templateFile(),
                config.layoutMap(),
                config.outputDir(),
                config.taxonomyRoot(),
                true
            );

        String xbrl = Files.readString(result.xbrlPath(), StandardCharsets.UTF_8);
        String ixbrl = Files.readString(result.ixbrlPath(), StandardCharsets.UTF_8);
        assertTrue(xbrl.contains("https://xbrl.efrag.org/taxonomy/esrs/2026-08-30"));
        assertTrue(xbrl.contains("TotalEnergyConsumptionRelatedToTheUndertakingSOwnOperations"));
        assertTrue(ixbrl.contains("https://xbrl.efrag.org/taxonomy/esrs/2026-08-30"));
        assertTrue(ixbrl.contains("AbsoluteGrossScope1GhgEmissionsGeneratedDuringTheReportingPeriod"));
        assertTrue(Files.exists(result.interactiveHtmlPath()));
    }

    @ParameterizedTest
    @CsvSource({
        "report.json, value",
        "date.json, startDate",
        "mapping.json, imports",
        "imported.json, concept",
        "scope.json, requiredFields",
        "layout.json, placeholders"
    })
    void rejectsInvalidCustomInputsBeforeWriting(String file, String field, @TempDir Path dir) throws Exception {
        Path invalid = dir.resolve(file);
        PipelineConfig config = draftConfig(dir.resolve("output"), dir.resolve("scope.json"), file.equals("scope.json"));
        Path report = config.inputJson();
        Path mapping = config.mappingFile();
        Path layout = config.layoutMap();
        switch (file) {
            case "report.json" -> report = Files.writeString(invalid,
                Files.readString(report).replace("\"1250000.50\"", "1250000.50"));
            case "date.json" -> report = Files.writeString(invalid,
                Files.readString(report).replace("2025-01-01", "2025-02-29"));
            case "mapping.json" -> mapping = Files.writeString(invalid, """
                {"imports":"ignored.json","fieldMappings":{}}
                """);
            case "imported.json" -> {
                mapping = Files.writeString(dir.resolve("parent.json"), """
                    {"imports":["imported.json"],"fieldMappings":{"x":{"concept":"esrs:Valid","type":"text"}}}
                    """);
                Files.writeString(invalid, """
                    {"fieldMappings":{"x":{"concept":"badQName","type":"text"}}}
                    """);
            }
            case "scope.json" -> Files.writeString(invalid, """
                {"requiredFields":["company.totalEnergyConsumption","company.totalEnergyConsumption"]}
                """);
            case "layout.json" -> layout = Files.writeString(invalid, """
                {"placeholders":{"energy":42}}
                """);
            default -> throw new AssertionError(file);
        }
        assertRejected(config, report, mapping, layout, invalid, field);
    }

    private void assertRejected(PipelineConfig config, Path report, Path mapping, Path layout, Path invalid, String field) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
            new ReportingPipelineOrchestrator(config).run(report, mapping, config.templateFile(), layout,
                config.outputDir(), config.taxonomyRoot(), true));
        assertTrue(error.getMessage().contains(invalid.toString()), error::getMessage);
        assertTrue(error.getMessage().contains(field), error::getMessage);
        assertFalse(Files.exists(config.outputDir()));
    }

    @Test
    void ignoresInvalidScopeWhenDisabled(@TempDir Path dir) throws Exception {
        Path scope = Files.writeString(dir.resolve("scope.json"), "{\"unknown\":true}");
        PipelineConfig config = draftConfig(dir.resolve("output"), scope, false);
        var result = new ReportingPipelineOrchestrator(config).run(config.inputJson(), config.mappingFile(),
            config.templateFile(), config.layoutMap(), config.outputDir(), config.taxonomyRoot(), true);
        assertTrue(Files.exists(result.ixbrlPath()));
    }

    @Test
    void shouldCreateAbsoluteSchemaRefAcrossWindowsDriveRoots() {
        Path outputDir = Path.of("C:\\temp\\esrs-output").toAbsolutePath().normalize();
        Path schema = Path.of("D:\\repo\\taxonomy\\esrs.xsd").toAbsolutePath().normalize();

        String schemaRef = ReportingPipelineOrchestrator.schemaRefHref(outputDir, schema);

        assertTrue(schemaRef.startsWith("file:///D:/repo/taxonomy/esrs.xsd"));
    }
}
