package org.esrs.pipeline.ixbrl.embedding;

import java.io.StringReader;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.esrs.pipeline.ixbrl.template.IxbrlTemplateRenderer;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

class IxbrlEmbeddingServiceTest {
    private static final String IX = "http://www.xbrl.org/2013/inlineXBRL";

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void rendersLargeRepeatedFieldWithoutLosingOccurrences() throws Exception {
        int count = 10_000;
        List<XbrlFact> facts = IntStream.range(0, count)
            .mapToObj(i -> new XbrlFact("company.totalEnergyConsumption", "fact" + i, "esrs:Energy",
                "context" + i, "u_MWh", Integer.toString(i), "0", true, false))
            .toList();
        Document document = render("Load test", "ID", facts);
        NodeList values = document.getElementsByTagNameNS(IX, "nonFraction");
        assertEquals(count * 2, values.getLength());
        for (int i = 0; i < count * 2; i++) {
            Element element = (Element) values.item(i);
            assertEquals("context" + (i % count), element.getAttribute("contextRef"));
            assertEquals(Integer.toString(i % count), element.getTextContent());
        }
    }

    @Test
    void preservesOccurrencesInOrderInBothLayoutAndTable() throws Exception {
        Document document = render("Company", "ID", List.of(
            new XbrlFact("company.totalEnergyConsumption", "b", "esrs:Energy", "second", "u_MWh", "23", "0", true, false),
            new XbrlFact("company.totalEnergyConsumption", "a", "esrs:Energy", "first", "u_MWh", "17", "2", true, false)
        ));

        NodeList values = document.getElementsByTagNameNS(IX, "nonFraction");
        assertEquals(4, values.getLength());
        for (int i : List.of(0, 2)) {
            Element first = (Element) values.item(i);
            Element next = (Element) values.item(i + 1);
            assertEquals("23", first.getTextContent());
            assertEquals("second", first.getAttribute("contextRef"));
            assertEquals("17", next.getTextContent());
            assertEquals("first", next.getAttribute("contextRef"));
            assertEquals("2", next.getAttribute("decimals"));
            assertEquals("u_MWh", next.getAttribute("unitRef"));
        }
        assertEquals("N/A", document.getElementsByTagName("td").item(3).getTextContent());
    }

    @Test
    void treatsEntityAndFactValuesAsLiteralTextAcrossRenderingPasses() throws Exception {
        String name = "A & <B> {{entityIdentifier}} {{fact:energyConsumption}}";
        String identifier = "\"ID\" & {{periodEnd}} {{facts:all}}";
        String text = "<b>R&D</b> &amp; 'quotes' $1\\path {{fact:energyConsumption}} {{facts:all}}";
        Document document = render(name, identifier, List.of(
            new XbrlFact("governance.whistleblowerChannelDescription", "one", "esrs:Channel",
                "c1", null, text, null, false, false)
        ));

        assertEquals("Unternehmen: " + name + " (" + identifier + ")",
            document.getElementsByTagName("p").item(0).getTextContent());
        NodeList values = document.getElementsByTagNameNS(IX, "nonNumeric");
        assertEquals(2, values.getLength());
        assertEquals(text, values.item(0).getTextContent());
        assertEquals(text, values.item(1).getTextContent());
    }

    private Document render(String name, String identifier, List<XbrlFact> facts) throws Exception {
        ReportEnvelope envelope = new ReportEnvelope(new ReportingEntity("scheme", identifier, name),
            new ReportingPeriod(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), false), List.of());
        String template = new IxbrlTemplateRenderer().render(Path.of("templates", "report-base.xhtml"), envelope);
        String output = new IxbrlEmbeddingService().embed(template, facts,
            Path.of("mapping", "report-layout-map.json"), Map.of(), "taxonomy.xsd");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newNSInstance();
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(output)));
    }
}
