package org.esrs.pipeline.xbrl.fact;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class FactBuilderTest {
        private static final String ENUM_SET_MAPPING_JSON = """
                {
                    \"fieldMappings\": {
                        \"test.multiEnum\": {
                            \"concept\": \"esrs:AbsoluteOrRelativeTarget\",
                            \"type\": \"enumeration\",
                            \"period\": \"duration\",
                            \"enumerationDomain\": \"esrs:AbsoluteOrRelativeTargetMember\",
                            \"allowedValues\": [\"esrs:AbsoluteMember\", \"esrs:RelativeMember\", \"esrs:OtherMember\"],
                            \"dimensions\": []
                        }
                    }
                }
                """;

    @Test
    void shouldNormalizeYesNoEnumerationToBooleanLexicalValues() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("governance.corruptionPolicyExists", "esrs:YesMember", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            envelope,
            registry,
            Map.of("governance.corruptionPolicyExists#1", "c1")
        );

        assertEquals("true", result.facts().getFirst().value());
    }

    @Test
    void shouldRejectInvalidYesNoEnumeration() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("governance.corruptionPolicyExists", "INVALID", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        assertThrows(IllegalArgumentException.class,
            () -> builder.build(envelope, registry, Map.of("governance.corruptionPolicyExists#1", "c1")));
    }

    @Test
    void shouldRejectUnknownOverrideBeforeSanitizingUnitRef() throws Exception {
        String field = "company.totalEnergyConsumption";
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact(field, "100", List.of(), "kWh-per-EUR", 2))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> new FactBuilder().build(envelope, registry, Map.of(field + "#1", "c1")));
        assertTrue(error.getMessage().contains("kWh-per-EUR"));
    }

    @Test
    void shouldRejectInvalidNumericValue() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("company.totalEnergyConsumption", "NaNvalue", List.of(), null, 2))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> builder.build(envelope, registry, Map.of("company.totalEnergyConsumption#1", "c1")));
        assertTrue(ex.getMessage().contains("Invalid numeric value"));
    }

    @Test
    void shouldRejectPeriodMismatch() throws Exception {
        ReportEnvelope instantEnvelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-12-31"), LocalDate.parse("2025-12-31"), true),
            List.of(new DisclosureFact("company.totalEnergyConsumption", "100", List.of(), null, 0))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            instantEnvelope,
            registry,
            Map.of("company.totalEnergyConsumption#1", "c1")
        );
        assertEquals(1, result.facts().size());
    }

    @Test
    void shouldAcceptConfiguredAllowedEnumerationValue() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("strategy.targetTypeAbsoluteOrRelative", "esrs:AbsoluteTargetMember", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            envelope,
            registry,
            Map.of("strategy.targetTypeAbsoluteOrRelative#1", "c1")
        );

        assertEquals("https://xbrl.efrag.org/taxonomy/esrs/2023-12-22#AbsoluteTargetMember", result.facts().getFirst().value());
    }

    @Test
    void shouldAcceptConfiguredBooleanValueForPreconditionFlag() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("strategy.actionPlansDependOnPreconditions", "true", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            envelope,
            registry,
            Map.of("strategy.actionPlansDependOnPreconditions#1", "c1")
        );

        assertEquals("true", result.facts().getFirst().value());
    }

    @Test
    void shouldCanonicalizeEnumerationMemberToTaxonomyHref() throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("strategy.targetTypeAbsoluteOrRelative", "esrs:AbsoluteTargetMember", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            envelope,
            registry,
            Map.of("strategy.targetTypeAbsoluteOrRelative#1", "c1")
        );

        assertEquals("https://xbrl.efrag.org/taxonomy/esrs/2023-12-22#AbsoluteTargetMember", result.facts().getFirst().value());
    }

    @Test
    void shouldNormalizeEnumerationSetToWhitespaceSeparatedLexicalForm() throws Exception {
        Path mappingFile = Files.createTempFile("factbuilder-enum-set", ".json");
        Files.writeString(mappingFile, ENUM_SET_MAPPING_JSON, StandardCharsets.UTF_8);

        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("test.multiEnum", "esrs:AbsoluteMember, esrs:RelativeMember", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(mappingFile);
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            envelope,
            registry,
            Map.of("test.multiEnum#1", "c1")
        );

        assertEquals("https://xbrl.efrag.org/taxonomy/esrs/2023-12-22#AbsoluteMember https://xbrl.efrag.org/taxonomy/esrs/2023-12-22#RelativeMember", result.facts().getFirst().value());
    }

    @Test
    void shouldCanonicalizeEnumerationMembersForConfiguredTaxonomy() throws Exception {
        Path mappingFile = Files.createTempFile("factbuilder-draft-enum", ".json");
        Files.writeString(mappingFile, ENUM_SET_MAPPING_JSON, StandardCharsets.UTF_8);
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(
                new DisclosureFact(
                    "test.multiEnum",
                    "esrs:AbsoluteMember, esrs:RelativeMember",
                    List.of(),
                    null,
                    null
                )
            )
        );
        MappingRegistry registry = MappingRegistry.fromPath(mappingFile);

        FactBuilder.FactBuildResult result = new FactBuilder().build(
            envelope,
            registry,
            Map.of("test.multiEnum#1", "c1"),
            "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30"
        );

        assertEquals(
            "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30#AbsoluteMember "
                + "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30#RelativeMember",
            result.facts().getFirst().value()
        );
    }

    @Test
    void shouldRejectEnumerationSetContainingInvalidMember() throws Exception {
        Path mappingFile = Files.createTempFile("factbuilder-enum-set-invalid", ".json");
        Files.writeString(mappingFile, ENUM_SET_MAPPING_JSON, StandardCharsets.UTF_8);

        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("test.multiEnum", "esrs:AbsoluteMember, esrs:InvalidMember", List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(mappingFile);
        FactBuilder builder = new FactBuilder();

        assertThrows(IllegalArgumentException.class,
            () -> builder.build(envelope, registry, Map.of("test.multiEnum#1", "c1")));
    }
}
