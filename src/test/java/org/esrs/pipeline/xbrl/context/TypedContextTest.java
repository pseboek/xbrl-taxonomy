package org.esrs.pipeline.xbrl.context;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.esrs.pipeline.api.ApiIngestionService;
import org.esrs.pipeline.ixbrl.embedding.IxbrlEmbeddingService;
import org.esrs.pipeline.ixbrl.template.IxbrlTemplateRenderer;
import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.mapping.MappingTaxonomyValidator;
import org.esrs.pipeline.model.DimensionSelection;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingPeriod;
import org.esrs.pipeline.validation.InputSchema;
import org.esrs.pipeline.xbrl.fact.FactBuilder;
import org.esrs.pipeline.xbrl.serializer.XbrlInstanceWriter;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class TypedContextTest {
    private static final Path REPORT = Path.of("src/test/resources/report-chapter3.json");
    private static final Path MAPPING = REPORT.resolveSibling("mapping-chapter3.json");
    private static final Path DRAFT = Path.of("specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026");
    private static final String NS = "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30";

    @Test
    void rejectsAmbiguousDimensionsAndInvalidXmlBeforeSerialization() {
        String axis = "esrs:SourceTypeTypedAxis";
        assertThrows(IllegalArgumentException.class, () -> new DimensionSelection(" ", "esrs:Member"));
        assertThrows(IllegalArgumentException.class, () -> new DimensionSelection(axis, null));
        assertThrows(IllegalArgumentException.class,
            () -> new DimensionSelection(axis, "esrs:Member", "esrs:TYP", "source"));
        assertThrows(IllegalArgumentException.class, () -> new DimensionSelection(axis, null, "esrs:TYP", "a\0b"));
        var selection = new DimensionSelection(axis, null, "esrs:TYP", "a\r\nb");
        assertEquals("a\nb", selection.typedValue());
        var date = java.time.LocalDate.of(2025, 12, 31);
        assertThrows(IllegalArgumentException.class, () -> new ContextKey("scheme", "id", date, date, true,
            Map.of(), Map.of(axis, selection.constraint())));
        assertThrows(IllegalArgumentException.class, () -> new ContextKey("scheme", "id", date, date, true,
            Map.of(axis, "esrs:Member"), Map.of(axis, selection)));
    }

    @Test
    void chapterThreeAndPriorYearSerializeInBothFormats() throws Exception {
        var report = new ApiIngestionService().loadFromJson(REPORT);
        var registry = MappingRegistry.fromPath(MAPPING);
        new MappingTaxonomyValidator().validate(registry, DRAFT);
        var result = new ContextBuilder().build(report, registry);
        var facts = new FactBuilder().build(report, registry, result.fieldOccurrenceContext(), NS).facts();
        Path output = Path.of("target/chapter3");
        String href = output.relativize(DRAFT.resolve("xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd"))
            .toString().replace('\\', '/');
        Path instance = output.resolve("report.xbrl");
        new XbrlInstanceWriter().write(instance, report, result.contexts(), facts, href, NS);
        String template = new IxbrlTemplateRenderer().render(Path.of("templates/report-base.xhtml"), report);
        String inline = new IxbrlEmbeddingService().embed(template, facts, Path.of("mapping/report-layout-map.json"),
            result.contexts(), href, NS);
        Files.writeString(output.resolve("report.xhtml"), inline);
        for (String xml : List.of(Files.readString(instance), inline)) {
            assertEquals(10, xml.split("<xbrldi:typedMember ", -1).length - 1);
            assertEquals(2, xml.split("<xbrldi:explicitMember ", -1).length - 1);
            assertTrue(xml.contains("<esrs:esrs_TYP>Lieferantendaten</esrs:esrs_TYP>"));
            assertTrue(xml.contains("<esrs:esrs_TYP>Muster &amp; Söhne &lt;West&gt;</esrs:esrs_TYP>"));
            assertTrue(xml.contains("<xbrli:startDate>2025-01-01</xbrli:startDate>"));
            assertTrue(xml.contains("<xbrli:endDate>2026-12-31</xbrli:endDate>"));
            assertTrue(xml.contains("contextRef=\"" + facts.get(1).contextRef() + "\""));
        }
    }

    @Test
    void periodAndTypedTextIndependentlyIdentifyContextsButOrderDoesNot() throws Exception {
        var report = new ApiIngestionService().loadFromJson(REPORT);
        var first = report.facts().getFirst();
        var prior = report.facts().getLast();
        var reordered = new DisclosureFact(first.field(), "1", first.dimensions().reversed(), null, null, report.period());
        var changed = new DisclosureFact(first.field(), "1", prior.dimensions(), null, null);
        var input = new ReportEnvelope(report.entity(), report.period(), List.of(first, reordered, changed, prior));
        var result = new ContextBuilder().build(input, MappingRegistry.fromPath(MAPPING));
        assertEquals(3, result.contexts().size());
        assertEquals(result.fieldOccurrenceContext().get(first.field() + "#1"),
            result.fieldOccurrenceContext().get(first.field() + "#2"));
    }

    @Test
    void rejectsMixedAxesMissingValuesAndWrongDomains() throws Exception {
        var report = new ApiIngestionService().loadFromJson(REPORT);
        var registry = MappingRegistry.fromPath(MAPPING);
        var first = report.facts().getFirst();
        var typed = first.dimensions().get(1);
        var explicit = new DimensionSelection(typed.axisQname(), "esrs:Example");
        var invalid = new DisclosureFact(first.field(), "1", List.of(explicit, typed), null, null);
        assertThrows(IllegalArgumentException.class, () -> new ContextBuilder().build(
            new ReportEnvelope(report.entity(), report.period(), List.of(invalid)), registry));
        String input = Files.readString(REPORT);
        for (String bad : List.of(input.replace("Lieferantendaten", " "),
                input.replace("\"typedValue\":", "\"memberQname\":\"esrs:X\", \"typedValue\":"),
                input.replace("esrs:esrs_TYP", "esrs:Bad/>"))) {
            assertThrows(IllegalArgumentException.class, () -> InputSchema.REPORT.read(
                new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8)), "invalid"));
        }
        var wrong = first.dimensions().stream().map(d -> d == typed
            ? new DimensionSelection(d.axisQname(), null, "esrs:TYP", "value") : d).toList();
        var badFact = new DisclosureFact(first.field(), "1", wrong, null, null);
        assertThrows(IllegalArgumentException.class, () -> new FactBuilder().build(
            new ReportEnvelope(report.entity(), report.period(), List.of(badFact)), registry,
            Map.of(first.field() + "#1", "c1")));
    }

    @Test
    void validatesTypedDomainReferenceAgainstActualSchemaRatherThanAxisName() throws Exception {
        String mapping = Files.readString(MAPPING);
        Path invalid = Files.createDirectories(Path.of("target/chapter3")).resolve("invalid-mapping.json");
        Files.writeString(invalid, mapping.replace("esrs:SourceTypeTypedAxis",
            "esrs:SignificantScope3GhgEmissionsCategoryGhgProtocolAxis"));
        assertThrows(IllegalArgumentException.class, () -> MappingRegistry.fromPath(invalid));
        Files.writeString(invalid, mapping.replace("esrs:esrs_TYP", "esrs:TYP"));
        var registry = MappingRegistry.fromPath(invalid);
        var error = assertThrows(IllegalArgumentException.class,
            () -> new MappingTaxonomyValidator().validate(registry, DRAFT));
        assertTrue(error.getMessage().contains("wrong typed domain"));
        Files.delete(invalid);
    }

    @Test
    void instantOverridesDeduplicateByEndDateOnlyAndTypedOnlyScenariosAreRetained() throws Exception {
        var report = new ApiIngestionService().loadFromJson(REPORT);
        var registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        String field = "full.block0001.adjustingItemsToAssetsAtMaterialPhysicalRiskInReconciliationWithFinancialStatement";
        var end = report.period().endDate();
        var axis = "esrs:IdentifierOfActionPlanTypedAxis";
        var typed = new DimensionSelection(axis, null, "esrs:LIT", "  Plan   1 ");
        var first = new DisclosureFact(field, "1", List.of(typed), null, null);
        var second = new DisclosureFact(field, "2", List.of(new DimensionSelection(axis, null, "esrs:LIT", "Plan 1")),
            null, null, new ReportingPeriod(end, end, true));
        var input = new ReportEnvelope(report.entity(), report.period(), List.of(first, second));
        var result = new ContextBuilder().build(input, registry);
        assertEquals(1, result.contexts().size());
        assertTrue(result.contexts().keySet().iterator().next().hasDimensions());
        assertThrows(IllegalArgumentException.class, () -> new DimensionSelection(axis, null, "esrs:LIT", "a,b"));
    }

    @Test
    void factPeriodMustMatchMappingAndDatesMustBeOrdered() throws Exception {
        var report = new ApiIngestionService().loadFromJson(REPORT);
        var registry = MappingRegistry.fromPath(MAPPING);
        var period = report.period();
        assertThrows(IllegalArgumentException.class,
            () -> new ReportingPeriod(period.endDate(), period.startDate(), false));
        var instant = new ReportingPeriod(period.endDate(), period.endDate(), true);
        var invalid = new DisclosureFact("scope3.purchasedGoods", "1", List.of(), null, null, instant);
        assertThrows(IllegalArgumentException.class, () -> new ContextBuilder().build(
            new ReportEnvelope(report.entity(), period, List.of(invalid)), registry));
    }
}
