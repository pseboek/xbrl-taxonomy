package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

final class ExternalSchemaAnalysis {
    private static final Logger LOG = LoggerFactory.getLogger(ExternalSchemaAnalysis.class);
    private static final HttpClient EXTERNAL_SCHEMA_CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();
    private static final String XS_NS = "http://www.w3.org/2001/XMLSchema";
    private static final Pattern NUMERIC_TYPE = Pattern.compile(".*(decimal|integer|int|long|short|byte|double|float|number|amount|percent).*");
    private static final Pattern DATE_TYPE = Pattern.compile(".*(date|time|year|duration).*");
    private static final Pattern BOOLEAN_TYPE = Pattern.compile(".*(boolean|bool).*");
    private static final Pattern REFERENCE_TYPE = Pattern.compile(".*(qname|uri|href|reference).*");
    private static final Pattern TEXT_TYPE = Pattern.compile(".*(string|text|token|normalized).*");
    private static final Pattern XMLNS = Pattern.compile("xmlns(?::([A-Za-z0-9_-]+))?=\"([^\"]+)\"");
    private static final Pattern SCHEMA_LOCATION = Pattern.compile("(?:<xsd:import|<xs:import|<xsd:include|<xs:include)[^>]*schemaLocation=\"([^\"]+)\"[^>]*>");

    private final Map<String, ExternalSchemaReference> references = new TreeMap<>();

    void collectReferences(Path file, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        Matcher xmlnsMatcher = XMLNS.matcher(text);
        while (xmlnsMatcher.find()) {
            String namespace = xmlnsMatcher.group(2).trim();
            if (namespace.isBlank() || namespace.startsWith(XS_NS)
                || namespace.startsWith("https://xbrl.efrag.org/taxonomy/esrs/")
                || namespace.startsWith("http://www.efrag.org/esrs")) {
                continue;
            }
            addReference(namespace, inferSchemaLocationHint(namespace), file);
        }
        Matcher schemaLocationMatcher = SCHEMA_LOCATION.matcher(text);
        while (schemaLocationMatcher.find()) {
            String location = schemaLocationMatcher.group(1).trim();
            String namespace = namespaceForSchemaLocation(location);
            if (namespace != null) {
                addReference(namespace, location, file);
            }
        }
    }

    private void addReference(String namespace, String location, Path file) {
        references.computeIfAbsent(namespace, key -> new ExternalSchemaReference(
            namespace, location, classifyExternalSchema(namespace), file.getFileName().toString()));
    }

    Inventory analyze(Path taxonomyBase) {
        SchemaIndex index = new SchemaIndex();
        Map<String, String> responseCache = new HashMap<>();
        for (ExternalSchemaReference reference : references.values()) {
            String location = reference.schemaLocation();
            if (location == null || !location.startsWith("http")) {
                continue;
            }
            String xsdText = responseCache.get(location);
            String status = "loaded";
            if (xsdText == null) {
                try {
                    HttpRequest request = HttpRequest.newBuilder(URI.create(location))
                        .timeout(Duration.ofSeconds(5))
                        .header("Accept", "application/xml, text/xml, */*")
                        .GET()
                        .build();
                    HttpResponse<String> response = EXTERNAL_SCHEMA_CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        xsdText = response.body();
                        responseCache.put(location, xsdText);
                    } else {
                        status = "HTTP " + response.statusCode();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    status = "interrupted";
                } catch (IOException | IllegalArgumentException e) {
                    status = "unavailable";
                }
            }
            if (xsdText == null || xsdText.isBlank()) {
                index.addType(new ExternalSchemaType(reference.namespace(), "(Schema nicht geladen)", "unbekannt", "-", location, "-", status));
                continue;
            }
            try {
                Document document = parseXmlText(xsdText, location);
                String targetNamespace = document.getDocumentElement().getAttribute("targetNamespace");
                if (targetNamespace.isBlank()) targetNamespace = reference.namespace();
                index.collectEdges(document, targetNamespace, location);
                index.collectTypes(document, targetNamespace, location);
                index.collectSubstitutions(document, targetNamespace, location);
            } catch (IOException e) {
                index.addType(new ExternalSchemaType(reference.namespace(), "(XSD nicht parsebar)", "unbekannt", "-", location, "-", "parse error"));
            }
        }
        index.mergeLocalSchemas(taxonomyBase);
        return index.inventory(List.copyOf(references.values()));
    }

    private static Document parseXmlText(String xml, String source) throws IOException {
        return TaxonomySource.parseXmlText(xml, "external schema: " + source);
    }

