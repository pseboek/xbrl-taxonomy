package org.esrs.pipeline.model;

import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DimensionSelection(String axisQname, String memberQname, String typedDomainQname, String typedValue) {
    private static final Set<String> DOMAINS = Set.of("esrs:TYP", "esrs:LIT", "esrs:esrs_TYP");

    public DimensionSelection(String axisQname, String memberQname) {
        this(axisQname, memberQname, null, null);
    }

    public DimensionSelection {
        if (axisQname == null || axisQname.isBlank()) {
            throw new IllegalArgumentException("Missing dimension axis");
        }
        if (typedDomainQname == null) {
            if (memberQname == null || memberQname.isBlank() || typedValue != null) {
                throw new IllegalArgumentException("Expected explicit member for " + axisQname);
            }
        } else if (memberQname != null || !DOMAINS.contains(typedDomainQname)
                || !axisQname.matches("esrs:[A-Za-z_][A-Za-z0-9_.-]*")) {
            throw new IllegalArgumentException("Invalid typed dimension for " + axisQname);
        }
        if (typedValue != null) {
            if (typedValue.codePoints().anyMatch(c -> c < 32 && c != '\t' && c != '\r' && c != '\n'
                    || c >= 0xd800 && c <= 0xdfff || c == 0xfffe || c == 0xffff)) {
                throw new IllegalArgumentException("Invalid XML text for " + axisQname);
            }
            typedValue = typedValue.replace("\r\n", "\n").replace('\r', '\n');
            if ("esrs:LIT".equals(typedDomainQname)) {
                typedValue = typedValue.trim().replaceAll("\\s+", " ");
                if (typedValue.contains(",")) {
                    throw new IllegalArgumentException("Invalid link identifier for " + axisQname);
                }
            }
        }
    }

    // Mappings constrain the axis and domain, not the company-specific value.
    public DimensionSelection constraint() {
        return typedDomainQname == null ? this : new DimensionSelection(axisQname, null, typedDomainQname, null);
    }

    public void validateFact() {
        if (typedDomainQname != null && (typedValue == null || typedValue.isBlank())) {
            throw new IllegalArgumentException("Missing typed value for " + axisQname);
        }
    }
}
