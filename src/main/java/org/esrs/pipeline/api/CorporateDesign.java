package org.esrs.pipeline.api;

/** A local font family and opaque RGB colors for the report stylesheet, not arbitrary CSS. */
public record CorporateDesign(String fontFamily, String textColor, String backgroundColor, String accentColor) {
    public CorporateDesign {
        if (fontFamily == null || !fontFamily.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{0,79}")) {
            throw new IllegalArgumentException("Expected a single local font family.");
        }
        validateColor(textColor);
        validateColor(backgroundColor);
        validateColor(accentColor);
    }

    private static void validateColor(String color) {
        if (color == null || !color.matches("#[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Expected a color in #RRGGBB format.");
        }
    }
}
