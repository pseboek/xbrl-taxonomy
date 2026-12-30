package org.esrs.pipeline.ixbrl.embedding;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.esrs.pipeline.ixbrl.XmlText.escapeTemplateValue;
import static org.esrs.pipeline.ixbrl.XmlText.escapeXml;
import org.esrs.pipeline.mapping.LayoutSnapshot;
import org.esrs.pipeline.xbrl.context.ContextKey;
import org.esrs.pipeline.xbrl.fact.FactBuilder;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import org.esrs.pipeline.xbrl.unit.UnitCatalog;
import org.esrs.pipeline.xbrl.unit.UnitCatalog.UnitDefinition;

public class IxbrlEmbeddingService {
    private static final Pattern FACT_MARKER = Pattern.compile("\\{\\{(?:fact:([^{}]+)|facts:all)\\}\\}");
    private static final String DEFAULT_ESRS_NAMESPACE = "https://xbrl.efrag.org/taxonomy/esrs/2023-12-22";

    public String embed(String renderedTemplate,
                        List<XbrlFact> facts,
                        Path layoutMappingPath,
                        Map<ContextKey, String> contexts,
                        String schemaRefHref) throws IOException {
        return embed(
            renderedTemplate,
            facts,
            layoutMappingPath,
            contexts,
            schemaRefHref,
            DEFAULT_ESRS_NAMESPACE
        );
    }

    public String embed(String renderedTemplate,
                        List<XbrlFact> facts,
                        Path layoutMappingPath,
                        Map<ContextKey, String> contexts,
                        String schemaRefHref,
                        String esrsNamespace) throws IOException {
        return embed(renderedTemplate, facts, LayoutSnapshot.fromPath(layoutMappingPath),
            contexts, schemaRefHref, esrsNamespace);
    }

    public String embed(String renderedTemplate,
                        List<XbrlFact> facts,
                        LayoutSnapshot layout,
                        Map<ContextKey, String> contexts,
                        String schemaRefHref,
                        String esrsNamespace) throws IOException {
        Map<String, String> placeholderToField = layout.placeholderMappings();
        Map<String, StringJoiner> byField = new HashMap<>();
        List<String> rendered = new ArrayList<>(facts.size());
        StringBuilder hidden = new StringBuilder();
        for (XbrlFact fact : facts) {
            String value = asInlineFact(fact, layout, hidden, rendered.size() + 1);
            rendered.add(value);
            byField.computeIfAbsent(fact.field(), field -> new StringJoiner("<br />")).add(value);
        }

        String template = renderedTemplate.replace(
            "xmlns:esrs=\"" + DEFAULT_ESRS_NAMESPACE + "\"",
            "xmlns:esrs=\"" + escapeTemplateValue(esrsNamespace) + "\""
        );
        String result = TextBlockRenderer.render(template, placeholderToField, facts,
            part -> renderFacts(part, placeholderToField, facts, byField, rendered));
        return injectInlineHeader(result, contexts, collectUnits(facts), schemaRefHref, hidden.toString());
    }

    private String renderFacts(String part, Map<String, String> placeholderToField,
                               List<XbrlFact> facts, Map<String, StringJoiner> byField, List<String> rendered) {
        return FACT_MARKER.matcher(part).replaceAll(match -> {
            String key = match.group(1);
            if (key == null) {
                return Matcher.quoteReplacement(asInlineFactsTable(facts, rendered));
            }
            String field = placeholderToField.get(key);
            if (field == null) {
                return Matcher.quoteReplacement(match.group());
            }
            StringJoiner values = byField.get(field);
            return values == null ? "N/A" : Matcher.quoteReplacement(values.toString());
        });
    }

