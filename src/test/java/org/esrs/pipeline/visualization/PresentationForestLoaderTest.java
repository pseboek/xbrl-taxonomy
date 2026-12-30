package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.esrs.pipeline.visualization.PresentationForestLoader.PresentationArc;
import org.esrs.pipeline.visualization.PresentationForestLoader.PresentationRoleGraph;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PresentationForestLoaderTest {
    @Test
    void ordersFilesAndKeepsEachLinkIsolated(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("esrs.xsd"));
        Files.writeString(root.resolve("unrelated.xml"), "ignored");
        writeLinkbase(root.resolve("pre_esrs_last.xml"), """
            <presentationLink><loc x:label="a" x:href="#Final"/></presentationLink>
            """);
        writeLinkbase(Files.createDirectory(root.resolve("links")).resolve("firstPresentation.xml"), """
            <presentationLink x:role="https://example.org/First">
              <loc x:label="a" x:href="schema.xsd#Alpha"/>
            </presentationLink>
            <presentationLink x:role="https://example.org/Second">
              <loc x:label="a" x:href="#Beta"/>
            </presentationLink>
            """);

        var forest = PresentationForestLoader.load(root);
        assertEquals(3, forest.nodeCount());
        assertEquals(List.of("first Presentation | First", "first Presentation | Second", "pre esrs last"),
            forest.roles().stream().map(PresentationRoleGraph::displayLabel).toList());
        assertEquals(List.of("Alpha", "Beta", "Final"), forest.roles().stream().map(role -> role.qname("a")).toList());
    }

    @Test
    void sortsRootsAndParentChildArcsWithMissingTargetsAndInvalidOrders(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("esrs.xsd"));
        writeLinkbase(root.resolve("presentation.xml"), """
            <presentationLink>
              <loc x:label="first" x:href="#Zebra"/>
              <loc x:label="second" x:href="#Alpha"/>
              <loc x:label="b" x:href="#Child"/>
              <presentationArc x:from="first" x:to="second" x:arcrole="other"/>
              <presentationArc x:from="first" x:to="c" x:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
              <presentationArc x:from="first" x:to="b" order="1.5" x:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
              <presentationArc x:from="first" x:to="a" order="bad" x:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
            </presentationLink>
            """);

        var role = PresentationForestLoader.load(root).roles().getFirst();
        assertEquals(List.of("second", "first"), role.rootLabels());
        assertEquals(List.of(new PresentationArc("first", "b", 1.5),
            new PresentationArc("first", "a", Double.MAX_VALUE),
            new PresentationArc("first", "c", Double.MAX_VALUE)), role.children("first"));
        assertEquals("a", role.qname("a"));
        assertTrue(role.children("a").isEmpty());
    }

    @Test
    void traversesReachableCyclesButSkipsRootlessComponents(@TempDir Path root) throws IOException {
        Files.createFile(root.resolve("esrs.xsd"));
        writeLinkbase(root.resolve("presentation.xml"), """
            <presentationLink>
              <loc x:label="root" x:href="#Root"/>
              <loc x:label="a" x:href="#esrs:Child"/>
              <loc x:label="b" x:href="#Detached"/>
              <presentationArc x:from="root" x:to="a" x:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
              <presentationArc x:from="a" x:to="a" x:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
              <presentationArc x:from="b" x:to="b" x:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
            </presentationLink>
            """);

        var role = PresentationForestLoader.load(root).roles().getFirst();
        assertTrue(role.anyConcept("esrs_Child"::equals));
        assertFalse(role.anyConcept("Detached"::equals));
    }

    @Test
    void distinguishesMissingTaxonomyFromMalformedPresentation(@TempDir Path root) throws IOException {
        assertEquals(0, PresentationForestLoader.load(root).roleCount());
        Files.createFile(root.resolve("esrs.xsd"));
        Files.writeString(root.resolve("presentation.xml"), "<linkbase>");
        assertThrows(IOException.class, () -> PresentationForestLoader.load(root));
    }

    private static void writeLinkbase(Path file, String links) throws IOException {
        Files.writeString(file, """
            <linkbase xmlns="http://www.xbrl.org/2003/linkbase" xmlns:x="http://www.w3.org/1999/xlink">
              %s
            </linkbase>
            """.formatted(links));
    }
}
