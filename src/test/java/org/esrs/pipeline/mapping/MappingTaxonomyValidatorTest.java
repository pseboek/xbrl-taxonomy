package org.esrs.pipeline.mapping;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class MappingTaxonomyValidatorTest {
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
