package org.esrs.pipeline.ixbrl.embedding;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.esrs.pipeline.mapping.LayoutSnapshot;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InlineFormatsTest {
    @TempDir Path root;

    @Test
    void rejectsFormatsIncompatibleWithFactType() throws Exception {
        Path layout = Files.writeString(root.resolve("layout.json"), """
            {"placeholders":{},"formats":{"energy":{"format":"boolean-de"},"flag":{"format":"num-dot-decimal"}}}
            """);
        for (var fact : List.of(number("energy", "10"), text("flag", "true"))) {
            var error = assertThrows(IllegalArgumentException.class, () -> new IxbrlEmbeddingService()
                .embed("<body>{{facts:all}}</body>", List.of(fact), layout, Map.of(), "test.xsd"));
            assertEquals("Incompatible layout format for field: " + fact.field(), error.getMessage());
        }
    }

    @Test
    void rendersExactValuesInBothPlacementsAndLinksOneHiddenEnum() throws Exception {
        Path layout = Files.writeString(root.resolve("layout.json"), """
            {"placeholders":{"energy":"energy","kind":"kind"},
             "formats":{
               "energy":{"format":"num-comma-decimal","scale":3,"zeroAsDash":true},
               "rate":{"format":"num-dot-decimal","percentage":true},
               "date":{"format":"date-day-monthname-year-de"},
               "day":{"format":"date-day-month-year"},
               "flag":{"format":"boolean-de"}},
             "analysisEnumLabels":{"urn:test#A":"A & B","urn:test#C":"<C>"}}
            """);
        List<XbrlFact> facts = List.of(
            number("energy", "-1234567.89"), number("energy", "__NIL__"), number("energy", "0.00"),
            number("rate", "12.3456"), number("plain", "-3.20"),
            text("date", "2026-03-31"), text("day", "2024-02-29"),
            text("flag", "true"), text("flag", "false"),
            new XbrlFact("kind", "kind#1", "esrs:Kind", "c1", null, "urn:test#A urn:test#C", null, false, true)
        );
        String html = new IxbrlEmbeddingService().embed(
            "<body>{{fact:energy}}{{fact:kind}}{{facts:all}}</body>", facts, layout, Map.of(), "test.xsd");
        assertEquals(2, html.split("sign=\"-\" scale=\"3\">1\\.234,56789</ix:nonFraction>", -1).length - 1);
        assertTrue(html.contains("unitRef=\"u_ratio\" xsi:nil=\"true\"></ix:nonFraction>"));
        assertTrue(html.contains("format=\"ixt:fixed-zero\">–</ix:nonFraction>"));
        assertTrue(html.contains("format=\"ixt:num-dot-decimal\" scale=\"-2\">1,234.56</ix:nonFraction> %"));
        assertTrue(html.contains("-<ix:nonFraction name=\"esrs:plain\" contextRef=\"c1\" unitRef=\"u_ratio\""
            + " decimals=\"2\" sign=\"-\">3.20</ix:nonFraction>"));
        assertTrue(html.contains("format=\"ixt:date-day-monthname-year-de\">31. März 2026"));
        assertTrue(html.contains("format=\"ixt:date-day-month-year\">29.02.2024"));
        assertTrue(html.contains("format=\"ixt:fixed-true\">Ja"));
        assertTrue(html.contains("format=\"ixt:fixed-false\">Nein"));
        assertTrue(html.contains("<ix:hidden>\n<ix:nonNumeric id=\"enum-10\""));
        assertEquals(1, html.split("urn:test#A urn:test#C", -1).length - 1);
        assertEquals(2, html.split("-esef-ix-hidden: enum-10;", -1).length - 1);
        assertTrue(html.contains("A &amp; B, &lt;C&gt;"));
        assertFalse(html.contains("__NIL__"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"format\":\"unknown\"", "\"format\":\"boolean-de\",\"scale\":3",
        "\"format\":\"num-dot-decimal\",\"percentage\":true,\"scale\":2"})
    void rejectsAmbiguousOrUnsupportedFormats(String settings) throws Exception {
        Path layout = Files.writeString(root.resolve("layout.json"),
            "{\"placeholders\":{},\"formats\":{\"field\":{" + settings + "}}}");
        assertThrows(IllegalArgumentException.class, () -> LayoutSnapshot.fromPath(layout));
    }

    private XbrlFact number(String field, String value) {
        return new XbrlFact(field, field + "#" + value, "esrs:" + field, "c1", "u_ratio", value, "2", true, false);
    }

    private XbrlFact text(String field, String value) {
        return new XbrlFact(field, field + "#" + value, "esrs:" + field, "c1", null, value, null, false, false);
    }
}
