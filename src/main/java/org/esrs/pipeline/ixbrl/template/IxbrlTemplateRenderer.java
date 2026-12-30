package org.esrs.pipeline.ixbrl.template;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import static org.esrs.pipeline.ixbrl.XmlText.escapeTemplateValue;
import org.esrs.pipeline.model.ReportEnvelope;

public class IxbrlTemplateRenderer {
    public void copyReportAssets(Path templatePath, String template, Path outputDir) throws IOException {
        for (String asset : List.of("assets/report.css", "assets/report.js")) {
            if (template.contains("\"" + asset + "\"") || template.contains("'" + asset + "'")) {
                Path target = outputDir.resolve(asset);
                Files.createDirectories(target.getParent());
                Files.copy(templatePath.resolveSibling(asset), target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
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
