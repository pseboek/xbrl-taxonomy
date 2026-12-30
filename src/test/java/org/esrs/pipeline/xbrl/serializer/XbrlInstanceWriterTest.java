package org.esrs.pipeline.xbrl.serializer;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.esrs.pipeline.ixbrl.embedding.IxbrlEmbeddingService;
import org.esrs.pipeline.ixbrl.template.IxbrlTemplateRenderer;
import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;
import org.esrs.pipeline.xbrl.context.ContextBuilder;
import org.esrs.pipeline.xbrl.context.ContextKey;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class XbrlInstanceWriterTest {
    @Test
    void bothFormatsShareOneDivideUnitAndPreserveInstantContext(@TempDir Path root) throws Exception {
        var date = LocalDate.of(2025, 12, 31);
        var report = new ReportEnvelope(new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(date, date, true), List.of());
        var contexts = Map.of(new ContextKey("scheme", "id", date, date, true, Map.of()), "c1");
        String unit = "u_EUR_per_share";
        var facts = List.of(
            new XbrlFact("price", "price#1", "esrs:Price", "c1", unit, "17", "0", true, false),
            new XbrlFact("cost", "cost#1", "esrs:Cost", "c1", unit, "12", "0", true, false));
        Path instance = root.resolve("report.xml");
        new XbrlInstanceWriter().write(instance, report, contexts, facts, "esrs.xsd");
        String template = new IxbrlTemplateRenderer().render(Path.of("templates/report-base.xhtml"), report);
        String inline = new IxbrlEmbeddingService().embed(template, facts, Path.of("mapping/report-layout-map.json"),
            contexts, "esrs.xsd");
        var factory = DocumentBuilderFactory.newDefaultNSInstance();
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        var parser = factory.newDocumentBuilder();
        for (String xml : List.of(Files.readString(instance), inline)) {
            var doc = parser.parse(new InputSource(new StringReader(xml)));
            assertEquals("2025-12-31", doc.getElementsByTagName("xbrli:instant").item(0).getTextContent());
            var units = doc.getElementsByTagName("xbrli:unit");
            assertEquals(1, units.getLength());
            assertEquals(unit, units.item(0).getAttributes().getNamedItem("id").getNodeValue());
            var divide = (Element) doc.getElementsByTagName("xbrli:divide").item(0);
            assertEquals("iso4217:EUR", divide.getElementsByTagName("xbrli:unitNumerator").item(0).getTextContent().trim());
            assertEquals("xbrli:shares", divide.getElementsByTagName("xbrli:unitDenominator").item(0).getTextContent().trim());
            assertEquals(2, xml.split("unitRef=\"" + unit + "\"", -1).length - 1);
        }
    }

    @Test
    void shouldWriteBasicXbrlInstance() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("company.totalEnergyConsumption", "100", List.of(), null, 0))
        );
        MappingRegistry mappingRegistry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        ContextBuilder contextBuilder = new ContextBuilder();
        var ctx = contextBuilder.build(envelope, mappingRegistry);

        List<XbrlFact> facts = List.of(
            new XbrlFact("company.totalEnergyConsumption", "company.totalEnergyConsumption#1", "esrs:EnergyConsumptionRelatedToOwnOperations", "c1", "u_kWh", "100", "0", true, false)
        );

        Path temp = Files.createTempDirectory("xbrl-test").resolve("instance.xml");
        XbrlInstanceWriter writer = new XbrlInstanceWriter();
        writer.write(temp, envelope, ctx.contexts(), facts, "esrs_all.xsd");

        String xml = Files.readString(temp);
        assertTrue(xml.contains("esrs:EnergyConsumptionRelatedToOwnOperations") || xml.contains("EnergyConsumptionRelatedToOwnOperations"));
        assertTrue(xml.contains("contextRef"));
        assertTrue(xml.contains("uom:kWh"));

        writer.write(temp, envelope, ctx.contexts(), List.of(
            new XbrlFact("company.totalEnergyConsumption", "energy#1", "esrs:EnergyConsumptionRelatedToOwnOperations",
                "c1", "u_kWh", "__NIL__", "2", true, false)), "esrs_all.xsd");
        String nilXml = Files.readString(temp);
        assertTrue(nilXml.contains("xsi:nil=\"true\""));
        assertTrue(nilXml.contains("unitRef=\"u_kWh\""));
        assertFalse(nilXml.contains("decimals="));
        assertFalse(nilXml.contains("__NIL__"));
    }

    @Test
    void shouldWriteInstantContextWhenReportPeriodIsInstant() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-12-31"), LocalDate.parse("2025-12-31"), true),
            List.of(new DisclosureFact("full.block0001.adjustingItemsToAssetsAtMaterialPhysicalRiskInReconciliationWithFinancialStatement", "10", List.of(), null, 0))
        );
        MappingRegistry mappingRegistry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        ContextBuilder contextBuilder = new ContextBuilder();
        var ctx = contextBuilder.build(envelope, mappingRegistry);

        List<XbrlFact> facts = List.of(
            new XbrlFact(
                "full.block0001.adjustingItemsToAssetsAtMaterialPhysicalRiskInReconciliationWithFinancialStatement",
                "full.block0001.adjustingItemsToAssetsAtMaterialPhysicalRiskInReconciliationWithFinancialStatement#1",
                "esrs:AdjustingItemsToAssetsAtMaterialPhysicalRiskInReconciliationWithFinancialStatement",
                "c1",
                "u_ratio",
                "10",
                "0",
                true,
                false
            )
        );

        Path temp = Files.createTempDirectory("xbrl-test-instant").resolve("instance.xml");
        XbrlInstanceWriter writer = new XbrlInstanceWriter();
        writer.write(temp, envelope, ctx.contexts(), facts, "esrs_all.xsd");

        String xml = Files.readString(temp);
        assertTrue(xml.contains("<xbrli:instant>2025-12-31</xbrli:instant>"));
        assertFalse(xml.contains("<xbrli:startDate>"));
    }

    @Test
    void shouldWriteConfiguredEsrsNamespace() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("company.totalEnergyConsumption", "100", List.of(), null, 0))
        );
        MappingRegistry mappingRegistry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        var contexts = new ContextBuilder().build(envelope, mappingRegistry);
        List<XbrlFact> facts = List.of(
            new XbrlFact(
                "company.totalEnergyConsumption",
                "company.totalEnergyConsumption#1",
                "esrs:TotalEnergyConsumptionRelatedToTheUndertakingSOwnOperations",
                "c1",
                "u_kWh",
                "100",
                "0",
                true,
                false
            )
        );
        Path temp = Files.createTempDirectory("xbrl-test-draft").resolve("instance.xml");
        String namespace = "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30";

        new XbrlInstanceWriter().write(temp, envelope, contexts.contexts(), facts, "esrs.xsd", namespace);

        assertTrue(Files.readString(temp).contains("xmlns:esrs=\"" + namespace + "\""));
    }
}
