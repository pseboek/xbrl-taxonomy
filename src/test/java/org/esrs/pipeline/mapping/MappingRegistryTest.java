package org.esrs.pipeline.mapping;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MappingRegistryTest {
    @Test
    void classpathMappingsDistinguishMissingFieldsFromMissingResources() throws IOException {
        var registry = MappingRegistry.fromResource("/mapping-draft-valid.json");
        assertEquals("kWh", registry.getRequired("company.totalEnergyConsumption").unit());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> registry.getRequired("unknown"))
            .getMessage().contains("unknown"));
        assertTrue(assertThrows(IOException.class, () -> MappingRegistry.fromResource("/missing.json"))
            .getMessage().contains("/missing.json"));
    }

    @Test
    void reportsMissingImportsAndCyclesThroughNormalizedPaths(@TempDir Path root) throws IOException {
        Path mapping = Files.writeString(root.resolve("mapping.json"), """
            {"imports":["base.json"],"fieldMappings":{}}
            """);
        assertTrue(assertThrows(IOException.class, () -> MappingRegistry.fromPath(mapping))
            .getMessage().contains("base.json"));
        Files.writeString(root.resolve("base.json"), """
            {"imports":["./mapping.json"],"fieldMappings":{}}
            """);
        assertTrue(assertThrows(IOException.class, () -> MappingRegistry.fromPath(mapping))
            .getMessage().contains("Cyclic mapping import"));
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "{\"fieldMappings\":{},\"fieldMappings\":{}}", "{\"fieldMappings\":{}} {}"})
    void rejectsEmptyOrAmbiguousJsonWithSourceName(String content, @TempDir Path root) throws IOException {
        Path mapping = Files.writeString(root.resolve("invalid.json"), content);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> MappingRegistry.fromPath(mapping))
            .getMessage().contains("invalid.json"));
    }

    @Test
    void rejectsUnsupportedPeriodInImportedMapping(@TempDir Path root) throws IOException {
        Path mapping = Files.writeString(root.resolve("mapping.json"), """
            {"imports":["base.json"],"fieldMappings":{}}
            """);
        Files.writeString(root.resolve("base.json"), """
            {"fieldMappings":{"name":{"concept":"ext:Name","type":"text","period":"year"}}}
            """);
        var error = assertThrows(IllegalArgumentException.class, () -> MappingRegistry.fromPath(mapping));
        assertTrue(error.getMessage().contains("period"));
    }

    @Test
    void shouldLoadMappingsFromJson() throws Exception {
        MappingRegistry registry = MappingRegistry.fromPath(Path.of("mapping/map-esrs-2023-12-22.json"));
        MappingEntry entry = registry.getRequired("company.totalEnergyConsumption");
        assertEquals("esrs:EnergyConsumptionRelatedToOwnOperations", entry.concept());
        assertEquals("numeric", entry.type());

        MappingEntry textEntry = registry.getRequired("governance.whistleblowerChannelDescription");
        assertEquals("text", textEntry.type());
        assertNotNull(textEntry.concept());
    }
}
