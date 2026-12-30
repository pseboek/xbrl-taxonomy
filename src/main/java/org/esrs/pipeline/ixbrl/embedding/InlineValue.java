package org.esrs.pipeline.ixbrl.embedding;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.esrs.pipeline.mapping.LayoutSnapshot.FactFormat;
import org.esrs.pipeline.xbrl.fact.XbrlFact;

record InlineValue(String prefix, String attributes, String text, String suffix) {
    private static final String TR5 = " xmlns:ixt=\"http://www.xbrl.org/inlineXBRL/transformation/2022-02-16\"";

    static InlineValue of(XbrlFact fact, FactFormat options) {
        String value = fact.value();
        if (options == null) {
            if (fact.numeric() && value.startsWith("-")) {
                return new InlineValue("-", " sign=\"-\"", value.substring(1), "");
            }
            return new InlineValue("", "", value, "");
        }
        String format = options.format();
        if (fact.numeric()) {
            if (!"num-comma-decimal".equals(format) && !"num-dot-decimal".equals(format)) {
                throw incompatible(fact);
            }
            BigDecimal number = new BigDecimal(value);
            if (options.zeroAsDash() && number.signum() == 0) {
                return new InlineValue("", transform("fixed-zero"), "–", "");
            }
            int scale = options.percentage() ? -2 : options.scale();
            String display = number.abs().scaleByPowerOfTen(-scale).toPlainString();
            boolean negative = number.signum() < 0;
            String attributes = transform(format) + (negative ? " sign=\"-\"" : "")
                + (scale == 0 ? "" : " scale=\"" + scale + "\"");
            return new InlineValue(negative ? "-" : "", attributes,
                group(display, "num-comma-decimal".equals(format)), options.percentage() ? " %" : "");
        }
        if ("boolean-de".equals(format) && ("true".equals(value) || "false".equals(value))) {
            return new InlineValue("", transform("fixed-" + value), "true".equals(value) ? "Ja" : "Nein", "");
        }
        String pattern = switch (format) {
            case "date-day-month-year" -> "dd.MM.uuuu";
            case "date-day-monthname-year-de" -> "d. MMMM uuuu";
            default -> throw incompatible(fact);
        };
        String date = LocalDate.parse(value).format(DateTimeFormatter.ofPattern(pattern, Locale.GERMAN));
        return new InlineValue("", transform(format), date, "");
    }

    private static String group(String number, boolean comma) {
        int point = number.indexOf('.');
        StringBuilder display = new StringBuilder(comma ? number.replace('.', ',') : number);
        for (int i = (point < 0 ? number.length() : point) - 3; i > 0; i -= 3) {
            display.insert(i, comma ? '.' : ',');
        }
        return display.toString();
    }

    private static String transform(String format) {
        return TR5 + " format=\"ixt:" + format + "\"";
    }

    private static IllegalArgumentException incompatible(XbrlFact fact) {
        return new IllegalArgumentException("Incompatible layout format for field: " + fact.field());
    }
}