    private static final class SchemaIndex {
        private final Map<String, ExternalSchemaType> types = new TreeMap<>();
        private final Map<String, ExternalSchemaEdge> edges = new TreeMap<>();
        private final Map<String, ExternalSchemaSubstitution> substitutions = new TreeMap<>();

        private Inventory inventory(List<ExternalSchemaReference> references) {
            List<ExternalSchemaType> sortedTypes = new ArrayList<>(types.values());
            sortedTypes.sort(Comparator.comparing(ExternalSchemaType::namespace).thenComparing(ExternalSchemaType::name));
            List<ExternalSchemaEdge> sortedEdges = new ArrayList<>(edges.values());
            sortedEdges.sort(Comparator.comparing(ExternalSchemaEdge::source).thenComparing(ExternalSchemaEdge::target));
            return new Inventory(references, sortedTypes, sortedEdges, new ArrayList<>(substitutions.values()));
        }

        private void mergeLocalSchemas(Path taxonomyBase) {
            if (taxonomyBase == null || !Files.exists(taxonomyBase)) {
                return;
            }
            try (Stream<Path> stream = Files.walk(taxonomyBase)) {
                for (Path file : stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xsd")).toList()) {
                    try {
                        Document document = parseXmlText(Files.readString(file, StandardCharsets.UTF_8), file.toString());
                        String namespace = document.getDocumentElement().getAttribute("targetNamespace");
                        // Only the type inventory substitutes the file URI for an absent namespace.
                        collectTypes(document, namespace.isBlank() ? file.toUri().toString() : namespace, file.toString());
                        collectSubstitutions(document, namespace, file.toString());
                    } catch (IOException e) {
                        LOG.warn("Skipping local schema {} in visualization inventory: {}", file, e.getMessage());
                    }
                }
            } catch (IOException e) {
                LOG.warn("Cannot scan local schemas in {} for visualization inventory: {}", taxonomyBase, e.getMessage());
            }
        }

        private void addType(ExternalSchemaType type) {
            types.putIfAbsent(type.namespace() + "|" + type.name(), type);
        }

        private void collectTypes(Document document, String namespace, String source) {
            collectTypeNodes(document.getElementsByTagNameNS(XS_NS, "simpleType"), namespace, source, false);
            collectTypeNodes(document.getElementsByTagNameNS(XS_NS, "complexType"), namespace, source, true);
            NodeList nodes = document.getElementsByTagNameNS(XS_NS, "element");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element element = (Element) nodes.item(i);
                String name = element.getAttribute("name");
                if (name.isBlank()) continue;
                String type = element.getAttribute("type");
                String substitutionGroup = element.getAttribute("substitutionGroup");
                String base = !type.isBlank() ? type : !substitutionGroup.isBlank() ? substitutionGroup : "-";
                String category = classifyExternalType(name, base, false, false);
                if (!substitutionGroup.isBlank()) {
                    category = "element/substitution";
                } else if (!type.isBlank()) {
                    category = "element";
                }
                String facets = Boolean.parseBoolean(element.getAttribute("abstract")) ? "abstract" : "-";
                addType(new ExternalSchemaType(namespace, name, category, base, source, facets, "loaded"));
            }
        }

        private void collectTypeNodes(NodeList nodes, String namespace, String source, boolean complex) {
            for (int i = 0; i < nodes.getLength(); i++) {
                Element typeElement = (Element) nodes.item(i);
                String name = typeElement.getAttribute("name");
                if (name.isBlank()) continue;
                NodeList restrictions = typeElement.getElementsByTagNameNS(XS_NS, "restriction");
                NodeList extensions = typeElement.getElementsByTagNameNS(XS_NS, "extension");
                String base = restrictions.getLength() > 0 ? ((Element) restrictions.item(0)).getAttribute("base")
                    : extensions.getLength() > 0 ? ((Element) extensions.item(0)).getAttribute("base") : "-";
                NodeList enumerations = typeElement.getElementsByTagNameNS(XS_NS, "enumeration");
                String facets = enumerations.getLength() > 0 ? "enumeration(" + enumerations.getLength() + ")" : collectFacetSummary(typeElement);
                String category = classifyExternalType(name, base, complex, enumerations.getLength() > 0);
                addType(new ExternalSchemaType(namespace, name, category, base, source, facets, "loaded"));
            }
        }

