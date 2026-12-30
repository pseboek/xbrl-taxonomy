package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.esrs.pipeline.visualization.TaxonomySource.LINK_NS;
import static org.esrs.pipeline.visualization.TaxonomySource.XLINK_NS;
import static org.esrs.pipeline.visualization.TaxonomySource.normalizeConceptKey;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

final class ConceptReferenceLoader {
    private static final String CONCEPT_REFERENCE = "http://www.xbrl.org/2003/arcrole/concept-reference";

    private ConceptReferenceLoader() {
    }

    static Map<String, List<String>> load(Path taxonomyRoot) throws IOException {
        Map<String, Set<String>> references = new TreeMap<>();
        Path csv = taxonomyRoot.resolve("output").resolve("arelle-concept-reference.csv");
        if (Files.exists(csv)) {
            collectCsv(csv, references);
        } else {
            Path base = TaxonomySource.resolveTaxonomyBase(taxonomyRoot);
            if (!Files.exists(base)) {
                return Map.of();
            }
            try (Stream<Path> files = Files.walk(base)) {
                for (Path file : files.filter(Files::isRegularFile)
                    .filter(ConceptReferenceLoader::isReferenceXml).toList()) {
                    collectXml(file, references);
                }
            }
        }

        Map<String, List<String>> result = new TreeMap<>();
        references.forEach((concept, values) -> result.put(concept, new ArrayList<>(values)));
        return result;
    }

    private static void collectCsv(Path csv, Map<String, Set<String>> references) throws IOException {
        Set<String> current = null;
        for (String line : Files.readAllLines(csv, StandardCharsets.UTF_8)) {
            List<String> columns = parseCsvLine(line);
            if (columns.size() < 3) {
                continue;
            }
            String concept = columns.get(1);
            if (concept.startsWith("esrs:")) {
                current = references.computeIfAbsent(normalizeConceptKey(concept), key -> new TreeSet<>());
                continue;
            }
            String text = columns.get(2).trim();
            if (current != null && !text.isBlank() && columns.size() > 3
                && columns.get(3).contains("concept-reference")) {
                current.add(text);
            }
        }
    }

    private static List<String> parseCsvLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                values.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        values.add(current.toString());
        return values;
    }

    static boolean isReferenceName(String fileName) {
        return fileName.startsWith("ref_") || fileName.contains("reference");
    }

    private static boolean isReferenceXml(Path file) {
        String fileName = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return fileName.endsWith(".xml") && isReferenceName(fileName);
    }

    private static void collectXml(Path file, Map<String, Set<String>> references) throws IOException {
        Document document = TaxonomySource.parseXml(file);
        Map<String, String> conceptsByLocator = new HashMap<>();
        Map<String, String> resourcesByLabel = new HashMap<>();

        NodeList locators = document.getElementsByTagNameNS(LINK_NS, "loc");
        for (int index = 0; index < locators.getLength(); index++) {
            Element locator = (Element) locators.item(index);
            String label = locator.getAttributeNS(XLINK_NS, "label");
            String href = locator.getAttributeNS(XLINK_NS, "href");
            if (!label.isBlank() && !href.isBlank()) {
                conceptsByLocator.put(label, normalizeConceptKey(TaxonomySource.extractQName(href)));
            }
        }

        NodeList resources = document.getElementsByTagNameNS(LINK_NS, "reference");
        for (int index = 0; index < resources.getLength(); index++) {
            Element resource = (Element) resources.item(index);
            String label = resource.getAttributeNS(XLINK_NS, "label");
            String reference = referenceText(resource);
            if (!label.isBlank() && !reference.isBlank()) {
                resourcesByLabel.put(label, reference);
            }
        }

        NodeList arcs = document.getElementsByTagNameNS(LINK_NS, "referenceArc");
        for (int index = 0; index < arcs.getLength(); index++) {
            Element arc = (Element) arcs.item(index);
            if (!CONCEPT_REFERENCE.equals(arc.getAttributeNS(XLINK_NS, "arcrole"))) {
                continue;
            }
            String concept = conceptsByLocator.get(arc.getAttributeNS(XLINK_NS, "from"));
            String reference = resourcesByLabel.get(arc.getAttributeNS(XLINK_NS, "to"));
            if (concept != null && reference != null) {
                references.computeIfAbsent(concept, key -> new TreeSet<>()).add(reference);
            }
        }
    }

    private static String referenceText(Element reference) {
        List<String> values = new ArrayList<>();
        NodeList children = reference.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            if (children.item(index) instanceof Element element) {
                String value = element.getTextContent();
                if (value != null && !value.isBlank()) {
                    values.add(element.getLocalName() + "=" + value.trim());
                }
            }
        }
        return String.join("; ", values);
    }
}
