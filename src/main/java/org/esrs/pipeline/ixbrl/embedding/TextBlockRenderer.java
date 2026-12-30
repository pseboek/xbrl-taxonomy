package org.esrs.pipeline.ixbrl.embedding;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import static org.esrs.pipeline.ixbrl.XmlText.escapeXml;
import org.esrs.pipeline.xbrl.fact.FactBuilder;
import org.esrs.pipeline.xbrl.fact.XbrlFact;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

final class TextBlockRenderer {
    private static final Pattern BLOCK = Pattern.compile(
        "\\{\\{textblock:([^{}]+)}}(.*?)\\{\\{/textblock}}", Pattern.DOTALL);
    private static final Pattern INSERT = Pattern.compile("\\{\\{(fact|exclude):([^{}]+)}}");
    private static final String ID_PREFIX = "ix_text_page_";

    private TextBlockRenderer() {
    }

    static String render(String template, Map<String, String> layout, List<XbrlFact> facts,
                         UnaryOperator<String> renderFacts) {
        if (!template.contains("{{textblock") && !template.contains("{{/textblock")) {
            return renderFacts.apply(template);
        }
        if (template.contains(ID_PREFIX) || facts.stream().anyMatch(f -> f.contextRef().startsWith(ID_PREFIX))) {
            throw new IllegalArgumentException("Reserved continuation ID prefix: " + ID_PREFIX);
        }
        Map<String, List<XbrlFact>> fields = new HashMap<>();
        for (XbrlFact fact : facts) {
            fields.computeIfAbsent(fact.field(), ignored -> new ArrayList<>()).add(fact);
        }
        Map<String, List<Page>> chains = new HashMap<>();
        Matcher blocks = BLOCK.matcher(template);
        int sequence = 0;
        while (blocks.find()) {
            String key = blocks.group(1);
            XbrlFact outer = uniqueFact(fields, layout.get(key));
            if (outer.numeric() || outer.enumeration()) {
                throw new IllegalArgumentException("Expected text fact: " + key);
            }
            sequence++;
            String inline = insertFacts(blocks.group(2), outer, fields, layout, renderFacts);
            StringBuilder value = new StringBuilder();
            extract(parse(inline), value);
            Page page = new Page(ID_PREFIX + sequence, outer, inline, value.toString());
            chains.computeIfAbsent(key, ignored -> new ArrayList<>()).add(page);
        }
        Map<String, Deque<String>> rendered = new HashMap<>();
        chains.forEach((key, pages) -> rendered.put(key, chain(pages)));
        StringBuilder result = new StringBuilder();
        int start = 0;
        blocks.reset();
        while (blocks.find()) {
            result.append(outside(template.substring(start, blocks.start()), renderFacts));
            result.append(rendered.get(blocks.group(1)).removeFirst());
            start = blocks.end();
        }
        return result.append(outside(template.substring(start), renderFacts)).toString();
    }

    private static String insertFacts(String fragment, XbrlFact outer, Map<String, List<XbrlFact>> fields,
                                      Map<String, String> layout, UnaryOperator<String> renderFacts) {
        if (fragment.contains("<ix:") || INSERT.matcher(fragment).replaceAll("").contains("{{")) {
            throw new IllegalArgumentException("Unsupported inline markup in textblock");
        }
        // Resolve markers before decoding XML entities: escaped metadata must stay literal.
        return INSERT.matcher(fragment).replaceAll(match -> {
            String key = match.group(2);
            if ("exclude".equals(match.group(1))) {
                if (key.contains("<")) {
                    throw new IllegalArgumentException("Expected plain text in exclude marker");
                }
                return Matcher.quoteReplacement("<ix:exclude>" + key + "</ix:exclude>");
            }
            if (outer.equals(uniqueFact(fields, layout.get(key)))) {
                throw new IllegalArgumentException("Recursive textblock: " + outer.field());
            }
            return Matcher.quoteReplacement(renderFacts.apply(match.group()));
        });
    }

    private static String outside(String part, UnaryOperator<String> renderFacts) {
        if (part.contains("{{textblock") || part.contains("{{/textblock")) {
            throw new IllegalArgumentException("Unmatched textblock marker");
        }
        return renderFacts.apply(part);
    }

    private static XbrlFact uniqueFact(Map<String, List<XbrlFact>> fields, String field) {
        List<XbrlFact> matches = fields.get(field);
        if (matches == null || matches.size() != 1 || FactBuilder.NIL_SENTINEL.equals(matches.getFirst().value())) {
            throw new IllegalArgumentException("Expected one non-nil fact for textblock field: " + field);
        }
        return matches.getFirst();
    }

    private static Node parse(String fragment) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new InputSource(
                new StringReader("<page>" + fragment + "</page>"))).getDocumentElement();
        } catch (ParserConfigurationException | IOException | SAXException e) {
            throw new IllegalArgumentException("Invalid XHTML textblock fragment", e);
        }
    }

    private static Deque<String> chain(List<Page> pages) {
        XbrlFact fact = pages.getFirst().outer;
        StringBuilder extracted = new StringBuilder();
        Deque<String> result = new ArrayDeque<>();
        for (int i = 0; i < pages.size(); i++) {
            Page page = pages.get(i);
            extracted.append(page.value);
            String open = i == 0
                ? "<ix:nonNumeric name=\"" + escapeXml(fact.conceptQname()) + "\" contextRef=\""
                    + escapeXml(fact.contextRef()) + "\" escape=\"true\""
                : "<ix:continuation id=\"" + page.id + "\"";
            String next = i + 1 < pages.size() ? " continuedAt=\"" + pages.get(i + 1).id + "\"" : "";
            result.add(open + next + ">" + page.inline + (i == 0 ? "</ix:nonNumeric>" : "</ix:continuation>"));
        }
        if (!fact.value().contentEquals(extracted)) {
            throw new IllegalArgumentException("Textblock does not match XBRL value: " + fact.field());
        }
        return result;
    }

    private record Page(String id, XbrlFact outer, String inline, String value) {
    }

    // Reconstruct escape="true": preserve XHTML and visible nested values, never ix wrappers.
    private static void extract(Node parent, StringBuilder value) {
        List<String> children = switch (parent.getNodeName()) {
            case "page" -> List.of("p", "table");
            case "table" -> List.of("thead", "tbody", "tr");
            case "thead", "tbody" -> List.of("tr");
            case "tr" -> List.of("th", "td");
            case "p", "td", "th" -> List.of("strong", "em", "ix:exclude", "ix:nonFraction", "ix:nonNumeric");
            case "strong", "em" -> List.of("ix:exclude", "ix:nonFraction", "ix:nonNumeric");
            default -> List.of();
        };
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            String tag = node.getNodeName();
            if (node.getNodeType() == Node.TEXT_NODE) {
                String text = node.getNodeValue();
                if (!children.isEmpty() && !children.contains("ix:exclude") && !text.isBlank()) {
                    throw new IllegalArgumentException("Unexpected text under " + parent.getNodeName());
                }
                value.append(text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"));
            } else if (node.getNodeType() != Node.ELEMENT_NODE || !children.contains(tag)) {
                throw new IllegalArgumentException("Unsupported textblock markup: " + tag);
            } else if (tag.startsWith("ix:")) {
                if (!"ix:exclude".equals(tag)) {
                    extract(node, value);
                }
            } else {
                if (node.hasAttributes()) {
                    throw new IllegalArgumentException("Unsupported textblock attributes: " + tag);
                }
                value.append('<').append(tag).append('>');
                extract(node, value);
                value.append("</").append(tag).append('>');
            }
        }
    }
}
