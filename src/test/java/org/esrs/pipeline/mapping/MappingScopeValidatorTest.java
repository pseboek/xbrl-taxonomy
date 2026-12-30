package org.esrs.pipeline.mapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MappingScopeValidatorTest {
    @Test
    void malformedRulesCannotDisableScopeChecks(@TempDir Path directory) throws Exception {
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2026-08-30.json"));
        MappingScopeValidator validator = new MappingScopeValidator();
        for (String invalid : new String[] {"{}", "{\"requiredField\":[]}", "{\"requiredFields\":\"x\"}",
            "{\"minimumMappedFields\":-1}", "{\"minimumMappedFields\":1.5}",
            "{\"requiredTemplateFields\":[\"company.totalEnergyConsumption\",\"company.totalEnergyConsumption\"]}"}) {
            Path scope = Files.writeString(directory.resolve("scope.json"), invalid);
            assertThrows(IllegalArgumentException.class,
                () -> validator.validate(registry, Path.of("mapping/report-layout-map.json"), scope), invalid);
        }
    }

    @Test
    void reportsAllMissingRequirements(@TempDir Path directory) throws Exception {
        Path scope = Files.writeString(directory.resolve("scope.json"), """
            {"minimumMappedFields":100, "requiredFields":["absent.mapping"], "requiredTemplateFields":["absent.layout"]}
            """);
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2026-08-30.json"));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> new MappingScopeValidator().validate(registry, Path.of("mapping/report-layout-map.json"), scope));
        assertTrue(error.getMessage().contains("below minimum"));
        assertTrue(error.getMessage().contains("absent.mapping"));
        assertTrue(error.getMessage().contains("absent.layout"));
    }

    @Test
    void shouldValidateConfiguredScopeSuccessfully() throws Exception {
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        MappingScopeValidator validator = new MappingScopeValidator();

        assertDoesNotThrow(() -> validator.validate(
            registry,
            Path.of("mapping/report-layout-map.json"),
            Path.of("mapping/scopes/esrs-full-scope.json")
        ));
    }
}
