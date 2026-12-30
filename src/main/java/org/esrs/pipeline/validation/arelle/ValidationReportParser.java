package org.esrs.pipeline.validation.arelle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.esrs.pipeline.model.ValidationIssue;

public class ValidationReportParser {
    private static final Pattern COMPLETED = Pattern.compile(
        "\\[info\\]\\s+validated in \\d+(?:[.,]\\d+)? secs(?: - .+)?", Pattern.CASE_INSENSITIVE);

    public List<ValidationIssue> parse(Path logFile) throws IOException {
        if (!Files.exists(logFile)) {
            return List.of(new ValidationIssue("ERROR", "ARELLE_LOG_MISSING", "Validation log file was not generated."));
        }

        String content = Files.readString(logFile, StandardCharsets.UTF_8);
        if (content.isBlank()) {
            return List.of(new ValidationIssue("ERROR", "ARELLE_LOG_EMPTY", "Validation log file is empty."));
        }

        List<ValidationIssue> issues = new ArrayList<>();
        boolean completed = false;
        for (String line : content.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String normalized = trimmed.toLowerCase(Locale.ROOT);
            if (normalized.contains("skipped")) {
                issues.add(new ValidationIssue("ERROR", "ARELLE_SKIPPED", trimmed));
            } else if (normalized.startsWith("[info]")) {
                completed |= COMPLETED.matcher(trimmed).matches();
                issues.add(new ValidationIssue("INFO", "ARELLE", trimmed));
            } else if (normalized.contains("error")) {
                issues.add(new ValidationIssue("ERROR", "ARELLE", trimmed));
            } else if (normalized.contains("warning")) {
                issues.add(new ValidationIssue("WARN", "ARELLE", trimmed));
            } else if (normalized.startsWith("[")) {
                issues.add(new ValidationIssue("ERROR", "ARELLE", trimmed));
            } else {
                issues.add(new ValidationIssue("ERROR", "ARELLE_LOG_UNRECOGNIZED", trimmed));
            }
        }
        if (!completed) {
            issues.add(new ValidationIssue("ERROR", "ARELLE_EVIDENCE_MISSING", "No Arelle validation completion marker found."));
        }
        return issues;
    }
}
