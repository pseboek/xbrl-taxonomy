package org.esrs.pipeline.validation.arelle;

import org.esrs.pipeline.model.ValidationIssue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationReportParserTest {
    @Test
    void completionDoesNotSuppressEarlierWarningsAndErrors() throws Exception {
        Path log = Files.writeString(Path.of("target", "arelle-mixed.log"),
            "Warning: rounded value\n  \nERROR: missing context\n[info] validated in 2 secs");
        var issues = new ValidationReportParser().parse(log);
        assertEquals(List.of("WARN", "ERROR", "INFO"), issues.stream().map(ValidationIssue::severity).toList());
    }

    @Test
    void shouldReturnErrorForEmptyLog() throws Exception {
        Path log = Path.of("target", "arelle-empty.log");
        Files.writeString(log, "   \n", StandardCharsets.UTF_8);

        ValidationReportParser parser = new ValidationReportParser();
        List<ValidationIssue> issues = parser.parse(log);

        assertTrue(issues.stream().anyMatch(i -> "ARELLE_LOG_EMPTY".equals(i.code()) && "ERROR".equals(i.severity())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Arelle skipped.", "unexpected output", "[info] loaded in 1,02 secs",
        "[info] validation skipped\n[info] validated in 1.00 secs", "unknown\n[info] validated in 1.00 secs",
        "[xbrl.4.6] invalid fact\n[info] validated in 1.00 secs"})
    void rejectsIncompleteSkippedOrInvalidLogs(String content) throws Exception {
        Path log = Files.writeString(Path.of("target", "arelle-invalid.log"), content);
        assertTrue(new ValidationReportParser().parse(log).stream().anyMatch(i -> "ERROR".equals(i.severity())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"6,00", "5.93"})
    void recognizesArelleCompletion(String seconds) throws Exception {
        Path log = Files.writeString(Path.of("target", "arelle-valid.log"),
            "[info] loaded in 1,02 secs at 2026-12-14T10:48:30 - C:\\output\\report.xhtml \n"
            + "[info] validated in " + seconds + " secs - C:\\output\\report.xhtml \n");
        assertTrue(new ValidationReportParser().parse(log).stream().allMatch(i -> "INFO".equals(i.severity())));
    }
}
