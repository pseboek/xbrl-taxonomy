package org.esrs.pipeline.ixbrl.template;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;

import org.esrs.pipeline.api.CorporateDesign;
import static org.esrs.pipeline.ixbrl.XmlText.escapeTemplateValue;
import org.esrs.pipeline.model.ReportEnvelope;

public class IxbrlTemplateRenderer {
    private static final String STYLESHEET = "assets/report.css";
    private final CorporateDesign design;

    public IxbrlTemplateRenderer() {
        this(null);
    }

    public IxbrlTemplateRenderer(CorporateDesign design) {
        this.design = design;
    }

    public void copyReportAssets(Path templatePath, String template, Path outputDir) throws IOException {
        for (String asset : List.of(STYLESHEET, "assets/report.js")) {
            if (template.contains("\"" + asset + "\"") || template.contains("'" + asset + "'")) {
                Path source = templatePath.resolveSibling(asset);
                Path target = outputDir.resolve(asset);
                Files.createDirectories(target.getParent());
                if (design != null && STYLESHEET.equals(asset) && Files.exists(target) && Files.isSameFile(source, target)) {
                    throw new IOException("Corporate design requires a separate output directory.");
                }
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                if (design != null && STYLESHEET.equals(asset)) {
                    Files.writeString(target, designCss(), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                }
            }
        }
    }

    private String designCss() {
        return """

            :root { --ink: %s; --bg: %s; --accent: %s; }
            body { font-family: "%s", sans-serif; background: var(--bg); color: var(--ink); }
            .hero { background: var(--bg); border-color: var(--accent); }
            .meta { color: var(--ink); }
            h1, h2, th { color: var(--accent); }
            """.formatted(design.textColor(), design.backgroundColor(), design.accentColor(), design.fontFamily());
    }

    public String render(Path templatePath, ReportEnvelope envelope) throws IOException {
        String html = Files.readString(templatePath, StandardCharsets.UTF_8);
        html = html.replace("{{entityName}}", escapeTemplateValue(envelope.entity().name()));
        html = html.replace("{{entityIdentifier}}", escapeTemplateValue(envelope.entity().identifier()));
        html = html.replace("{{periodStart}}", envelope.period().startDate().toString());
        html = html.replace("{{periodEnd}}", envelope.period().endDate().toString());
        return html;
    }
}
