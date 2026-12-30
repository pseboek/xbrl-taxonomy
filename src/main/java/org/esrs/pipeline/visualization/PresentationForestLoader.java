package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.esrs.pipeline.visualization.TaxonomySource.LINK_NS;
import static org.esrs.pipeline.visualization.TaxonomySource.XLINK_NS;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

final class PresentationForestLoader {
    private static final String PARENT_CHILD_ARCROLE = "http://www.xbrl.org/2003/arcrole/parent-child";

    private PresentationForestLoader() {
    }

    static PresentationForest load(Path taxonomyRoot) throws IOException {
        Path taxonomyBase = TaxonomySource.resolveTaxonomyBase(taxonomyRoot);
        if (!Files.exists(taxonomyBase)) {
            return new PresentationForest(List.of(), 0);
        }

        List<Path> files;
        try (var stream = Files.walk(taxonomyBase)) {
            files = stream
                .filter(Files::isRegularFile)
                .filter(path -> {
                    String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
                    return fileName.endsWith(".xml")
                        && (fileName.startsWith("pre_esrs_") || fileName.contains("presentation"));
                })
                .sorted()
                .toList();
        }

        List<PresentationRoleGraph> roles = new ArrayList<>();
        int nodeCount = 0;
        for (Path file : files) {
            Document document = TaxonomySource.parseXml(file);
            NodeList links = document.getElementsByTagNameNS(LINK_NS, "presentationLink");
            for (int i = 0; i < links.getLength(); i++) {
                PresentationRoleGraph role = parseRole(file, (Element) links.item(i));
                roles.add(role);
                nodeCount += role.nodeCount();
            }
        }
        return new PresentationForest(roles, nodeCount);
    }

    private static PresentationRoleGraph parseRole(Path file, Element link) {
        String roleUri = link.getAttributeNS(XLINK_NS, "role");
        Map<String, String> labelToQname = new LinkedHashMap<>();
        Map<String, List<PresentationArc>> outgoingArcs = new HashMap<>();
        Set<String> incomingLabels = new HashSet<>();

        NodeList children = link.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element child)) {
                continue;
            }
            String localName = child.getLocalName();
            if ("loc".equals(localName)) {
                String label = child.getAttributeNS(XLINK_NS, "label");
                String href = child.getAttributeNS(XLINK_NS, "href");
                labelToQname.put(label, TaxonomySource.extractQName(href));
            } else if ("presentationArc".equals(localName)
                    && PARENT_CHILD_ARCROLE.equals(child.getAttributeNS(XLINK_NS, "arcrole"))) {
                String from = child.getAttributeNS(XLINK_NS, "from");
                String to = child.getAttributeNS(XLINK_NS, "to");
                double order = parseOrder(child.getAttribute("order"));
                outgoingArcs.computeIfAbsent(from, key -> new ArrayList<>()).add(new PresentationArc(from, to, order));
                incomingLabels.add(to);
            }
        }

        for (List<PresentationArc> arcs : outgoingArcs.values()) {
            arcs.sort(Comparator.comparingDouble(PresentationArc::order).thenComparing(PresentationArc::to));
        }
        List<String> roots = labelToQname.keySet().stream()
            .filter(label -> !incomingLabels.contains(label))
            .sorted(Comparator.comparing(label -> humanize(labelToQname.get(label))))
            .toList();
        return new PresentationRoleGraph(roleUri, roleLabel(file, roleUri), labelToQname, outgoingArcs, roots);
    }

    private static double parseOrder(String order) {
        try {
            return Double.parseDouble(order);
        } catch (NumberFormatException ex) {
            return Double.MAX_VALUE;
        }
    }

    private static String roleLabel(Path file, String roleUri) {
        String fileName = file.getFileName().toString().replaceFirst("\\.xml$", "");
        if (roleUri == null || roleUri.isBlank()) {
            return humanize(fileName);
        }
        return humanize(fileName) + " | " + roleUri.substring(roleUri.lastIndexOf('/') + 1);
    }

    static String humanize(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String cleaned = value.replace('_', ' ');
        return cleaned.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").trim();
    }

    record PresentationForest(List<PresentationRoleGraph> roles, int nodeCount) {
        int roleCount() {
            return roles.size();
        }
    }

    record PresentationArc(String from, String to, double order) {
    }

    record PresentationRoleGraph(String roleUri,
                                 String displayLabel,
                                 Map<String, String> labelToQname,
                                 Map<String, List<PresentationArc>> outgoingArcs,
                                 List<String> rootLabels) {
        List<PresentationArc> children(String label) {
            return outgoingArcs.getOrDefault(label, List.of());
        }

        String qname(String label) {
            return labelToQname.getOrDefault(label, label);
        }

        int nodeCount() {
            return labelToQname.size();
        }

        String searchText() {
            return roleUri + " " + displayLabel + " " + String.join(" ", labelToQname.values());
        }

        boolean anyConcept(Predicate<String> matches) {
            Set<String> visited = new HashSet<>();
            for (String root : rootLabels) {
                if (anyConcept(root, matches, visited)) {
                    return true;
                }
            }
            return false;
        }

        private boolean anyConcept(String label, Predicate<String> matches, Set<String> visited) {
            if (!visited.add(label)) {
                return false;
            }
            if (matches.test(TaxonomySource.normalizeConceptKey(qname(label)))) {
                return true;
            }
            for (PresentationArc arc : children(label)) {
                if (anyConcept(arc.to(), matches, visited)) {
                    return true;
                }
            }
            return false;
        }
    }
}