        private void collectSubstitutions(Document document, String namespace, String source) {
            NodeList nodes = document.getElementsByTagNameNS(XS_NS, "element");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element element = (Element) nodes.item(i);
                String substitutionGroup = element.getAttribute("substitutionGroup");
                if (substitutionGroup.isBlank()) continue;
                String name = element.getAttribute("name");
                substitutions.putIfAbsent(namespace + "|" + name + "|" + substitutionGroup, new ExternalSchemaSubstitution(
                    namespace, name, element.getAttribute("type"), substitutionGroup,
                    Boolean.parseBoolean(element.getAttribute("abstract")), source));
            }
        }

        private void collectEdges(Document document, String sourceNamespace, String source) {
            for (String localName : List.of("import", "include")) {
                NodeList nodes = document.getElementsByTagNameNS(XS_NS, localName);
                for (int i = 0; i < nodes.getLength(); i++) {
                    Element element = (Element) nodes.item(i);
                    String target = element.getAttribute("namespace");
                    if (target.isBlank()) target = element.getAttribute("schemaLocation");
                    if (!target.isBlank()) {
                        edges.putIfAbsent(sourceNamespace + "|" + target + "|" + localName,
                            new ExternalSchemaEdge(sourceNamespace, target, localName, source));
                    }
                }
            }
        }
    }

    private static String collectFacetSummary(Element typeElement) {
        List<String> facets = new ArrayList<>();
        for (String facet : List.of("length", "minLength", "maxLength", "pattern", "minInclusive", "maxInclusive", "fractionDigits")) {
            if (typeElement.getElementsByTagNameNS(XS_NS, facet).getLength() > 0) facets.add(facet);
        }
        return facets.isEmpty() ? "-" : String.join(", ", facets);
    }

    private static String classifyExternalType(String name, String base, boolean complex, boolean enumeration) {
        String value = (name + " " + base).toLowerCase(Locale.ROOT);
        if (enumeration) return "enumeration";
        if (NUMERIC_TYPE.matcher(value).matches()) return "numerisch";
        if (DATE_TYPE.matcher(value).matches()) return "datum/zeit";
        if (BOOLEAN_TYPE.matcher(value).matches()) return "boolean";
        if (REFERENCE_TYPE.matcher(value).matches()) return "referenz/qname";
        if (complex) return "komplex";
        if (TEXT_TYPE.matcher(value).matches()) return "string/text";
        return "unbekannt";
    }

    private static String inferSchemaLocationHint(String namespace) {
        if (namespace.contains("/dtr/type/")) return "https://www.xbrl.org/dtr/type/2022-03-31/types.xsd";
        if (namespace.contains("/2003/linkbase")) return "https://www.xbrl.org/2003/xbrl-linkbase-2003-12-31.xsd";
        if (namespace.contains("/1999/xlink")) return "https://www.w3.org/1999/xlink.xsd";
        if (namespace.contains("/2005/xbrldt")) return "http://www.xbrl.org/2005/xbrldt-2005.xsd";
        return "-";
    }

    private static String classifyExternalSchema(String namespace) {
        if (namespace.contains("/dtr/type/")) return "DTR type namespace";
        if (namespace.contains("/2003/linkbase")) return "XBRL linkbase namespace";
        if (namespace.contains("/1999/xlink")) return "XLink namespace";
        if (namespace.contains("/2005/xbrldt")) return "XBRL dimensions namespace";
        return "external schema reference";
    }

    private static String namespaceForSchemaLocation(String schemaLocation) {
        if (schemaLocation.contains("dtr/type/2022-03-31")) return "http://www.xbrl.org/dtr/type/2022-03-31";
        if (schemaLocation.contains("xbrl-linkbase-2003") || schemaLocation.contains("/2003/linkbase")) {
            return "http://www.xbrl.org/2003/linkbase";
        }
        if (schemaLocation.contains("1999/xlink")) return "http://www.w3.org/1999/xlink";
        if (schemaLocation.contains("xbrldt")) return "http://xbrl.org/2005/xbrldt";
        return null;
    }

    record ExternalSchemaReference(String namespace, String schemaLocation, String kind, String source) {
    }

    record ExternalSchemaType(String namespace, String name, String category, String base,
                              String source, String facets, String status) {
    }

    record ExternalSchemaSubstitution(String namespace, String element, String type, String substitutionGroup,
                                      boolean abstractElement, String source) {
    }

    record ExternalSchemaEdge(String source, String target, String relation, String location) {
    }

    record Inventory(List<ExternalSchemaReference> references, List<ExternalSchemaType> types,
                     List<ExternalSchemaEdge> edges, List<ExternalSchemaSubstitution> substitutions) {
    }
}
