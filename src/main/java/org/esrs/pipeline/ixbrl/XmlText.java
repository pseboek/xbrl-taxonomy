package org.esrs.pipeline.ixbrl;

public final class XmlText {
    private XmlText() {
    }

    public static String escapeXml(String input) {
        if (input == null) {
            return "";
        }
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }

    public static String escapeTemplateValue(String input) {
        // Metadata is inserted before fact embedding. Keep braces literal across both passes.
        return escapeXml(input).replace("{", "&#123;");
    }
}
