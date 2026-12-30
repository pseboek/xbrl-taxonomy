package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConceptReferenceLoaderTest {
    @Test
    void prefersArelleCsvAndGroupsQuotedReferencesByConcept(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("esrs.xsd"));
        Files.writeString(root.resolve("ref_invalid.xml"), "not XML");
        Path output = Files.createDirectory(root.resolve("output"));
        Files.writeString(output.resolve("arelle-concept-reference.csv"), """
            ,,orphan,concept-reference
            ,esrs:Water,
            ,, Z ,concept-reference
            ,,"A, ""quoted"" part",http://www.xbrl.org/2003/arcrole/concept-reference
            ,,ignored,other
            ,,missing arcrole
            ,esrs:Air,
            ,esrs:Water,
            ,,Z,concept-reference
            """);

        Map<String, List<String>> references = ConceptReferenceLoader.load(root);
        assertEquals(List.of("esrs_Air", "esrs_Water"), List.copyOf(references.keySet()));
        assertEquals(List.of(), references.get("esrs_Air"));
        assertEquals(List.of("A, \"quoted\" part", "Z"), references.get("esrs_Water"));
    }

    @Test
    void mergesOnlyConceptReferenceArcsAcrossLinkbases(@TempDir Path root) throws IOException {
        Path base = Files.createDirectories(root.resolve("xbrl.efrag.org").resolve("taxonomy")
            .resolve("esrs").resolve("2026-08-30"));
        Files.createFile(base.resolve("esrs_cor.xsd"));
        Files.writeString(base.resolve("other.xml"), "not XML");
        String xml = """
            <linkbase xmlns="http://www.xbrl.org/2003/linkbase" xmlns:x="http://www.w3.org/1999/xlink"
                      xmlns:r="urn:parts">
              <loc x:label="loc" x:href="esrs.xsd#esrs:Water"/>
              <reference x:label="ref">
                <r:Name> ESRS </r:Name><r:Section> </r:Section><r:Paragraph>%s</r:Paragraph>
              </reference>
              <reference x:label="other"><r:Name>Ignored</r:Name></reference>
              <referenceArc x:from="loc" x:to="other" x:arcrole="concept-reference"/>
              <referenceArc x:from="loc" x:to="ref" x:arcrole="http://www.xbrl.org/2003/arcrole/concept-reference"/>
            </linkbase>
            """;
        Files.writeString(base.resolve("REF_one.XML"), xml.formatted("2"));
        Files.writeString(base.resolve("more-references.xml"), xml.formatted("1"));
        Files.writeString(base.resolve("ref_copy.xml"), xml.formatted("2"));

        assertEquals(Map.of("esrs_Water", List.of("Name=ESRS; Paragraph=1", "Name=ESRS; Paragraph=2")),
            ConceptReferenceLoader.load(root));
    }

    @Test
    void distinguishesMissingTaxonomyFromMalformedLinkbase(@TempDir Path root) throws IOException {
        assertEquals(Map.of(), ConceptReferenceLoader.load(root));
        Files.createFile(root.resolve("esrs.xsd"));
        Files.writeString(root.resolve("ref_invalid.xml"), "<linkbase>");
        assertThrows(IOException.class, () -> ConceptReferenceLoader.load(root));
    }
}
