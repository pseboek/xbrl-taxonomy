package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.esrs.pipeline.EsrsPipelineApplication;
import org.esrs.pipeline.mapping.MappingRegistry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TaxonomyVisualizationAnalysisTest {
    @TempDir
    Path root;

    @Test
    void classifiesLocalSchemaTypesAndSummarizesDistinctFacetsAndSubstitutions() throws IOException {
        Files.writeString(root.resolve("esrs.xsd"), """
            <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" xmlns:local="urn:local">
              <xs:import namespace="http://xbrl.org/2005/xbrldt" schemaLocation="xbrldt.xsd"/>
              <xs:import namespace="urn:local" schemaLocation="types.xsd"/>
            </xs:schema>
            """);
        Files.writeString(root.resolve("xbrldt.xsd"), """
            <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" xmlns:xbrli="http://www.xbrl.org/2003/instance"
                       targetNamespace="http://xbrl.org/2005/xbrldt">
              <xs:element name="hypercubeItem" abstract="true" substitutionGroup="xbrli:item" type="xbrli:stringItemType"/>
              <xs:element name="fact" substitutionGroup="xbrli:item"/>
            </xs:schema>
            """);
        Files.writeString(root.resolve("types.xsd"), """
            <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" targetNamespace="urn:local">
              <xs:simpleType name="Grade"><xs:restriction base="xs:integer">
                <xs:enumeration value="1"/><xs:enumeration value="2"/>
              </xs:restriction></xs:simpleType>
              <xs:simpleType name="Ratio"><xs:restriction base="xs:decimal">
                <xs:minInclusive value="0"/><xs:maxInclusive value="1"/><xs:fractionDigits value="2"/>
              </xs:restriction></xs:simpleType>
              <xs:simpleType name="Code"><xs:restriction base="xs:token">
                <xs:minLength value="1"/><xs:maxLength value="4"/>
                <xs:pattern value="[A-Z]+"/><xs:pattern value="[0-9]+"/>
              </xs:restriction></xs:simpleType>
              <xs:complexType name="Schedule"><xs:simpleContent>
                <xs:extension base="xs:date"/>
              </xs:simpleContent></xs:complexType>
              <xs:complexType name="Record"/>
              <xs:simpleType name="Flag"><xs:restriction base="xs:boolean"/></xs:simpleType>
              <xs:simpleType name="Key"><xs:restriction base="xs:QName"/></xs:simpleType>
            </xs:schema>
            """);
        export("{}", "{}");

        assertRow("external-schemas", "XBRL dimensions namespace", "http://xbrl.org/2005/xbrldt", "xbrldt.xsd", "esrs.xsd");
        assertRow("external-schemas", "xbrli:item", "hypercubeItem", "xbrli:stringItemType", "http://xbrl.org/2005/xbrldt", "ja");
        assertRow("external-schemas", "element/substitution", "http://xbrl.org/2005/xbrldt:fact", "xbrli:item", "-", "loaded");
        assertRow("external-schemas", "enumeration", "urn:local:Grade", "xs:integer", "enumeration(2)", "loaded");
        assertRow("external-schemas", "urn:local:Grade", "2");
        assertRow("external-schemas", "numerisch", "urn:local:Ratio", "xs:decimal", "minInclusive, maxInclusive, fractionDigits", "loaded");
        assertRow("external-schemas", "string/text", "urn:local:Code", "xs:token", "minLength, maxLength, pattern", "loaded");
        assertRow("external-schemas", "pattern", "1");
        assertRow("external-schemas", "datum/zeit", "urn:local:Schedule", "xs:date", "-", "loaded");
        assertRow("external-schemas", "komplex", "urn:local:Record", "-", "-", "loaded");
        assertRow("external-schemas", "boolean", "urn:local:Flag", "xs:boolean", "-", "loaded");
        assertRow("external-schemas", "referenz/qname", "urn:local:Key", "xs:QName", "-", "loaded");
    }

    @Test
    void countsDuplicateDimensionalArcsButListsEachMemberOnceEvenInCycles() {
        DimensionalAnalysis analysis = new DimensionalAnalysis();
        String prefix = "http://xbrl.org/int/dim/arcrole/";
        analysis.acceptArc("Cube", "Axis", prefix + "hypercube-dimension");
        analysis.acceptArc("Axis", "Domain", prefix + "dimension-domain");
        analysis.acceptArc("Domain", "B", prefix + "domain-member");
        analysis.acceptArc("Domain", "B", prefix + "domain-member");
        analysis.acceptArc("B", "A", prefix + "domain-member");
        analysis.acceptArc("A", "B", prefix + "domain-member");
        analysis.acceptArc("Domain", "Other", "urn:other/domain-member");

        var metadata = analysis.hypercubeMetadata();
        assertEquals(6, metadata.relationCount());
        assertEquals(List.of("B"), metadata.cubes().get(0).membersPerDomain().get("Domain"));
        assertEquals(List.of("A", "B"), analysis.transitiveDomainMembers().get("Domain"));
    }

    @Test
    void distinguishesDirectCubeMembersFromTransitiveEnumerationValues() throws IOException {
        Files.writeString(root.resolve("esrs.xsd"), """
            <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" xmlns:enum2="urn:enum2" xmlns:esrs="urn:esrs">
              <xs:element name="Locations" type="enum2:enumerationSetItemType" enum2:domain="esrs:Region" enum2:linkrole="urn:geo"/>
              <xs:element name="Home" type="enum2:enumerationItemType" enum2:domain="esrs:Region"/>
              <xs:element name="Other" type="xs:string"/>
            </xs:schema>
            """);
        linkbase("dim_regions.xml", """
            <link:definitionLink>
              %s
            </link:definitionLink>
            """.formatted(String.join("\n",
                arc("all", "Report", "Cube"),
                arc("notAll", "Home", "Cube"),
                arc("hypercube-dimension", "Cube", "RegionAxis"),
                arc("hypercube-dimension", "Cube", "SectorAxis"),
                arc("hypercube-dimension", "Cube", "YearAxis"),
                arc("dimension-domain", "RegionAxis", "Region"),
                arc("dimension-domain", "SectorAxis", "Sector"),
                arc("domain-member", "Region", "North"),
                arc("domain-member", "Region", "South"),
                arc("domain-member", "North", "Shared"),
                arc("domain-member", "South", "Shared"),
                arc("domain-member", "Sector", "A"),
                arc("domain-member", "Sector", "B"),
                arc("domain-member", "Sector", "C"),
                arc("dimension-default", "RegionAxis", "North"),
                arc("dimension-default", "SectorAxis", "A"),
                arc("dimension-default", "SectorAxis", "B"))));
        linkbase("presentation.xml", """
            <link:presentationLink xlink:role="urn:report">
              <link:loc xlink:label="root" xlink:href="esrs.xsd#esrs_Report"/>
              <link:loc xlink:label="child" xlink:href="esrs.xsd#esrs_Locations"/>
              <link:presentationArc xlink:from="root" xlink:to="child" xlink:arcrole="http://www.xbrl.org/2003/arcrole/parent-child"/>
            </link:presentationLink>
            """);
        export("""
            {"geo":{"concept":"esrs:Locations","type":"enumeration","allowedValues":["esrs:North","esrs:West"]},
             "extra":{"concept":"esrs:Extra","type":"text","dimensions":[{"axis":"esrs:YearAxis","member":"esrs:Current"}]}}
            """, """
            {"second":"geo","first":"geo"}
            """);

        assertRow("intersection", "esrs_Cube", "esrs_RegionAxis", "esrs_SectorAxis", "2", "3", "6");
        assertRow("intersection-risk", "esrs_Cube", "esrs_RegionAxis", "esrs_SectorAxis", "6", "9");
        assertRow("intersection", "esrs_Cube", "esrs_RegionAxis", "esrs_YearAxis", "2", "1", "2");
        assertRow("dimension-cooccurrence", "esrs_RegionAxis", "esrs_SectorAxis", "1");
        assertRow("default-member-quality", "esrs_Cube", "esrs_RegionAxis", "1", "1", "ok");
        assertRow("default-member-quality", "esrs_Cube", "esrs_SectorAxis", "1", "2", "conflict");
        assertRow("default-member-quality", "esrs_Cube", "esrs_YearAxis", "0", "0", "missing");
        assertRow("enum-domain-validity", "esrs:Region", "2", "1", "esrs:North, esrs:Shared, esrs:South, esrs:West");
        String enums = page("enumeration");
        assertTrue(enums.contains("enum2:set | domain=esrs:Region | linkrole=urn:geo"));
        assertTrue(enums.contains("enum2:item | domain=esrs:Region"));
        assertRow("coverage", "esrs:Locations", "ja", "ja", "ja", "ja", "geo", "first, second");
        assertRow("coverage", "esrs:Home", "nein", "nein", "ja", "ja", "-", "-");
        assertRow("coverage", "esrs:Other", "nein", "nein", "nein", "nein", "-", "-");
        assertRow("coverage", "esrs:Extra", "ja", "nein", "nein", "ja", "extra", "-");
        assertTrue(page("graph").contains("\"esrs_Locations\":{theme:\"region\""));
    }

    @Test
    void countsFormulaMentionsButDeduplicatesRulesAndCalculationEdges() throws IOException {
        Files.writeString(root.resolve("esrs.xsd"), """
            <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema">
              <xs:element name="Total" type="xs:decimal"/>
            </xs:schema>
            """);
        linkbase("cal_total.xml", """
            <link:calculationLink>
              <link:loc xlink:label="sum" xlink:href="esrs.xsd#esrs_Total"/>
              <link:loc xlink:label="part" xlink:href="esrs.xsd#esrs_E1_Part"/>
              <link:calculationArc xlink:from="sum" xlink:to="part"/>
              <link:calculationArc xlink:from="sum" xlink:to="part"/>
              <link:calculationArc xlink:from="sum" xlink:to="esrs_Adjustment"/>
            </link:calculationLink>
            """);
        Files.writeString(root.resolve("formula.xml"), """
            <rule>esrs:Total esrs:Total esrs:Adjustment esrs:A esrs:B esrs:C esrs:D esrs:E esrs:F esrs:G esrs:H esrs:I</rule>
            """);
        linkbase("ref_total.xml", """
            <link:referenceLink>
              <link:loc xlink:label="sum" xlink:href="esrs.xsd#esrs_Total"/>
              <link:reference xlink:label="source"><Name>ESRS E1</Name><Paragraph>7 &amp; 8</Paragraph></link:reference>
              <link:referenceArc xlink:from="sum" xlink:to="source" xlink:arcrole="http://www.xbrl.org/2003/arcrole/concept-reference"/>
            </link:referenceLink>
            """);
        export("""
            {"energy.total":{"concept":"esrs:Total","type":"numeric","period":"duration","unit":"MWh",
              "dimensions":[{"axis":"esrs:Energy-Source","member":"esrs:Solar"}]}}
            """, """
            {"kpi":"energy.total"}
            """);

        assertRow("calculation", "esrs:Total", "2", "2", "energy.total");
        assertRow("calculation", "esrs_Adjustment", "1", "1", "-");
        assertRow("calculation", "esrs_E1_Part", "1", "0", "-");
        assertRow("calculation", "esrs_I", "0", "1", "-");
        assertRow("rule-coverage-matrix", "formula.xml", "esrs:Total", "ja", "energy.total");
        assertRow("rule-coverage-matrix", "formula.xml", "esrs:Adjustment", "nein", "-");
        assertTrue(page("validation").contains("data-hidden-count=\"1\""));
        String reference = page("reference");
        assertTrue(reference.contains("Name=ESRS E1; Paragraph=7 &amp; 8"));
        assertTrue(reference.contains("id=\"esrs_Total\""));
        assertTrue(page("impact-heatmap").contains("href=\"report-reference.html#esrs_Total\""));
        assertTrue(reference.contains("energy.total"));
        assertTrue(reference.contains("kpi"));
        String graph = page("graph");
        assertTrue(graph.contains("{s:\"esrs_Total\",t:\"esrs_E1_Part\",layer:\"calculation\"}"));
        assertTrue(graph.contains("\"esrs_E1_Part\":{theme:\"e1\""));
        assertTrue(graph.contains("\"esrs_Total\":{theme:\"energy-source\""));
        assertTrue(graph.contains("energy.total esrs:total numeric duration mwh"));
        assertTrue(graph.contains("domains:\"energy-source, solar\""));
        assertFalse(graph.contains("s:\"sum\""));
    }

    @Test
    void limitsDenseGraphLayersWithoutDroppingOtherLayersOrCountingDuplicateEdges() throws IOException {
        Files.writeString(root.resolve("esrs.xsd"), "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/>");
        StringBuilder labels = new StringBuilder();
        String first = "<link:labelArc xlink:from=\"esrs_Title\" xlink:to=\"label0\"/>";
        labels.append(first);
        for (int i = 0; i < 181; i++) {
            labels.append("<link:labelArc xlink:from=\"esrs_Title\" xlink:to=\"label").append(i).append("\"/>");
        }
        linkbase("lab_titles.xml", labels.toString());
        linkbase("def_titles.xml", """
            <link:definitionArc xlink:from="esrs_Title" xlink:to="label0"/>
            <link:definitionArc xlink:from="esrs_Title"/>
            """);
        export("{}", "{}");

        String graph = page("graph");
        assertEquals(70, Pattern.compile("layer:\"label\"").matcher(graph).results().count());
        assertTrue(graph.contains("{s:\"esrs_Title\",t:\"label69\",layer:\"label\"}"));
        assertFalse(graph.contains("\"label70\""));
        assertTrue(graph.contains("{s:\"esrs_Title\",t:\"label0\",layer:\"definition\"}"));
        assertFalse(graph.contains("t:\"\",layer:\"definition\""));
    }

    @Test
    void misspelledCommandDoesNotStartAReportRun() {
        var error = assertThrows(IllegalArgumentException.class,
            () -> EsrsPipelineApplication.main(new String[] {"visualiztions"}));
        assertTrue(error.getMessage().contains("visualiztions"));
    }

    @Test
    void visualizationCommandRejectsMissingPaths() {
        var error = assertThrows(IllegalArgumentException.class,
            () -> EsrsPipelineApplication.main(new String[] {"visualizations"}));
        assertTrue(error.getMessage().contains("<mapping> <layout-map> <taxonomy-root> <output-html>"));
    }

    @Test
    void visualizationCommandRetainsMappingCoverageWithoutATaxonomyPackage() throws Exception {
        Path mapping = Files.writeString(root.resolve("mapping.json"), """
            {"fieldMappings":{"status":{"concept":"esrs:Status","type":"enumeration","enumerationDomain":"esrs:State"}}}
            """);
        Path layout = Files.writeString(root.resolve("layout.json"), "{\"placeholders\":{}}");
        EsrsPipelineApplication.main(new String[] {"Visualizations", mapping.toString(), layout.toString(),
            root.toString(), root.resolve("report.html").toString()});
        assertTrue(Files.readString(root.resolve("report.html")).contains("report-coverage.html"));
        assertRow("coverage", "esrs:Status", "ja", "nein", "ja", "nein", "status", "-");
        assertTrue(page("coverage").contains("id=\"esrs_Status\""));
        assertTrue(page("traceability-matrix").contains("id=\"esrs_Status\""));
        assertTrue(page("concept-backlog").contains("href=\"report-traceability-matrix.html#esrs_Status\""));
        assertTrue(page("impact-heatmap").contains("href=\"report-coverage.html#esrs_Status\""));
        assertFalse(page("impact-heatmap").contains("report-reference.html#"));
        assertRow("enum-domain-validity", "esrs:State", "1", "1", "-");
        assertTrue(page("external-schemas").contains("Keine externen Schemas gefunden."));
        assertTrue(page("graph").contains("const edges=[];"));
    }

    private void export(String fields, String layout) throws IOException {
        Path mapping = Files.writeString(root.resolve("mapping.json"), "{\"fieldMappings\":" + fields + "}");
        Path placeholders = Files.writeString(root.resolve("layout.json"), "{\"placeholders\":" + layout + "}");
        new TaxonomyVisualizationExporter().export(MappingRegistry.fromPath(mapping), root, placeholders, root.resolve("report.html"));
    }

    private void linkbase(String name, String content) throws IOException {
        // Single-quoted declarations keep the exporter's external schema scanner offline.
        Files.writeString(root.resolve(name), """
            <link:linkbase xmlns:link='http://www.xbrl.org/2003/linkbase' xmlns:xlink='http://www.w3.org/1999/xlink'>
              %s
            </link:linkbase>
            """.formatted(content));
    }

    private static String arc(String role, String from, String to) {
        return """
            <link:definitionArc xlink:arcrole="http://xbrl.org/int/dim/arcrole/%s" xlink:from="esrs_%s" xlink:to="esrs_%s"/>
            """.formatted(role, from, to);
    }

    private String page(String name) throws IOException {
        return Files.readString(root.resolve("report-" + name + ".html"));
    }

    private void assertRow(String report, String... cells) throws IOException {
        List<String> rows = Pattern.compile("<tr\\b[^>]*>(.*?)</tr>", Pattern.DOTALL).matcher(page(report)).results()
            .map(match -> match.group(1).replace("</td><td>", "|").replaceAll("<[^>]+>", ""))
            .toList();
        String expected = String.join("|", cells);
        assertEquals(1, rows.stream().filter(expected::equals).count(), () -> report + ": expected " + expected + " once in " + rows);
    }
}