    public void writeOutput(Path outputPath, String content) throws IOException {
        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, content, StandardCharsets.UTF_8);
    }

    private String asInlineFact(XbrlFact fact, LayoutSnapshot layout, StringBuilder hidden, int index) {
        String name = escapeXml(fact.conceptQname());
        String context = escapeXml(fact.contextRef());
        String attributes = " name=\"" + name + "\" contextRef=\"" + context + "\"";
        if (fact.numeric()) {
            attributes += " unitRef=\"" + escapeXml(fact.unitRef()) + "\"";
        }
        String tag = fact.numeric() ? "ix:nonFraction" : "ix:nonNumeric";
        if (FactBuilder.NIL_SENTINEL.equals(fact.value())) {
            return "<" + tag + attributes + " xsi:nil=\"true\"></" + tag + ">";
        }
        if (fact.numeric()) {
            attributes += " decimals=\"" + (fact.decimals() == null ? "INF" : escapeXml(fact.decimals())) + "\"";
        } else if (fact.enumeration() && !layout.analysisEnumLabels().isEmpty()) {
            List<String> members = List.of(fact.value().split(" "));
            if (layout.analysisEnumLabels().keySet().containsAll(members)) {
                String id = "enum-" + index;
                hidden.append("<ix:nonNumeric id=\"").append(id).append("\"").append(attributes).append(">")
                    .append(escapeXml(fact.value())).append("</ix:nonNumeric>\n");
                String labels = String.join(", ", members.stream().map(layout.analysisEnumLabels()::get).toList());
                return "<span style=\"-esef-ix-hidden: " + id + ";\">" + escapeXml(labels) + "</span>";
            }
        }
        InlineValue value = InlineValue.of(fact, layout.formats().get(fact.field()));
        return value.prefix() + "<" + tag + attributes + value.attributes() + ">"
            + escapeXml(value.text()) + "</" + tag + ">" + value.suffix();
    }

    private String injectInlineHeader(String xhtml,
                                      Map<ContextKey, String> contexts,
                                      Map<String, UnitDefinition> units,
                                      String schemaRefHref, String hidden) {
        String bodyStart = "<body>";
        int bodyIndex = xhtml.indexOf(bodyStart);
        if (bodyIndex < 0) {
            return xhtml;
        }

        String header = buildHeader(contexts, units, schemaRefHref, hidden);
        int insertPos = bodyIndex + bodyStart.length();
        return xhtml.substring(0, insertPos) + "\n" + header + xhtml.substring(insertPos);
    }

    private String buildHeader(Map<ContextKey, String> contexts, Map<String, UnitDefinition> units,
                               String schemaRefHref, String hidden) {
        StringWriter out = new StringWriter();
        out.append("<div style=\"display:none\">\n");
        out.append("<ix:header>\n");
        if (!hidden.isEmpty()) {
            out.append("    <ix:hidden>\n").append(hidden).append("    </ix:hidden>\n");
        }
        out.append("    <ix:references>\n");
        out.append("        <link:schemaRef xlink:type=\"simple\" xlink:href=\"")
            .append(escapeXml(schemaRefHref))
            .append("\"/>\n");
        out.append("    </ix:references>\n");
        out.append("    <ix:resources>\n");

        for (Map.Entry<ContextKey, String> entry : contexts.entrySet()) {
            ContextKey key = entry.getKey();
            String id = entry.getValue();

            out.append("        <xbrli:context id=\"").append(escapeXml(id)).append("\">\n");
            out.append("            <xbrli:entity>\n");
            out.append("                <xbrli:identifier scheme=\"")
                .append(escapeXml(key.entityScheme()))
                .append("\">")
                .append(escapeXml(key.entityIdentifier()))
                .append("</xbrli:identifier>\n");
            out.append("            </xbrli:entity>\n");
            out.append("            <xbrli:period>\n");
            if (key.instant()) {
                out.append("                <xbrli:instant>")
                    .append(key.endDate().toString())
                    .append("</xbrli:instant>\n");
            } else {
                out.append("                <xbrli:startDate>")
                    .append(key.startDate().toString())
                    .append("</xbrli:startDate>\n");
                out.append("                <xbrli:endDate>")
                    .append(key.endDate().toString())
                    .append("</xbrli:endDate>\n");
            }
            out.append("            </xbrli:period>\n");

            if (key.hasDimensions()) {
                out.append("            <xbrli:scenario>\n");
                for (Map.Entry<String, String> dim : key.dimensions().entrySet()) {
                    out.append("                <xbrldi:explicitMember dimension=\"")
                        .append(escapeXml(dim.getKey()))
                        .append("\">")
                        .append(escapeXml(dim.getValue()))
                        .append("</xbrldi:explicitMember>\n");
                }
                for (var dim : key.typedDimensions().values()) {
                    out.append("                <xbrldi:typedMember dimension=\"")
                        .append(escapeXml(dim.axisQname())).append("\"><").append(dim.typedDomainQname())
                        .append(">").append(escapeXml(dim.typedValue()))
                        .append("</").append(dim.typedDomainQname()).append("></xbrldi:typedMember>\n");
                }
                out.append("            </xbrli:scenario>\n");
            }

            out.append("        </xbrli:context>\n");
        }

        for (Map.Entry<String, UnitDefinition> unit : units.entrySet()) {
            UnitDefinition definition = unit.getValue();
            out.append("        <xbrli:unit id=\"")
                .append(escapeXml(unit.getKey()))
                .append("\">\n");
            if (definition.isDivide()) {
                out.append("            <xbrli:divide>\n");
                out.append("                <xbrli:unitNumerator>\n");
                for (String measure : definition.numeratorMeasures()) {
                    out.append("                    <xbrli:measure>")
                        .append(escapeXml(measure))
                        .append("</xbrli:measure>\n");
                }
                out.append("                </xbrli:unitNumerator>\n");
                out.append("                <xbrli:unitDenominator>\n");
                for (String measure : definition.denominatorMeasures()) {
                    out.append("                    <xbrli:measure>")
                        .append(escapeXml(measure))
                        .append("</xbrli:measure>\n");
                }
                out.append("                </xbrli:unitDenominator>\n");
                out.append("            </xbrli:divide>\n");
            } else {
                for (String measure : definition.numeratorMeasures()) {
                    out.append("            <xbrli:measure>")
                        .append(escapeXml(measure))
                        .append("</xbrli:measure>\n");
                }
            }
            out.append("        </xbrli:unit>\n");
        }

        out.append("    </ix:resources>\n");
        out.append("</ix:header>\n");
        out.append("</div>\n");
        return out.toString();
    }

    private Map<String, UnitDefinition> collectUnits(List<XbrlFact> facts) {
        Map<String, UnitDefinition> unitMap = new LinkedHashMap<>();
        for (XbrlFact fact : facts) {
            if (fact.unitRef() == null) {
                continue;
            }
            String unitKey = fact.unitRef().startsWith("u_") ? fact.unitRef().substring(2) : fact.unitRef();
            unitMap.putIfAbsent(fact.unitRef(), UnitCatalog.resolve(unitKey));
        }
        return unitMap;
    }

    private String asInlineFactsTable(List<XbrlFact> facts, List<String> rendered) {
        StringWriter out = new StringWriter();
        out.append("<table class=\"facts-table\">\n");
        out.append("  <thead><tr><th>Feld</th><th>Konzept</th><th>Wert</th></tr></thead>\n");
        out.append("  <tbody>\n");
        int index = 0;
        for (XbrlFact fact : facts) {
            out.append("    <tr><td>")
                .append(escapeXml(fact.field()))
                .append("</td><td>")
                .append(escapeXml(fact.conceptQname()))
                .append("</td><td>")
                .append(rendered.get(index))
                .append("</td></tr>\n");
            index++;
        }
        out.append("  </tbody>\n");
        out.append("</table>");
        return out.toString();
    }
}
