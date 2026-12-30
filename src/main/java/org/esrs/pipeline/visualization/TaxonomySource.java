package org.esrs.pipeline.visualization;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

final class TaxonomySource {
    static final String LINK_NS = "http://www.xbrl.org/2003/linkbase";
    static final String XLINK_NS = "http://www.w3.org/1999/xlink";

    private TaxonomySource() {
    }

    static Path resolveTaxonomyBase(Path taxonomyRoot) {
        Path esrs = taxonomyRoot.resolve("xbrl.efrag.org").resolve("taxonomy").resolve("esrs");
        Path defaultBase = esrs.resolve("2023-12-22");
        for (Path candidate : List.of(taxonomyRoot, defaultBase, esrs.resolve("2026-08-30"))) {
            if (Files.exists(candidate.resolve("esrs_cor.xsd"))
                || Files.exists(candidate.resolve("common").resolve("esrs_cor.xsd"))
                || Files.exists(candidate.resolve("esrs.xsd"))) {
                return candidate;
            }
        }
        return defaultBase;
    }

    static Document parseXml(Path file) throws IOException {
        return parseXmlText(Files.readString(file, StandardCharsets.UTF_8), "presentation linkbase: " + file);
    }

    static Document parseXmlText(String xml, String source) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Failed to parse " + source, e);
        }
    }

    static String extractQName(String href) {
        int hash = href.lastIndexOf('#');
        if (hash >= 0 && hash < href.length() - 1) {
            return href.substring(hash + 1);
        }
        return href;
    }

    static String normalizeConceptKey(String value) {
        return value == null ? "" : value.replace(':', '_');
    }
}
