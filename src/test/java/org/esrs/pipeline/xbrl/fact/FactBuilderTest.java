package org.esrs.pipeline.xbrl.fact;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.model.DimensionSelection;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class FactBuilderTest {
        private static final String ENUM_SET_MAPPING_JSON = """
                {
                    \"fieldMappings\": {
                        \"test.multiEnum\": {
                            \"concept\": \"esrs:AbsoluteOrRelativeTarget\",
                            \"type\": \"enumeration\",
                            \"period\": \"duration\",
                            \"enumerationDomain\": \"esrs:AbsoluteOrRelativeTargetMember\",
                            \"allowedValues\": [\"esrs:RelativeMember\", \"esrs:AbsoluteMember\", \"esrs:OtherMember\"],
                            \"dimensions\": []
                        }
                    }
                }
                """;

    @ParameterizedTest
    @CsvSource({"esrs:YesMember,true", "esrs:NoMember,false", "TRUE,true", "FaLsE,false"})
    void shouldNormalizeYesNoEnumerationToBooleanLexicalValues(String input, String expected) throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("governance.corruptionPolicyExists", input, List.of(), null, null))
        );
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        FactBuilder builder = new FactBuilder();

        FactBuilder.FactBuildResult result = builder.build(
            envelope,
            registry,
            Map.of("governance.corruptionPolicyExists#1", "c1")
        );

        assertEquals(expected, result.facts().getFirst().value());
    }

    private ReportEnvelope report(DisclosureFact... facts) {
        return new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(facts)
        );
    }

    @Test
    void shouldKeepNumericPrecisionAndApplyOverridesOnlyToTheirOccurrence() throws Exception {
        String field = "company.totalEnergyConsumption";
        var registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        var envelope = report(
            new DisclosureFact(field, " 12.340 ", List.of(), "MWh", 3),
            new DisclosureFact(field, " 12340.00 ", List.of(), null, null)
        );
        var result = new FactBuilder().build(envelope, registry, Map.of(field + "#1", "c1", field + "#2", "c2"));

        var first = result.facts().getFirst();
        assertEquals("12.340", first.value());
        assertEquals("u_MWh", first.unitRef());
        assertEquals("3", first.decimals());
        var second = result.facts().get(1);
        assertEquals("12340.00", second.value());
        assertEquals("u_kWh", second.unitRef());
        assertEquals("2", second.decimals());
    }

    @Test
    void shouldTrimInstantTextAndIndexOnlyNumericUnits(@TempDir Path root) throws Exception {
        var registry = MappingRegistry.fromPath(Files.writeString(root.resolve("mapping.json"), """
            {"fieldMappings":{
                "name":{"concept":"ext:Name","type":"text","period":"instant"},
                "assets":{"concept":"ext:Assets","type":"numeric","period":"instant","unit":"EUR"}
            }}
            """));
        var envelope = report(
            new DisclosureFact("name", "  Example  AG\n", List.of(), null, null),
            new DisclosureFact("assets", "125", List.of(), null, null)
        );
        var result = new FactBuilder().build(envelope, registry, Map.of("name#1", "c1", "assets#2", "c1"));

        var name = result.facts().getFirst();
        assertEquals("Example  AG", name.value());
        assertNull(name.unitRef());
        assertNull(name.decimals());
        assertEquals(Map.of("assets", "u_EUR"), result.unitByField());
    }

    @Test
    void shouldRequireBothMappedAxisAndTypedValue(@TempDir Path root) throws Exception {
        var registry = MappingRegistry.fromPath(Files.writeString(root.resolve("mapping.json"), """
            {"fieldMappings":{"description":{"concept":"ext:Description","type":"text",
                "dimensions":[{"axis":"esrs:SiteAxis","typedDomain":"esrs:TYP"}]}}}
            """));
        var builder = new FactBuilder();
        var contexts = Map.of("description#1", "c1");
        var absent = report(new DisclosureFact("description", "Factory", List.of(), null, null));
        var missingAxis = assertThrows(IllegalArgumentException.class, () -> builder.build(absent, registry, contexts));
        assertTrue(missingAxis.getMessage().contains("Invalid dimension set"));

        var blank = new DimensionSelection("esrs:SiteAxis", null, "esrs:TYP", " ");
        var incomplete = report(new DisclosureFact("description", "Factory", List.of(blank), null, null));
        var missingValue = assertThrows(IllegalArgumentException.class,
            () -> builder.build(incomplete, registry, contexts));
        assertTrue(missingValue.getMessage().contains("Missing typed value for esrs:SiteAxis"));
    }

    @Test
    void shouldRequireUnitEvenForNilNumericFacts() throws Exception {
        String field = "company.totalEnergyConsumption";
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        Map<String, String> contexts = Map.of(field + "#1", "c1");
        FactBuilder builder = new FactBuilder();
        var missing = report(new DisclosureFact(field, " __NIL__ ", null, " ", null));
        assertThrows(IllegalArgumentException.class, () -> builder.build(missing, registry, contexts));
        var nil = report(new DisclosureFact(field, " __NIL__ ", null, null, null));
        var result = builder.build(nil, registry, contexts);
        assertEquals(FactBuilder.NIL_SENTINEL, result.facts().getFirst().value());
        assertEquals("u_kWh", result.facts().getFirst().unitRef());

        var zero = report(new DisclosureFact(field, "0", null, " ", null));
        var error = assertThrows(IllegalArgumentException.class, () -> builder.build(zero, registry, contexts));
        assertTrue(error.getMessage().contains("Missing numeric unit"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void shouldRequireSeparateContextForEachOccurrence(String secondContext) throws Exception {
        String field = "company.totalEnergyConsumption";
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        var envelope = report(new DisclosureFact(field, "10", List.of(), null, null),
            new DisclosureFact(field, "20", List.of(), null, null));
        var contexts = secondContext == null ? Map.of(field + "#1", "c1")
            : Map.of(field + "#1", "c1", field + "#2", secondContext);
        var error = assertThrows(IllegalArgumentException.class,
            () -> new FactBuilder().build(envelope, registry, contexts));
        assertTrue(error.getMessage().contains(field + "#2"));
    }

    @Test
    void shouldRejectUnexpectedDimensionOnUndimensionedFact() throws Exception {
        String field = "company.totalEnergyConsumption";
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        var dimensions = List.of(new DimensionSelection("esrs:RegionAxis", "esrs:EuropeMember"));
        var envelope = report(new DisclosureFact(field, "10", dimensions, null, null));
        var error = assertThrows(IllegalArgumentException.class,
            () -> new FactBuilder().build(envelope, registry, Map.of(field + "#1", "c1")));
        assertTrue(error.getMessage().contains("Invalid dimension set"));
    }

    @Test
    void shouldPreserveExternalMembersInOpenEnumeration(@TempDir Path root) throws Exception {
        Path mapping = Files.writeString(root.resolve("mapping.json"), """
            {"fieldMappings":{"region":{"concept":"ext:Region","type":"enumeration"}}}
            """);
        var registry = MappingRegistry.fromPath(mapping);
        var envelope = report(
            new DisclosureFact("region", " http://example.org#North ", List.of(), null, null),
            new DisclosureFact("region", "https://example.org#South", List.of(), null, null),
            new DisclosureFact("region", "ext:West", List.of(), null, null),
            new DisclosureFact("region", "https://example.org#South http://example.org/a,b#North esrs:West",
                List.of(), null, null)
        );
        var result = new FactBuilder().build(envelope, registry,
            Map.of("region#1", "c1", "region#2", "c2", "region#3", "c3", "region#4", "c4"));
        assertEquals(List.of("http://example.org#North", "https://example.org#South", "ext:West",
            "http://example.org/a,b#North https://example.org#South https://xbrl.efrag.org/taxonomy/esrs/2023-12-22#West"),
            result.facts().stream().map(XbrlFact::value).toList());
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
    void acceptsGlobalInstantWhenDurationMappingHasAnAssignedContext() throws Exception {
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
        assertEquals("c1", result.facts().getFirst().contextRef());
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

    @ParameterizedTest
    @ValueSource(strings = {"esrs:AbsoluteMember, esrs:RelativeMember",
        "esrs:RelativeMember\t esrs:AbsoluteMember esrs:RelativeMember",
        "esrs:RelativeMember;;esrs:AbsoluteMember"})
    void shouldNormalizeEnumerationSetInLexicalOrderWithoutDuplicates(String input) throws Exception {
        Path mappingFile = Files.createTempFile("factbuilder-enum-set", ".json");
        Files.writeString(mappingFile, ENUM_SET_MAPPING_JSON, StandardCharsets.UTF_8);

        ReportEnvelope envelope = new ReportEnvelope(
            new ReportingEntity("scheme", "id", "entity"),
            new ReportingPeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), false),
            List.of(new DisclosureFact("test.multiEnum", input, List.of(), null, null))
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

    @ParameterizedTest
    @ValueSource(strings = {"esrs:AbsoluteMember, esrs:InvalidMember", "\u2003"})
    void shouldRejectUnknownMembersAndUnicodeBlanksInRestrictedEnumeration(String input, @TempDir Path root)
            throws Exception {
        var registry = MappingRegistry.fromPath(Files.writeString(root.resolve("mapping.json"), ENUM_SET_MAPPING_JSON));
        var envelope = report(new DisclosureFact("test.multiEnum", input, List.of(), null, null));
        assertThrows(IllegalArgumentException.class,
            () -> new FactBuilder().build(envelope, registry, Map.of("test.multiEnum#1", "c1")));
    }
}
