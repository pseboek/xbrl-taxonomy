package org.esrs.pipeline.config;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PipelineConfigTest {
    @Test
    void rejectsMisspelledFlagsInsteadOfDisablingChecks() {
        for (String flag : new String[] {"FAIL_ON_VALIDATION_ISSUES", "ENFORCE_MAPPING_SCOPE",
                "REQUIRE_VIEWER_PLUGIN", "SKIP_ARELLE", "SKIP_TAXONOMY_VISUALIZATION"}) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.load(Path.of("."), Map.of(flag, "ture")));
            assertTrue(error.getMessage().contains(flag));
        }
    }

    @Test
    void shouldRejectUnknownProfileBeforeChoosingPaths() {
        for (String profile : new String[] {"darft", ""}) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.load(Path.of("."), Map.of("PIPELINE_PROFILE", profile)));
            assertTrue(error.getMessage().contains("PIPELINE_PROFILE"));
        }
    }

    @Test
    void shouldLoadDefaultsFromProperties() throws Exception {
        Path root = Path.of(".").toAbsolutePath().normalize();
        PipelineConfig config = PipelineConfig.load(root, Map.of());

        assertEquals("2.48.1", config.arelleVersion());
        Path bundledArelle = root.resolve("arelle/arelle-win-2.48.1/arelleCmdLine.exe");
        assertEquals(Files.isRegularFile(bundledArelle) ? bundledArelle.toString() : "arelleCmdLine",
            config.arelleCommand());
        assertTrue(config.skipArelle());
        assertTrue(config.failOnValidationIssues());
        assertFalse(config.requireViewerPlugin());
        assertEquals("iXBRLViewerPlugin", config.ixbrlViewerPlugin());
        assertTrue(config.enforceMappingScope());
        assertEquals(root.resolve("mapping/scopes/esrs-full-scope.json"), config.mappingScopeFile());

        assertEquals(root.resolve("mapping/map-esrs-2023-12-22.json"), config.mappingFile());
        assertEquals(root.resolve("templates/report-base.xhtml"), config.templateFile());
        assertEquals(root.resolve("output/2023-12-22"), config.outputDir());
        assertEquals(root.resolve("specifications/ESRS Set 1 XBRL Taxonomy"), config.taxonomyRoot());
    }

    @Test
    void shouldApplyEnvironmentOverrides() throws Exception {
        Path root = Path.of(".").toAbsolutePath().normalize();
        PipelineConfig config = PipelineConfig.load(root, Map.of(
            "ARELLE_CMD", "myArelle",
            "ARELLE_VERSION", "2.48.1",
            "SKIP_ARELLE", "false",
            "FAIL_ON_VALIDATION_ISSUES", "false",
            "REQUIRE_VIEWER_PLUGIN", "true",
            "IXBRL_VIEWER_PLUGIN", "CustomViewerPlugin",
            "ARELLE_INTERNET_CONNECTIVITY", "offline"
        ));

        assertEquals("myArelle", config.arelleCommand());
        assertEquals("2.48.1", config.arelleVersion());
        assertFalse(config.skipArelle());
        assertFalse(config.failOnValidationIssues());
        assertTrue(config.requireViewerPlugin());
        assertEquals("CustomViewerPlugin", config.ixbrlViewerPlugin());
        assertEquals("offline", config.arelleInternetConnectivity());
    }

    @Test
    void shouldLoadConsistentDraftProfileDefaults() throws Exception {
        Path root = Path.of(".").toAbsolutePath().normalize();

        PipelineConfig config = PipelineConfig.load(root, Map.of("PIPELINE_PROFILE", "draft"));

        assertEquals(root.resolve("src/main/resources/testdata/fictive-esrs-input-draft.json"), config.inputJson());
        assertEquals(root.resolve("mapping/map-esrs-2026-08-30.json"), config.mappingFile());
        assertEquals(root.resolve("mapping/scopes/esrs-draft-scope.json"), config.mappingScopeFile());
        assertEquals(root.resolve("output/2026-08-30"), config.outputDir());
        assertEquals(
            root.resolve("specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026"),
            config.taxonomyRoot()
        );
    }

    @Test
    void shouldApplyPathOverridesWithoutLosingDraftDefaults() throws Exception {
        Path root = Path.of(".").toAbsolutePath().normalize();
        PipelineConfig config = PipelineConfig.load(root, Map.of(
            "PIPELINE_PROFILE", "Draft",
            "PIPELINE_INPUT_JSON", "custom/input.json",
            "PIPELINE_TEMPLATE_FILE", "custom/template.xhtml",
            "PIPELINE_OUTPUT_DIR", root.resolve("exports").toString()
        ));

        assertEquals(root.resolve("custom/input.json"), config.inputJson());
        assertEquals(root.resolve("custom/template.xhtml"), config.templateFile());
        assertEquals(root.resolve("exports"), config.outputDir());
        assertEquals(root.resolve("mapping/map-esrs-2026-08-30.json"), config.mappingFile());
    }

    @Test
    void shouldUseDefaultBundleForBlankVersionAndValidateRequiredViewer(@TempDir Path root) throws Exception {
        Path command = root.resolve("arelle/arelle-win-2.48.1/arelleCmdLine.exe");
        Files.createDirectories(command.getParent());
        Files.createFile(command);
        PipelineConfig config = PipelineConfig.load(root, Map.of(
            "ARELLE_VERSION", " ", "SKIP_ARELLE", "false", "REQUIRE_VIEWER_PLUGIN", "true"
        ));

        assertEquals(command.toString(), config.arelleCommand());
        config.validate();
    }

    @Test
    void shouldRejectBlankRequiredViewerEvenWhenSkippingArelle() throws Exception {
        PipelineConfig config = PipelineConfig.load(Path.of("."), Map.of(
            "SKIP_ARELLE", "true", "ARELLE_CMD", "", "REQUIRE_VIEWER_PLUGIN", "true", "IXBRL_VIEWER_PLUGIN", " "
        ));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, config::validate);
        assertTrue(error.getMessage().contains("IXBRL_VIEWER_PLUGIN"));
    }

    @Test
    void shouldRejectMissingRootEvenWithValidationDisabled(@TempDir Path parent) throws Exception {
        Path missing = parent.resolve("missing");
        PipelineConfig config = PipelineConfig.load(missing, Map.of(
            "FAIL_ON_VALIDATION_ISSUES", " ", "SKIP_ARELLE", "true", "ARELLE_CMD", ""
        ));

        assertFalse(config.failOnValidationIssues());
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, config::validate);
        assertTrue(error.getMessage().contains(missing.toString()));
    }

    @Test
    void shouldResolveBundledArelleByVersion() throws Exception {
        Path root = Files.createTempDirectory("pipeline-config");
        Path bundledArelle = root.resolve("arelle/arelle-win-2.45.1/arelleCmdLine.exe");
        Files.createDirectories(bundledArelle.getParent());
        Files.createFile(bundledArelle);
        PipelineConfig config = PipelineConfig.load(root, Map.of(
            "ARELLE_VERSION", "2.45.1"
        ));

        assertEquals("2.45.1", config.arelleVersion());
        assertEquals(bundledArelle.toString(), config.arelleCommand());
    }

    @Test
    void shouldFallbackToPathCommandWithoutBundledArelle() throws Exception {
        Path root = Files.createTempDirectory("pipeline-config-fallback");
        PipelineConfig config = PipelineConfig.load(root, Map.of(
            "ARELLE_VERSION", "2.45.1"
        ));

        assertEquals("arelleCmdLine", config.arelleCommand());
    }

    @Test
    void shouldRejectMissingArelleWhenStrictValidationIsEnabled() throws Exception {
        Path root = Path.of(".").toAbsolutePath().normalize();
        PipelineConfig config = PipelineConfig.load(root, Map.of(
            "SKIP_ARELLE", "false",
            "ARELLE_CMD", "",
            "FAIL_ON_VALIDATION_ISSUES", "true"
        ));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, config::validate);
        assertTrue(exception.getMessage().contains("ARELLE_CMD"));
    }
}
