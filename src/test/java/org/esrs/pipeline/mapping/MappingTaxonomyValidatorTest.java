package org.esrs.pipeline.mapping;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MappingTaxonomyValidatorTest {
    @Test
    void reportsSemanticErrorsTogetherOnlyForKnownTaxonomy(@TempDir Path root) throws Exception {
        var mapping = Files.writeString(root.resolve("mapping.json"), """
            {"fieldMappings":{
              "amount":{"concept":"esrs:Total","type":"numeric","period":"instant",
                "dimensions":[{"axis":"esrs:Axis","member":"esrs:Member"}]},
              "extension":{"concept":"custom:Item","type":"text"}
            }}
            """);
        var registry = MappingRegistry.fromPath(mapping);
        var validator = new MappingTaxonomyValidator();
        assertDoesNotThrow(() -> validator.validate(registry, root));
        var folder = Files.createDirectories(root.resolve("xbrl.efrag.org/taxonomy/esrs/2026-08-30"));
        Files.writeString(folder.resolve("esrs.xsd"), """
            <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" xmlns:xbrli="http://www.xbrl.org/2003/instance"
                       xmlns:xbrldt="http://xbrl.org/2005/xbrldt">
              <xs:element name="Total" abstract="true" xbrli:periodType="duration"/>
              <xs:element name="Axis" xbrldt:typedDomainRef="#domain"/>
              <xs:element name="Member" id="domain"/>
            </xs:schema>
            """);
        var error = assertThrows(IllegalArgumentException.class, () -> validator.validate(registry, root));
        assertTrue(error.getMessage().contains("concept is abstract=esrs:Total"));
        assertTrue(error.getMessage().contains("period mismatch: mapping=instant, taxonomy=duration"));
        assertTrue(error.getMessage().contains("expected typed member for esrs:Axis"));
        assertFalse(error.getMessage().contains("custom:Item"));
    }

    private static final Path DRAFT_TAXONOMY = Path.of(
        "specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026"
    );

    @Test
    void shouldValidateConceptAgainstConsolidatedDraftSchema() throws Exception {
        MappingRegistry registry = MappingRegistry.fromPath(
            Path.of("src/test/resources/mapping-draft-valid.json")
        );

        assertDoesNotThrow(() -> new MappingTaxonomyValidator().validate(registry, DRAFT_TAXONOMY));
    }

    @Test
    void shouldRejectConceptMissingFromConsolidatedDraftSchema() throws Exception {
        MappingRegistry registry = MappingRegistry.fromPath(
            Path.of("src/test/resources/mapping-draft-invalid.json")
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new MappingTaxonomyValidator().validate(registry, DRAFT_TAXONOMY)
        );
        assertTrue(exception.getMessage().contains("esrs:MissingDraftConcept"));
    }
}
