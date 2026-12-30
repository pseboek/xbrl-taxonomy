package org.esrs.pipeline.xbrl.serializer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;
import org.esrs.pipeline.xbrl.context.ContextBuilder;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class XbrlInstanceWriterTest {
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
