package org.esrs.pipeline.ixbrl.embedding;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.esrs.pipeline.mapping.LayoutSnapshot;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;
import org.esrs.pipeline.xbrl.context.ContextKey;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import org.esrs.pipeline.xbrl.serializer.XbrlInstanceWriter;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

class TextBlockRendererTest {
    private static final String NAMESPACE = "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30";
    private static final String SCHEMA = "../specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/"
        + "xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd";
    private static final String CONCEPT = "esrs:ActionsAndResourcesInRelationToClimateChangeMitigationAndAdaptationTextBlock";
    private static final String VALUE = "<p><strong>R&amp;D</strong></p><table><tr><th>Count</th></tr></table>"
        + "<table><tr><th></th></tr><tr><td>12</td></tr></table>";
    private static final XbrlFact BLOCK = new XbrlFact("report", "a", CONCEPT, "ctx", null, VALUE, null, false, false);
    private static final XbrlFact COUNT = new XbrlFact("employees", "b",
        "esrs:DisclosureOfTheTotalNumberOfNonEmployeesHeadCountInTheUndertakingSOwnWorkforceAverageOfThePeriod",
        "ctx", "u_count", "12", "0", true, false);
    private static final LayoutSnapshot LAYOUT = new LayoutSnapshot(Map.of("note", "report", "count", "employees"));

    @Test
    void chainsPagesWithExcludedTableHeaderAndNestedFact() throws Exception {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        var contexts = Map.of(new ContextKey("https://example.org", "company", start, end, false, Map.of()), "ctx");
        var facts = List.of(BLOCK, COUNT);
        String template = Files.readString(Path.of("templates", "report-base.xhtml"));
        template = template.substring(template.indexOf("<html"), template.indexOf("<head>"))
            + "<head><title>Textblock</title></head><body><div>"
            + page("<p><strong>R&amp;D</strong></p>") + "<p>Page 2</p>"
            + page("<table><tr><th>Count</th></tr></table>") + "<p>Page 3</p>"
            + page("<table><tr><th>{{exclude:Count}}</th></tr><tr><td>{{fact:count}}</td></tr></table>")
            + "</div></body></html>";
        String output = new IxbrlEmbeddingService().embed(template, facts, LAYOUT, contexts, SCHEMA, NAMESPACE);
        var builder = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder();
        var document = builder.parse(new InputSource(new StringReader(output)));
        var block = (Element) document.getElementsByTagName("ix:nonNumeric").item(0);
        var continuations = document.getElementsByTagName("ix:continuation");
        assertEquals(2, continuations.getLength());
        var second = (Element) continuations.item(0);
        var third = (Element) continuations.item(1);
        assertEquals("true", block.getAttribute("escape"));
        assertEquals("R&D", block.getElementsByTagName("strong").item(0).getTextContent());
        assertEquals(second.getAttribute("id"), block.getAttribute("continuedAt"));
        assertEquals(third.getAttribute("id"), second.getAttribute("continuedAt"));
        assertFalse(third.hasAttribute("continuedAt"));
        assertEquals("Count", third.getElementsByTagName("ix:exclude").item(0).getTextContent());
        assertEquals("12", third.getElementsByTagName("ix:nonFraction").item(0).getTextContent());

        var envelope = new ReportEnvelope(new ReportingEntity("https://example.org", "company", "Company"),
            new ReportingPeriod(start, end, false), List.of());
        Path instance = Path.of("target", "textblock.xbrl");
        new XbrlInstanceWriter().write(instance, envelope, contexts, facts, SCHEMA, NAMESPACE);
        Files.writeString(Path.of("target", "textblock.xhtml"), output);
        assertEquals(VALUE, builder.parse(instance.toFile()).getElementsByTagName(CONCEPT).item(0).getTextContent());
    }

    @Test
    void rejectsNumericOuterFactsAndContinuationIdCollisions() {
        var numeric = assertThrows(IllegalArgumentException.class,
            () -> render("{{textblock:count}}<p>12</p>{{/textblock}}", List.of(COUNT)));
        assertEquals("Expected text fact: count", numeric.getMessage());
        var collision = assertThrows(IllegalArgumentException.class,
            () -> render("<p id=\"ix_text_page_2\"/>" + page(VALUE), List.of(BLOCK)));
        assertEquals("Reserved continuation ID prefix: ix_text_page_", collision.getMessage());
    }

    @ParameterizedTest
    @CsvSource({
        "<p>{{exclude:<em>label</em>}}</p>, Expected plain text in exclude marker",
        "<p>unclosed, Invalid XHTML textblock fragment",
        "<table>text</table>, Unexpected text under table"
    })
    void reportsMalformedTextblocksBeforeComparingValues(String fragment, String expected) {
        var error = assertThrows(IllegalArgumentException.class, () -> render(page(fragment), List.of(BLOCK)));
        assertEquals(expected, error.getMessage());
    }

    @Test
    void rejectsUnsafeMarkupAmbiguityAndDivergentValues() {
        for (String fragment : List.of("<script>unsafe</script>", "<p onclick=\"x\">A</p>",
                "<table>{{fact:count}}</table>", "<p>{{fact:note}}</p>", "<p>{{fact:unknown}}</p>",
                "<p><ix:exclude>Bypass</ix:exclude></p>")) {
            var unsafe = new XbrlFact("report", "a", CONCEPT, "ctx", null, fragment, null, false, false);
            assertThrows(IllegalArgumentException.class, () -> render(page(fragment), List.of(unsafe, COUNT)));
        }
        assertThrows(IllegalArgumentException.class, () -> render(page("<p>Other</p>"), List.of(BLOCK)));
        assertThrows(IllegalArgumentException.class, () -> render(page(VALUE), List.of(BLOCK, BLOCK)));
        assertThrows(IllegalArgumentException.class, () -> render("{{textblock:note}}", List.of(BLOCK)));
    }

    @Test
    void doesNotTurnEscapedMetadataIntoNestedMarkers() throws Exception {
        var outer = new XbrlFact("report", "a", CONCEPT, "ctx", null, "<p>{{fact:count}}</p>", null, false, false);
        String output = render(page("<p>&#123;&#123;fact:count}}</p>"), List.of(outer, COUNT));
        assertFalse(output.contains("<ix:nonFraction"));
    }

    @Test
    void keepsNestedFactTextLiteralAndDoesNotReprocessMarkers() throws Exception {
        String text = "A & <em> {{fact:note}}";
        var nested = new XbrlFact("employees", "b", "esrs:Label", "ctx", null, text, null, false, false);
        String expected = "<p>A &amp; &lt;em&gt; {{fact:note}}</p>";
        var outer = new XbrlFact("report", "a", CONCEPT, "ctx", null, expected, null, false, false);
        String result = render(page("<p>{{fact:count}}</p>"), List.of(outer, nested));
        assertEquals("<ix:nonNumeric name=\"" + CONCEPT + "\" contextRef=\"ctx\" escape=\"true\"><p>"
            + "<ix:nonNumeric name=\"esrs:Label\" contextRef=\"ctx\">A &amp; &lt;em&gt; {{fact:note}}"
            + "</ix:nonNumeric></p></ix:nonNumeric>", result);
    }

    private String page(String value) {
        return "{{textblock:note}}" + value + "{{/textblock}}";
    }

    private String render(String template, List<XbrlFact> facts) throws Exception {
        return new IxbrlEmbeddingService().embed(template, facts, LAYOUT, Map.of(), SCHEMA, NAMESPACE);
    }
}
