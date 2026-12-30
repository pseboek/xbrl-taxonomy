package org.esrs.pipeline.api;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Year;
import java.util.List;

import org.esrs.pipeline.api.CompanyReportExample.Company;
import org.esrs.pipeline.api.CompanyReportExample.Site;
import org.esrs.pipeline.config.PipelineConfig;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.orchestration.ReportingPipelineOrchestrator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.esrs.pipeline.api.CompanyReportExample.ADAPTER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportGeneratorTest {
    @TempDir Path dir;

    private PipelineConfig config() {
        return new PipelineConfig(Path.of("."), dir.resolve("missing.json"),
            Path.of("mapping/map-esrs-2026-08-30.json"), Path.of("templates/report-base.xhtml"),
            Path.of("mapping/report-layout-map.json"), dir.resolve("output"),
            Path.of("specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026"),
            Path.of("mapping/scopes/esrs-draft-scope.json"), "2.48.1", "arelleCmdLine",
            true, true, false, true, null, null, null, "iXBRLViewerPlugin", true);
    }

    private Company company() {
        return new Company("529900T8BM49AURSDO55", "A & B", Year.of(2025),
            List.of(new Site(new BigDecimal("12.25")), new Site(new BigDecimal("45.50"))), null);
    }

    @Test
    void directReportMatchesFilePipeline() throws Exception {
        PipelineConfig config = config();
        Path json = Path.of("src/main/resources/testdata/fictive-esrs-input-draft.json");
        var fromFile = new ReportingPipelineOrchestrator(config).run(json, config.mappingFile(),
            config.templateFile(), config.layoutMap(), dir.resolve("baseline"), config.taxonomyRoot(), true);
        var direct = new ReportGenerator(config).generate(new ApiIngestionService().loadFromJson(json));
        assertEquals(-1, Files.mismatch(fromFile.xbrlPath(), direct.xbrlPath()));
        assertEquals(-1, Files.mismatch(fromFile.ixbrlPath(), direct.ixbrlPath()));
        assertEquals(fromFile.validationIssues(), direct.validationIssues());
        assertFalse(Files.exists(config.inputJson()));
    }

    @Test
    void aggregatesSitesAndOmitsMissingOptionalEmission() throws Exception {
        var result = new ReportGenerator(config()).generate(company(), ADAPTER);
        String xml = Files.readString(result.xbrlPath());
        assertTrue(xml.contains(">57.75<"));
        assertFalse(xml.contains("AbsoluteGrossScope1GhgEmissions"));
        assertTrue(Files.readString(result.ixbrlPath()).contains("A &amp; B"));
        assertTrue(Files.exists(result.interactiveHtmlPath()));
    }

    @Test
    void designOnlyChangesOutputStylesheetAndCanBeReset() throws Exception {
        PipelineConfig config = config();
        ReportGenerator defaults = new ReportGenerator(config);
        var result = defaults.generate(company(), ADAPTER);
        String xml = Files.readString(result.xbrlPath());
        String xhtml = Files.readString(result.ixbrlPath());
        Path css = config.outputDir().resolve("assets/report.css");
        String original = Files.readString(config.templateFile().resolveSibling("assets/report.css"));
        assertEquals(original, Files.readString(css));

        var design = new CorporateDesign("Open Sans", "#202122", "#ffffff", "#0044aa");
        var styled = new ReportGenerator(config, design).generate(company(), ADAPTER);
        String custom = Files.readString(css);
        assertTrue(custom.startsWith(original));
        assertTrue(custom.contains("font-family: \"Open Sans\""));
        assertTrue(custom.contains("--ink: #202122; --bg: #ffffff; --accent: #0044aa;"));
        assertEquals(xml, Files.readString(styled.xbrlPath()));
        assertEquals(xhtml, Files.readString(styled.ixbrlPath()));
        defaults.generate(company(), ADAPTER);
        assertEquals(original, Files.readString(css));
    }

    @Test
    void designRejectsCssFragments() {
        assertThrows(IllegalArgumentException.class, () ->
            new CorporateDesign("Arial\";display:none;/*", "#000000", "#ffffff", "#008888"));
        assertThrows(IllegalArgumentException.class, () ->
            new CorporateDesign("Arial", "#000000", "#ffffff", "#008888; display:none"));
    }

    @Test
    void rejectsIncompleteSitesAndInvalidEnvelopesBeforeWriting() {
        ReportGenerator generator = new ReportGenerator(config());
        Company incomplete = new Company("id", "Company", Year.of(2025), List.of(new Site(null)), null);
        assertThrows(IllegalArgumentException.class, () -> generator.generate(incomplete, ADAPTER));
        ReportEnvelope valid = ADAPTER.adapt(company());
        ReportEnvelope invalid = new ReportEnvelope(valid.entity(), valid.period(),
            List.of(new DisclosureFact("company.totalEnergyConsumption", "  ", null, null, null)));
        var error = assertThrows(IllegalArgumentException.class, () -> generator.generate(invalid));
        assertTrue(error.getMessage().contains("Schema validation failed"));
        assertTrue(error.getMessage().contains("value"));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(company(), c -> null));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(company(),
            c -> new ReportEnvelope(valid.entity(), valid.period(), List.of())));
        assertFalse(Files.exists(config().outputDir()));
    }
}
